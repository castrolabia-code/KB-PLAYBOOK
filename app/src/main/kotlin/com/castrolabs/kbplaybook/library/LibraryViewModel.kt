package com.castrolabs.kbplaybook.library

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.castrolabs.kbplaybook.KbApp
import com.castrolabs.kbplaybook.core.database.BookEntity
import com.castrolabs.kbplaybook.core.database.CollectionWithCount
import com.castrolabs.kbplaybook.core.database.LibraryQuery
import com.castrolabs.kbplaybook.core.database.LibraryStats
import com.castrolabs.kbplaybook.core.database.ReadingState
import com.castrolabs.kbplaybook.core.database.SortField
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class LibraryView { GRID, LIST }
enum class CoverSize(val dp: Int) { SMALL(96), MEDIUM(128), LARGE(168) }

/** Filtro rápido (chips). */
enum class QuickFilter { ALL, LISTENING, PENDING, FINISHED, FAVORITES }

/** Estado de la búsqueda manual de portada en la ficha del libro. */
data class CoverSearchUi(
    val bookId: String,
    val loading: Boolean = true,
    val includeGoogle: Boolean = false,
    val results: List<com.castrolabs.kbplaybook.engine.metadata.ScoredCandidate> = emptyList(),
    val error: String? = null,
    val applying: Boolean = false,
)

data class CoverBatchUi(val running: Boolean, val done: Int, val total: Int, val assigned: Int, val review: Int, val notFound: Int, val failed: Int)

