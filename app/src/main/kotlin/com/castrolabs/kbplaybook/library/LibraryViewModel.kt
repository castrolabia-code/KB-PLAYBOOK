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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Formas de ver la biblioteca: solo portadas, portadas con título, o lista detallada. */
enum class LibraryView { COVERS, GRID, LIST, SHELVES }
enum class CoverSize(val dp: Int) { SMALL(100), MEDIUM(140), LARGE(190) }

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
    val shelfGroup: ShelfGroup = ShelfGroup.AUTHOR,
    val selection: Set<String> = emptySet(),
    /** Modo selección abierto con el botón «Seleccionar» (aunque todavía no haya libros marcados). */
    val selectMode: Boolean = false,
    val detailId: String? = null,
    val coverSearch: CoverSearchUi? = null,
    val coverConsentPending: Boolean = false,
    val coverBatch: CoverBatchUi? = null,
    /** Guardar copia en la app (true) o mantener el archivo en su ubicación (false). */
    val copyFiles: Boolean = true,
    val missingCount: Int = 0,
    val relinkResult: Boolean? = null,
) {
    val selecting get() = selectMode || selection.isNotEmpty()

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
            shelfGroup = runCatching { ShelfGroup.valueOf(prefs.getString("shelf", "AUTHOR")!!) }.getOrDefault(ShelfGroup.AUTHOR),
        ),
    )
    val ui: StateFlow<LibraryUi> = _ui.asStateFlow()

    private val query = MutableStateFlow(_ui.value.toQuery())

    /** Libros paginados según búsqueda, filtros y orden (escala a miles de libros). */
    val books: Flow<PagingData<BookEntity>> = query.debounce(150).flatMapLatest { repo.paged(it) }.cachedIn(viewModelScope)

    val stats: StateFlow<LibraryStats?> = repo.observeStats().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * Libros de la vista Estantes (con los mismos filtros y orden), hasta [SHELF_LIMIT]. Se recargan al cambiar la
     * consulta o la biblioteca (importar, borrar, editar). El agrupado lo hace la pantalla con textos localizados.
     */
    val shelfBooks: StateFlow<List<BookEntity>> = combine(query, _ui.map { it.view == LibraryView.SHELVES }.distinctUntilChanged(), stats) { q, on, _ -> q to on }
        .debounce(150)
        .mapLatest { (q, on) -> if (on) repo.list(q, SHELF_LIMIT) else emptyList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val collections: StateFlow<List<CollectionWithCount>> = repo.observeCollections().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val languages: StateFlow<List<String>> = repo.observeLanguages().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val importing = graph.importer.state

    val detail: StateFlow<BookEntity?> = _ui.flatMapLatest { u -> u.detailId?.let { repo.observeBook(it) } ?: flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val detailTags: StateFlow<List<String>> = _ui.flatMapLatest { u -> u.detailId?.let { repo.observeTags(it) } ?: flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch { repo.syncFromStore() }
        val copy = prefs.getBoolean("copy_files", true)
        graph.importer.mode = if (copy) null else com.castrolabs.kbplaybook.core.database.StorageMode.REFERENCE
        _ui.update { it.copy(coverConsentPending = !graph.coverSettings.consentAsked, copyFiles = copy) }
        viewModelScope.launch { val n = repo.checkReferences(); _ui.update { it.copy(missingCount = n) } }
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

    // --- Modo preparado (audio generado de antemano) ---
    private val _prepare = MutableStateFlow<Map<String, Pair<Int, Int>>>(emptyMap())
    /** Progreso por libro: (hechos, total); total = -1 si falló. */
    val prepare: StateFlow<Map<String, Pair<Int, Int>>> = _prepare.asStateFlow()

    fun prepareBook(bookId: String) {
        val voice = graph.voiceSettings.neuralVoiceId ?: return
        com.castrolabs.kbplaybook.narration.PrepareBookWorker.enqueueStoredBook(getApplication(), bookId, voice, graph.settings.value.paragraphPauseMs)
        viewModelScope.launch {
            androidx.work.WorkManager.getInstance(getApplication())
                .getWorkInfosForUniqueWorkFlow(com.castrolabs.kbplaybook.narration.PrepareBookWorker.uniqueName(bookId)).collect { infos ->
                    val info = infos.firstOrNull() ?: return@collect
                    val d = if (info.state.isFinished) info.outputData else info.progress
                    val total = if (info.state == androidx.work.WorkInfo.State.FAILED) -1 else d.getInt(com.castrolabs.kbplaybook.narration.PrepareBookWorker.KEY_TOTAL, 0)
                    _prepare.update { it + (bookId to (d.getInt(com.castrolabs.kbplaybook.narration.PrepareBookWorker.KEY_DONE, 0) to total)) }
                }
        }
    }

    // ---- Exportar audio ----
    data class ExportUi(val running: Boolean, val done: Int, val total: Int, val file: String?, val error: String?, val files: Int)
    private val _export = MutableStateFlow<Map<String, ExportUi>>(emptyMap())
    val export: StateFlow<Map<String, ExportUi>> = _export.asStateFlow()
    private val watchingExport = mutableSetOf<String>()

    /** Voz que se usaría para exportar (la del libro o la global); null si no hay voz neuronal instalada. */
    fun exportVoice(b: BookEntity): com.castrolabs.kbplaybook.engine.voicepack.NeuralVoice? =
        (b.voiceId ?: graph.voiceSettings.neuralVoiceId)?.let(com.castrolabs.kbplaybook.engine.voicepack.VoiceCatalog::voice)
            ?.takeIf { v -> com.castrolabs.kbplaybook.engine.voicepack.VoiceCatalog.pack(v.packId)?.let(graph.voiceInstaller::isInstalled) == true }

    fun startExport(b: BookEntity, tree: Uri, bitrate: Int, single: Boolean, from: Int, to: Int) {
        val voice = exportVoice(b) ?: return
        runCatching { getApplication<Application>().contentResolver.takePersistableUriPermission(tree, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
        com.castrolabs.kbplaybook.extras.ExportWorker.enqueue(getApplication(), b.id, voice.id, tree, bitrate, single, from, to)
        watchExport(b.id)
    }

    fun cancelExport(bookId: String) = com.castrolabs.kbplaybook.extras.ExportWorker.cancel(getApplication(), bookId)

    fun watchExport(bookId: String) {
        if (!watchingExport.add(bookId)) return
        viewModelScope.launch {
            androidx.work.WorkManager.getInstance(getApplication())
                .getWorkInfosForUniqueWorkFlow(com.castrolabs.kbplaybook.extras.ExportWorker.uniqueName(bookId)).collect { infos ->
                    val info = infos.firstOrNull() ?: return@collect
                    val d = if (info.state.isFinished) info.outputData else info.progress
                    val w = com.castrolabs.kbplaybook.extras.ExportWorker
                    _export.update {
                        it + (bookId to ExportUi(
                            running = !info.state.isFinished, done = d.getInt(w.KEY_DONE, 0), total = d.getInt(w.KEY_TOTAL, 0),
                            file = d.getString(w.KEY_FILE), files = d.getInt(w.KEY_FILES, 0),
                            error = if (info.state == androidx.work.WorkInfo.State.FAILED) d.getString(w.KEY_ERROR) ?: "error"
                            else if (info.state == androidx.work.WorkInfo.State.CANCELLED) "cancelado" else null,
                        ))
                    }
                }
        }
    }

    /** Voces neuronales instaladas (para elegir la voz de un libro). */
    fun installedVoices(): List<com.castrolabs.kbplaybook.engine.voicepack.NeuralVoice> =
        com.castrolabs.kbplaybook.engine.voicepack.VoiceCatalog.voices.filter { v ->
            com.castrolabs.kbplaybook.engine.voicepack.VoiceCatalog.pack(v.packId)?.let(graph.voiceInstaller::isInstalled) == true
        }

    fun setBookVoice(bookId: String, voiceId: String?) { viewModelScope.launch { graph.database.library().setVoice(listOf(bookId), voiceId) } }

    fun cancelPrepare(bookId: String) = com.castrolabs.kbplaybook.narration.PrepareBookWorker.cancel(getApplication(), bookId)

    fun generateCover(bookId: String) { viewModelScope.launch { graph.coverFinder.generateTypographic(bookId) } }

    private fun change(f: (LibraryUi) -> LibraryUi) {
        _ui.update(f)
        query.value = _ui.value.toQuery()
        prefs.edit {
            putString("view", _ui.value.view.name); putString("size", _ui.value.coverSize.name)
            putString("sort", _ui.value.sort.name); putBoolean("desc", _ui.value.descending)
            putString("shelf", _ui.value.shelfGroup.name)
        }
    }

    fun setSearch(s: String) = change { it.copy(search = s) }
    fun setQuick(q: QuickFilter) = change { it.copy(quick = q) }
    fun setLanguage(l: String?) = change { it.copy(language = l) }
    fun setCollection(id: Long?) = change { it.copy(collectionId = id) }
    /** Elige el criterio con su dirección natural (recientes primero en fechas y progreso; A→Z en textos). */
    fun setSort(s: SortField) = change { it.copy(sort = s, descending = s in setOf(SortField.ADDED, SortField.LAST_PLAYED, SortField.PROGRESS)) }
    fun setDescending(d: Boolean) = change { it.copy(descending = d) }
    fun setView(v: LibraryView) = change { it.copy(view = v) }
    fun setCoverSize(s: CoverSize) = change { it.copy(coverSize = s) }
    fun setShelfGroup(g: ShelfGroup) = change { it.copy(shelfGroup = g) }

    // --- Selección múltiple y edición masiva ---
    fun toggleSelect(id: String) = _ui.update { it.copy(selection = if (id in it.selection) it.selection - id else it.selection + id) }
    fun clearSelection() = _ui.update { it.copy(selection = emptySet(), selectMode = false) }
    fun startSelecting() = _ui.update { it.copy(selectMode = true) }
    /** Marca todos los libros visibles; si ya estaban todos, los desmarca. */
    fun selectAll(ids: List<String>) = _ui.update { u -> u.copy(selectMode = true, selection = if (u.selection.containsAll(ids)) u.selection - ids.toSet() else u.selection + ids) }

    /** Borra un solo libro (desde su ficha): misma limpieza que el borrado múltiple. */
    fun removeOne(id: String) {
        _ui.update { it.copy(detailId = null) }
        viewModelScope.launch {
            repo.remove(listOf(id)) { b -> graph.audioCache.clearBook(b); graph.positions.clear(b); graph.pinBook(b, false) }
        }
    }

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

    // --- Acciones sobre un solo libro (menú al mantener apretada la portada) ---
    fun addBookToCollection(collectionId: Long, id: String) { viewModelScope.launch { repo.addToCollection(collectionId, listOf(id)) } }
    fun createCollectionWithBook(name: String, id: String) {
        if (name.isBlank()) return
        viewModelScope.launch { val c = repo.createCollection(name); if (c > 0) repo.addToCollection(c, listOf(id)) }
    }
    fun renameBook(id: String, title: String) {
        val t = title.trim()
        if (t.isEmpty()) return
        viewModelScope.launch { repo.book(id)?.let { repo.updateMetadata(it.copy(title = t), "title") } }
    }

    /** «Todos mis libros»: quita búsqueda, filtros y colección para ver absolutamente todo lo cargado. */
    fun showAll() = change { it.copy(search = "", quick = QuickFilter.ALL, language = null, collectionId = null) }
    val playlists = graph.playlists.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    fun bulkAddToPlaylist(id: Long) = bulk { graph.playlists.append(id, it) }
    fun createPlaylistWithSelection(name: String) = bulk { graph.playlists.createManual(name, it) }
    /** Guarda la búsqueda y los filtros actuales como lista inteligente. */
    fun saveSmartList(name: String) { viewModelScope.launch { graph.playlists.createSmart(name, _ui.value.toQuery()) } }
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

    fun importFolder(tree: Uri) = graph.importer.importFolder(FolderScanner(getApplication()), tree)

    /** Copia administrada (por defecto) o referencia al archivo original (no ocupa espacio extra). */
    fun setCopyFiles(copy: Boolean) {
        prefs.edit { putBoolean("copy_files", copy) }
        graph.importer.mode = if (copy) null else com.castrolabs.kbplaybook.core.database.StorageMode.REFERENCE
        _ui.update { it.copy(copyFiles = copy) }
    }

    /** Vuelve a vincular un libro cuyo archivo se movió: se acepta solo si el contenido es idéntico (mismo SHA-256). */
    fun relink(bookId: String, uri: Uri) {
        viewModelScope.launch {
            val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    val md = java.security.MessageDigest.getInstance("SHA-256")
                    getApplication<Application>().contentResolver.openInputStream(uri)!!.use { inp ->
                        val buf = ByteArray(256 * 1024); while (true) { val n = inp.read(buf); if (n < 0) break; md.update(buf, 0, n) }
                    }
                    md.digest().joinToString("") { "%02x".format(it) } == bookId
                }.getOrDefault(false)
            }
            if (ok) { graph.database.library().relink(bookId, uri.toString()); _ui.update { it.copy(missingCount = (it.missingCount - 1).coerceAtLeast(0)) } }
            _ui.update { it.copy(relinkResult = ok) }
        }
    }

    fun clearRelinkResult() = _ui.update { it.copy(relinkResult = null) }
    fun retryOcr() = graph.importer.retryWithOcr()
    fun dismissImport() = graph.importer.dismiss()

    companion object {
        /** Tope de libros en la vista Estantes (la cuadrícula y la lista paginan sin tope). */
        const val SHELF_LIMIT = 3000
    }
}
