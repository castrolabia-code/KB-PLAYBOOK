package com.castrolabs.kbplaybook.reader

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.castrolabs.kbplaybook.KbApp
import com.castrolabs.kbplaybook.core.database.BookEntity
import com.castrolabs.kbplaybook.core.database.ReaderMarkEntity
import com.castrolabs.kbplaybook.core.database.ReaderMarkKind
import com.castrolabs.kbplaybook.core.database.ReadingPositionEntity
import com.castrolabs.kbplaybook.core.database.StorageMode
import com.castrolabs.kbplaybook.engine.text.ReaderDocument
import com.castrolabs.kbplaybook.engine.text.ReaderPage
import com.castrolabs.kbplaybook.engine.text.ReaderPaginator
import com.castrolabs.kbplaybook.engine.text.ReaderPosition
import com.castrolabs.kbplaybook.engine.text.SearchHit
import com.castrolabs.kbplaybook.engine.text.TextLayouter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** De dónde sale el PDF para mostrar sus páginas originales. */
sealed interface PdfSource {
    data class InFile(val file: File) : PdfSource
    data class InUri(val uri: String) : PdfSource
}

data class ReaderUi(
    val bookId: String? = null,
    val loading: Boolean = true,
    val book: BookEntity? = null,
    val doc: ReaderDocument? = null,
    val pages: List<ReaderPage> = emptyList(),
    /** Clave de los ajustes con que se calcularon [pages]. */
    val pagesKey: String = "",
    val paginating: Boolean = false,
    /** Comienzo de la página que se está leyendo. */
    val position: ReaderPosition = ReaderPosition(0, 0, 0),
    /** PDF: hay páginas originales para mostrar, y si se están mostrando (o el texto adaptable). */
    val pdf: PdfSource? = null,
    val pdfPagesMode: Boolean = false,
    val pdfPage: Int = 0,
    /** Lo último escuchado es más reciente que lo leído y está en otro lugar: se ofrece ir ahí. */
    val listenedAt: ReaderPosition? = null,
    val error: String? = null,
)