data class LibraryUi(
    val search: String = "",
    val quick: QuickFilter = QuickFilter.ALL,
    val language: String? = null,
    val collectionId: Long? = null,
    val sort: SortField = SortField.ADDED,
    val descending: Boolean = true,
    val view: LibraryView = LibraryView.GRID,
    val coverSize: CoverSize = CoverSize.MEDIUM,
    val selection: Set<String> = emptySet(),
    val detailId: String? = null,
    val coverSearch: CoverSearchUi? = null,
    val coverConsentPending: Boolean = false,
    val coverBatch: CoverBatchUi? = null,
) {
    val selecting get() = selection.isNotEmpty()

    fun toQuery() = LibraryQuery(
        search = search,
        states = when (quick) {
            QuickFilter.LISTENING -> setOf(ReadingState.LISTENING)
            QuickFilter.PENDING -> setOf(ReadingState.PENDING)
            QuickFilter.FINISHED -> setOf(ReadingState.FINISHED)
            else -> emptySet()
        },
        favoritesOnly = quick == QuickFilter.FAVORITES,
        language = language,
        collectionId = collectionId,
        sort = sort,
        descending = descending,
    )
}

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class LibraryViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = (app as KbApp).graph
    private val repo = graph.library
    private val prefs = app.getSharedPreferences("kb_library_ui", Context.MODE_PRIVATE)

    private val _ui = MutableStateFlow(
        LibraryUi(
            view = runCatching { LibraryView.valueOf(prefs.getString("view", "GRID")!!) }.getOrDefault(LibraryView.GRID),
            coverSize = runCatching { CoverSize.valueOf(prefs.getString("size", "MEDIUM")!!) }.getOrDefault(CoverSize.MEDIUM),
            sort = runCatching { SortField.valueOf(prefs.getString("sort", "ADDED")!!) }.getOrDefault(SortField.ADDED),
            descending = prefs.getBoolean("desc", true),
        ),
    )
    val ui: StateFlow<LibraryUi> = _ui.asStateFlow()

    private val query = MutableStateFlow(_ui.value.toQuery())

    /** Libros paginados según búsqueda, filtros y orden (escala a miles de libros). */
    val books: Flow<PagingData<BookEntity>> = query.debounce(150).flatMapLatest { repo.paged(it) }.cachedIn(viewModelScope)

    val stats: StateFlow<LibraryStats?> = repo.observeStats().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val collections: StateFlow<List<CollectionWithCount>> = repo.observeCollections().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val languages: StateFlow<List<String>> = repo.observeLanguages().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val importing = graph.importer.state

    val detail: StateFlow<BookEntity?> = _ui.flatMapLatest { u -> u.detailId?.let { repo.observeBook(it) } ?: flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val detailTags: StateFlow<List<String>> = _ui.flatMapLatest { u -> u.detailId?.let { repo.observeTags(it) } ?: flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch { repo.syncFromStore() }
        _ui.update { it.copy(coverConsentPending = !graph.coverSettings.consentAsked) }
        viewModelScope.launch {
            androidx.work.WorkManager.getInstance(app).getWorkInfosForUniqueWorkFlow(com.castrolabs.kbplaybook.covers.CoverBatchWorker.NAME).collect { infos ->
                val info = infos.firstOrNull() ?: return@collect
                val d = if (info.state.isFinished) info.outputData else info.progress
                _ui.update {
                    it.copy(
                        coverBatch = CoverBatchUi(
                            running = !info.state.isFinished, done = d.getInt("done", 0), total = d.getInt("total", 0),
                            assigned = d.getInt("assigned", 0), review = d.getInt("review", 0), notFound = d.getInt("notFound", 0), failed = d.getInt("failed", 0),
                        ),
                    )
                }
            }
        }
    }

    // --- Cover Finder ---
    fun answerCoverConsent(enable: Boolean) {
        graph.coverSettings.consentAsked = true
        graph.coverSettings.autoOnImport = enable
        _ui.update { it.copy(coverConsentPending = false) }
    }

    fun startCoverBatch() = com.castrolabs.kbplaybook.covers.CoverBatchWorker.enqueue(getApplication(), graph.coverSettings.batchWifiOnly)
    fun cancelCoverBatch() = com.castrolabs.kbplaybook.covers.CoverBatchWorker.cancel(getApplication())
    fun dismissCoverBatch() = _ui.update { it.copy(coverBatch = null) }

    fun searchCover(bookId: String, includeGoogle: Boolean = false) {
        _ui.update { it.copy(coverSearch = CoverSearchUi(bookId, includeGoogle = includeGoogle)) }
        viewModelScope.launch {
            val book = repo.book(bookId) ?: return@launch
            val r = runCatching { graph.coverFinder.search(book, includeGoogle) }
            _ui.update { u ->
                u.copy(coverSearch = u.coverSearch?.copy(loading = false, results = r.getOrDefault(emptyList()), error = r.exceptionOrNull()?.message))
            }
        }
    }

    fun applyCover(candidate: com.castrolabs.kbplaybook.engine.metadata.CatalogCandidate) {
        val s = _ui.value.coverSearch ?: return
        _ui.update { it.copy(coverSearch = s.copy(applying = true)) }
        viewModelScope.launch {
            graph.coverFinder.apply(s.bookId, candidate, userChosen = true)
            _ui.update { it.copy(coverSearch = null) }
        }
    }

    fun closeCoverSearch() = _ui.update { it.copy(coverSearch = null) }

    fun useOwnCover(bookId: String, uri: Uri) { viewModelScope.launch { runCatching { graph.coverFinder.useOwnImage(bookId, uri) } } }

    fun generateCover(bookId: String) { viewModelScope.launch { graph.coverFinder.generateTypographic(bookId) } }

    private fun change(f: (LibraryUi) -> LibraryUi) {
        _ui.update(f)
        query.value = _ui.value.toQuery()
        prefs.edit {
            putString("view", _ui.value.view.name); putString("size", _ui.value.coverSize.name)
            putString("sort", _ui.value.sort.name); putBoolean("desc", _ui.value.descending)
        }
    }

    fun setSearch(s: String) = change { it.copy(search = s) }
    fun setQuick(q: QuickFilter) = change { it.copy(quick = q) }
    fun setLanguage(l: String?) = change { it.copy(language = l) }
    fun setCollection(id: Long?) = change { it.copy(collectionId = id) }
    fun setSort(s: SortField) = change { it.copy(sort = s, descending = if (it.sort == s) !it.descending else s in setOf(SortField.ADDED, SortField.LAST_PLAYED, SortField.PROGRESS)) }
    fun setView(v: LibraryView) = change { it.copy(view = v) }
    fun setCoverSize(s: CoverSize) = change { it.copy(coverSize = s) }

    // --- Selección múltiple y edición masiva ---
    fun toggleSelect(id: String) = _ui.update { it.copy(selection = if (id in it.selection) it.selection - id else it.selection + id) }
    fun clearSelection() = _ui.update { it.copy(selection = emptySet()) }

    private fun bulk(block: suspend (List<String>) -> Unit) {
        val ids = _ui.value.selection.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch { block(ids); clearSelection() }
    }

    fun bulkFavorite(fav: Boolean) = bulk { repo.setFavorite(it, fav) }
    fun bulkState(state: ReadingState) = bulk { repo.setState(it, state) }
    fun bulkTag(tag: String) = bulk { repo.tag(it, tag) }
    fun bulkGenre(genre: String) = bulk { repo.setGenre(it, genre.trim().ifEmpty { null }) }
    fun bulkAddToCollection(collectionId: Long) = bulk { repo.addToCollection(collectionId, it) }
    fun bulkRemoveFromCollection() {
        val c = _ui.value.collectionId ?: return
        bulk { repo.removeFromCollection(c, it) }
    }

    /** Quita de la app (copias y audio). Los archivos originales del usuario no se tocan. */
    fun bulkRemove() = bulk { ids ->
        repo.remove(ids) { id ->
            graph.audioCache.clearBook(id); graph.positions.clear(id); graph.pinBook(id, false)
        }
    }

    // --- Colecciones ---
    fun createCollection(name: String, addSelection: Boolean) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val id = repo.createCollection(name)
            if (addSelection && id > 0) bulkAddToCollection(id)
        }
    }

    fun renameCollection(id: Long, name: String) { viewModelScope.launch { repo.renameCollection(id, name) } }

    fun deleteCollection(id: Long) {
        viewModelScope.launch { repo.deleteCollection(id) }
        if (_ui.value.collectionId == id) setCollection(null)
    }

    // --- Detalle y edición de metadatos ---
    fun openDetail(id: String?) = _ui.update { it.copy(detailId = id) }

    fun saveDetail(edited: BookEntity, field: String) { viewModelScope.launch { repo.updateMetadata(edited, field) } }

    fun addTag(id: String, tag: String) { viewModelScope.launch { repo.tag(listOf(id), tag) } }

    fun import(uris: List<Uri>) = graph.importer.import(uris)
    fun retryOcr() = graph.importer.retryWithOcr()
    fun dismissImport() = graph.importer.dismiss()
}
