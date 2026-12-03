package com.castrolabs.kbplaybook.library

import android.net.Uri
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import com.castrolabs.kbplaybook.core.database.BookCollectionCrossRef
import com.castrolabs.kbplaybook.core.database.BookEntity
import com.castrolabs.kbplaybook.core.database.CollectionEntity
import com.castrolabs.kbplaybook.core.database.KbDatabase
import com.castrolabs.kbplaybook.core.database.LibraryQuery
import com.castrolabs.kbplaybook.core.database.ReadingState
import com.castrolabs.kbplaybook.core.database.SortKeys
import com.castrolabs.kbplaybook.core.database.StorageMode
import com.castrolabs.kbplaybook.engine.text.RawChapter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * Biblioteca: une los archivos administrados ([BookStore]) con la base de datos (metadatos, progreso,
 * etiquetas, colecciones). La base es la fuente de verdad de la UI; los archivos guardan el contenido.
 */
class LibraryRepository(private val db: KbDatabase, private val store: BookStore) {
    private val dao = db.library()

    fun paged(query: LibraryQuery): Flow<PagingData<BookEntity>> =
        Pager(PagingConfig(pageSize = 60, prefetchDistance = 60, enablePlaceholders = false)) {
            dao.pagingSource(query.toSql())
        }.flow

    fun observeStats() = dao.observeStats()
    suspend fun list(query: LibraryQuery, limit: Int): List<BookEntity> = dao.query(query.toSql(limit))
    fun observeCollections() = dao.observeCollections()
    fun observeContinue(limit: Int = 10) = dao.observeContinue(limit)
    fun observeRecent(limit: Int = 10) = dao.observeRecent(limit)
    fun observeBook(id: String) = dao.observeBook(id)
    fun observeTags(id: String) = dao.observeTags(id)
    fun observeAllTags() = dao.observeAllTags()
    fun observeLanguages() = dao.observeLanguages()

    suspend fun book(id: String) = dao.book(id)

    suspend fun chapters(id: String): List<RawChapter> = withContext(Dispatchers.IO) { store.chapters(id) }

    /** Importa y registra en la base. Devuelve el libro (existente si era un duplicado). */
    suspend fun import(uri: Uri, allowOcr: Boolean, mode: StorageMode?, onProgress: (ImportProgress) -> Unit): BookEntity = withContext(Dispatchers.IO) {
        val stored = store.import(uri, onProgress = onProgress, allowOcr = allowOcr, mode = mode)
        dao.book(stored.id) ?: toEntity(stored).also { dao.upsert(it) }
    }

    suspend fun importAudioGroup(uris: List<Uri>, title: String, mode: StorageMode?): BookEntity = withContext(Dispatchers.IO) {
        val stored = store.importAudio(uris, title, mode)
        dao.book(stored.id) ?: toEntity(stored).also { dao.upsert(it) }
    }

    fun stored(id: String): StoredBook? = store.list().firstOrNull { it.id == id }

    /** Verifica los libros en modo referencia y marca los que ya no están disponibles. */
    suspend fun checkReferences(): Int = withContext(Dispatchers.IO) {
        var missing = 0
        for (b in dao.referencedBooks()) {
            val sources = store.list().firstOrNull { it.id == b.id }?.sources.orEmpty()
            val ok = sources.isNotEmpty() && sources.all(store::isAvailable)
            if (!ok) missing++
            if (ok == b.missing) dao.setMissing(b.id, !ok)
        }
        missing
    }

    suspend fun saveAudioProgress(id: String, chapter: Int, fileIndex: Int, offsetMs: Long, progress: Float) =
        dao.updateAudioProgress(id, chapter, fileIndex, offsetMs, progress.coerceIn(0f, 1f), System.currentTimeMillis())

    /** Sincroniza libros importados antes de la base de datos (fase 2) o tras restaurar archivos. */
    suspend fun syncFromStore() = withContext(Dispatchers.IO) {
        for (stored in store.list()) if (dao.book(stored.id) == null) dao.upsert(toEntity(stored))
    }

    suspend fun updateMetadata(book: BookEntity, lockedField: String) {
        val locked = (book.lockedFields.split(',').filter { it.isNotBlank() } + lockedField).distinct().joinToString(",")
        val authors = book.authors.split('\u001F').filter { it.isNotBlank() }
        dao.update(book.copy(titleSort = SortKeys.title(book.title), authorSort = SortKeys.author(authors), lockedFields = locked))
    }

    suspend fun saveProgress(id: String, chapter: Int, segment: Int, progress: Float) =
        dao.updateProgress(id, chapter, segment, progress.coerceIn(0f, 1f), System.currentTimeMillis())

    suspend fun setFavorite(ids: List<String>, fav: Boolean) = dao.setFavorite(ids, fav)
    suspend fun setState(ids: List<String>, state: ReadingState) = dao.setState(ids, state)
    suspend fun tag(ids: List<String>, tag: String) = dao.tagBooks(ids, tag)
    suspend fun setGenre(ids: List<String>, genre: String?) = dao.setGenre(ids, genre)

    suspend fun createCollection(name: String): Long =
        dao.insertCollection(CollectionEntity(name = name.trim(), createdAt = System.currentTimeMillis()))

    suspend fun addToCollection(collectionId: Long, ids: List<String>) =
        dao.addToCollection(ids.mapIndexed { i, id -> BookCollectionCrossRef(collectionId, id, i) })

    suspend fun removeFromCollection(collectionId: Long, ids: List<String>) = dao.removeFromCollection(collectionId, ids)
    suspend fun renameCollection(id: Long, name: String) = dao.renameCollection(id, name.trim())
    suspend fun deleteCollection(id: Long) = dao.deleteCollection(id)

    /** Quita libros de la app (copia, audio y registros). Nunca toca los archivos originales del usuario. */
    suspend fun remove(ids: List<String>, onEach: suspend (String) -> Unit = {}) {
        withContext(Dispatchers.IO) { ids.forEach { store.delete(it); onEach(it) } }
        dao.delete(ids)
    }

    companion object {
        /** Ritmo de narración típico en español a velocidad 1×: ~15 caracteres por segundo (estimación). */
        const val CHARS_PER_SECOND = 15.0

        fun toEntity(s: StoredBook): BookEntity = BookEntity(
            id = s.id,
            title = s.title,
            titleSort = SortKeys.title(s.title),
            authors = s.authors.joinToString("\u001F"),
            authorSort = SortKeys.author(s.authors),
            language = s.language,
            format = s.format.name,
            coverPath = s.coverFile?.absolutePath,
            coverSource = s.coverFile?.let { "embedded" },
            chapterCount = s.chapterCount,
            totalChars = s.totalChars,
            estimatedDurationMs = s.durationMs ?: (s.totalChars / CHARS_PER_SECOND * 1000).toLong(),
            realDurationMs = s.durationMs,
            storageMode = s.storageMode,
            sourceUri = s.sources.firstOrNull(),
            originalName = s.originalName,
            textVersion = s.textVersion,
            addedAt = System.currentTimeMillis(),
            isbn = s.isbn,
            publisher = s.publisher,
            year = s.year,
            synopsis = s.description,
            synopsisSource = s.description?.let { "metadatos del archivo" },
        )
    }
}