/**
 * Lector tipo libro: texto paginado con los mismos párrafos y oraciones que la narración (para saltar de leer a
 * escuchar en la misma oración) y, en los PDF, también las páginas originales. Guarda la posición de lectura aparte de
 * la de escucha, y los marcadores, resaltados y notas en la base de datos.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ReaderViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = (app as KbApp).graph
    private val dao = graph.database.reader()
    private val _ui = MutableStateFlow(ReaderUi())
    val ui: StateFlow<ReaderUi> = _ui.asStateFlow()
    val prefs: StateFlow<ReaderPrefs> = graph.readerPrefs.state

    private val bookId = MutableStateFlow<String?>(null)
    val marks: StateFlow<List<ReaderMarkEntity>> = bookId.flatMapLatest { id -> if (id == null) flowOf(emptyList()) else dao.observeMarks(id) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private var paginateJob: Job? = null
    private var saveJob: Job? = null
    private var openJob: Job? = null

    fun open(id: String) {
        if (_ui.value.bookId == id && !_ui.value.loading && _ui.value.error == null) return
        openJob?.cancel(); paginateJob?.cancel()
        bookId.value = id
        _ui.value = ReaderUi(bookId = id)
        openJob = viewModelScope.launch {
            runCatching {
                val book = graph.library.book(id) ?: error("missing")
                val chapters = graph.library.chapters(id)
                val doc = withContext(Dispatchers.Default) { ReaderDocument.build(chapters) }
                val saved = withContext(Dispatchers.IO) { dao.position(id) }
                val pdf = if (book.format == "PDF") pdfSource(book) else null
                val readPos = saved?.let { ReaderPosition(it.chapter, it.paragraph, it.charOffset) }
                // Lo escuchado, si es más reciente que lo leído.
                val listened = if (book.progress > 0f && (saved == null || (book.lastPlayedAt ?: 0L) > saved.updatedAt))
                    doc.positionOfSegment(book.posChapter, book.posSegment) else null
                val start = readPos ?: listened ?: ReaderPosition(0, 0, 0)
                _ui.value = ReaderUi(
                    bookId = id, loading = false, book = book, doc = doc, position = start,
                    pdf = pdf, pdfPagesMode = pdf != null && (saved?.pdfPagesMode ?: true), pdfPage = saved?.pdfPage?.coerceAtLeast(0) ?: 0,
                    listenedAt = listened?.takeIf { readPos != null && it != readPos },
                )
            }.onFailure { e -> _ui.update { it.copy(loading = false, error = e.message ?: e.javaClass.simpleName) } }
        }
    }

    private fun pdfSource(book: BookEntity): PdfSource? {
        if (book.storageMode == StorageMode.REFERENCE) return book.sourceUri?.let { PdfSource.InUri(it) }
        val f = File(getApplication<Application>().filesDir, "library/${book.id}/original.pdf")
        return if (f.isFile) PdfSource.InFile(f) else null
    }

    /**
     * Calcula las páginas para el tamaño y los ajustes actuales. Si la clave no cambió no hace nada. Mientras tanto se
     * siguen mostrando las páginas anteriores (o un aviso de preparación la primera vez).
     */
    fun paginate(key: String, layouter: TextLayouter, height: Float, gap: Float) {
        val doc = _ui.value.doc ?: return
        if (key == _ui.value.pagesKey && (_ui.value.pages.isNotEmpty() || _ui.value.paginating)) return
        paginateJob?.cancel()
        _ui.update { it.copy(paginating = true, pagesKey = key) }
        paginateJob = viewModelScope.launch {
            val pages = withContext(Dispatchers.Default) {
                val job = coroutineContext[Job]
                ReaderPaginator(layouter, height, gap).paginate(doc) { job?.isActive == false }
            }
            if (isActive) _ui.update { it.copy(pages = pages, paginating = false) }
        }
    }

    /** La página visible cambió: se guarda la posición (con una breve espera para no escribir en cada deslizamiento). */
    fun onPage(index: Int) {
        val page = _ui.value.pages.getOrNull(index) ?: return
        // Si la posición ya cae en esta página no se mueve (así recalcular páginas no la corre hacia atrás).
        if (_ui.value.position in page) return
        _ui.update { it.copy(position = page.start) }
        scheduleSave()
    }

    fun onPdfPage(page: Int) {
        if (page == _ui.value.pdfPage) return
        _ui.update { it.copy(pdfPage = page) }
        scheduleSave()
    }

    fun setPdfPagesMode(on: Boolean) {
        _ui.update { it.copy(pdfPagesMode = on && it.pdf != null) }
        scheduleSave()
    }

    fun jumpTo(pos: ReaderPosition) {
        _ui.update { it.copy(position = pos, listenedAt = null) }
        scheduleSave()
    }

    fun dismissListened() = _ui.update { it.copy(listenedAt = null) }

    /**
     * Escrituras en la base: si el libro se borró mientras tanto (la clave foránea falla), se descartan en lugar de
     * cerrar la app.
     */
    private val db = Dispatchers.IO + kotlinx.coroutines.CoroutineExceptionHandler { _, e ->
        android.util.Log.w("KbReader", "escritura descartada: ${e.message}")
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = viewModelScope.launch(db) {
            delay(400)
            val u = _ui.value
            val id = u.bookId ?: return@launch
            val doc = u.doc ?: return@launch
            run {
                dao.savePosition(
                    ReadingPositionEntity(
                        bookId = id, chapter = u.position.chapter, paragraph = u.position.paragraph, charOffset = u.position.char,
                        pdfPage = if (u.pdf != null) u.pdfPage else -1, fraction = doc.fraction(u.position),
                        pdfPagesMode = u.pdfPagesMode, updatedAt = System.currentTimeMillis(),
                    ),
                )
            }
        }
    }

    // ---------- Marcas ----------

    /** Marcador en la página actual: si ya hay uno, lo quita. */
    fun toggleBookmark(page: ReaderPage?, excerpt: String) {
        val id = _ui.value.bookId ?: return
        val existing = bookmarkOn(page)
        viewModelScope.launch(db) {
            if (existing != null) dao.deleteMark(existing.id)
            else if (page != null) dao.insertMark(
                ReaderMarkEntity(bookId = id, kind = ReaderMarkKind.BOOKMARK, chapter = page.start.chapter, paragraph = page.start.paragraph,
                    startChar = page.start.char, endChar = page.start.char, excerpt = excerpt.take(160), createdAt = System.currentTimeMillis()),
            )
        }
    }

    fun bookmarkOn(page: ReaderPage?): ReaderMarkEntity? = page?.let { p ->
        marks.value.firstOrNull { it.kind == ReaderMarkKind.BOOKMARK && it.pdfPage < 0 && ReaderPosition(it.chapter, it.paragraph, it.startChar) in p }
    }

    fun togglePdfBookmark(pageIndex: Int) {
        val id = _ui.value.bookId ?: return
        val existing = marks.value.firstOrNull { it.kind == ReaderMarkKind.BOOKMARK && it.pdfPage == pageIndex }
        viewModelScope.launch(db) {
            if (existing != null) dao.deleteMark(existing.id)
            else dao.insertMark(ReaderMarkEntity(bookId = id, kind = ReaderMarkKind.BOOKMARK, pdfPage = pageIndex, createdAt = System.currentTimeMillis()))
        }
    }

    fun highlight(chapter: Int, paragraph: Int, start: Int, end: Int, color: Int, note: String?) {
        val id = _ui.value.bookId ?: return
        val text = _ui.value.doc?.chapters?.getOrNull(chapter)?.paragraphs?.getOrNull(paragraph)?.text ?: return
        viewModelScope.launch(db) {
            dao.insertMark(
                ReaderMarkEntity(bookId = id, kind = ReaderMarkKind.HIGHLIGHT, chapter = chapter, paragraph = paragraph, startChar = start, endChar = end,
                    color = color, note = note?.trim()?.ifEmpty { null }, excerpt = text.substring(start.coerceIn(0, text.length), end.coerceIn(0, text.length)).take(500),
                    createdAt = System.currentTimeMillis()),
            )
        }
    }

    fun updateMark(mark: ReaderMarkEntity, note: String?, color: Int) {
        viewModelScope.launch(db) { dao.updateMark(mark.id, note?.trim()?.ifEmpty { null }, color) }
    }

    fun deleteMark(id: Long) { viewModelScope.launch(db) { dao.deleteMark(id) } }

    // ---------- Búsqueda ----------

    private val _search = MutableStateFlow<List<SearchHit>>(emptyList())
    val search: StateFlow<List<SearchHit>> = _search.asStateFlow()
    private var searchJob: Job? = null

    fun search(query: String) {
        searchJob?.cancel()
        val doc = _ui.value.doc ?: return
        searchJob = viewModelScope.launch {
            delay(250)
            _search.value = withContext(Dispatchers.Default) { doc.search(query) }
        }
    }

    // ---------- Escuchar ----------

    /** Empieza a narrar en la oración de [pos] (la misma que se está leyendo). */
    fun listenFrom(pos: ReaderPosition) {
        val id = _ui.value.bookId ?: return
        val doc = _ui.value.doc ?: return
        graph.playback.play(id, chapter = pos.chapter, segment = doc.segmentOf(pos))
    }

    fun updatePrefs(f: (ReaderPrefs) -> ReaderPrefs) = graph.readerPrefs.update(f)

    /** Avance de lectura del libro, para la ficha. */
    val fraction: StateFlow<Float> = _ui.map { u -> u.doc?.fraction(u.position) ?: 0f }.stateIn(viewModelScope, SharingStarted.Eagerly, 0f)
}
