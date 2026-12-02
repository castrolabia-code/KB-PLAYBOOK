package com.castrolabs.kbplaybook.covers

import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import com.castrolabs.kbplaybook.core.database.BookEntity
import com.castrolabs.kbplaybook.core.database.KbDatabase
import com.castrolabs.kbplaybook.engine.metadata.CatalogCandidate
import com.castrolabs.kbplaybook.engine.metadata.Confidence
import com.castrolabs.kbplaybook.engine.metadata.LocalBookInfo
import com.castrolabs.kbplaybook.engine.metadata.MatchScorer
import com.castrolabs.kbplaybook.engine.metadata.ScoredCandidate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Preferencias del Cover Finder. Nada se envía a internet sin el consentimiento del usuario. */
class CoverSettings(context: Context) {
    private val p = context.getSharedPreferences("kb_covers", Context.MODE_PRIVATE)
    var consentAsked: Boolean
        get() = p.getBoolean("asked", false)
        set(v) = p.edit { putBoolean("asked", v) }
    /** Buscar portada y datos automáticamente al importar (solo título, autor o ISBN). */
    var autoOnImport: Boolean
        get() = p.getBoolean("auto", false)
        set(v) = p.edit { putBoolean("auto", v) }
    /** Asignar sin preguntar cuando la coincidencia es de confianza alta. */
    var autoAssignHigh: Boolean
        get() = p.getBoolean("assign_high", true)
        set(v) = p.edit { putBoolean("assign_high", v) }
    var batchWifiOnly: Boolean
        get() = p.getBoolean("wifi_only", true)
        set(v) = p.edit { putBoolean("wifi_only", v) }
}

/** Resultado de la búsqueda automática de un libro. */
enum class AutoResult { ASSIGNED, NEEDS_REVIEW, NOT_FOUND, SKIPPED, FAILED }

/**
 * KB Cover Finder: busca portadas y metadatos en catálogos abiertos y los aplica respetando lo que el
 * usuario editó a mano (campos bloqueados). Solo envía título, autores, ISBN o idioma: nunca contenido.
 */
class CoverFinder(
    private val db: KbDatabase,
    private val storage: CoverStorage,
    private val openLibrary: CatalogClient = OpenLibraryClient(),
    private val googleBooks: CatalogClient = GoogleBooksClient(),
) {
    private val dao get() = db.library()

    fun localInfo(b: BookEntity): LocalBookInfo {
        val looksLikeFileName = b.title.equals(b.originalName.substringBeforeLast('.'), ignoreCase = true)
        return LocalBookInfo(
            title = if (looksLikeFileName) MatchScorer.titleFromFileName(b.originalName) else b.title,
            authors = b.authors.split('\u001F').filter { it.isNotBlank() },
            isbn = b.isbn, language = b.language, year = b.year, publisher = b.publisher, fileName = b.originalName,
        )
    }

    /** Búsqueda manual: Open Library y, si el usuario lo pide, Google Books. Los errores de una fuente no frenan la otra. */
    suspend fun search(b: BookEntity, includeGoogle: Boolean): List<ScoredCandidate> = withContext(Dispatchers.IO) {
        val info = localInfo(b)
        val sources = listOfNotNull(openLibrary, googleBooks.takeIf { includeGoogle })
        val all = sources.flatMap { src ->
            runCatching { src.search(info) }.getOrDefault(emptyList()) +
                // Sin resultados por ISBN: segundo intento por título y autor.
                if (info.isbn != null) runCatching { src.search(info.copy(isbn = null)) }.getOrDefault(emptyList()) else emptyList()
        }.distinctBy { it.source + it.sourceId }
        MatchScorer.rank(info, all)
    }

    /**
     * Aplica un candidato: completa solo los campos vacíos o no bloqueados y guarda la portada si la
     * fuente lo permite o si el usuario la eligió explícitamente ([userChosen]).
     */
    suspend fun apply(bookId: String, c: CatalogCandidate, userChosen: Boolean, withCover: Boolean = true): BookEntity? = withContext(Dispatchers.IO) {
        val b = dao.book(bookId) ?: return@withContext null
        val locked = b.lockedFields.split(',').toSet()
        fun <T> fill(field: String, current: T?, new: T?): T? = if (field in locked || (current != null && current != "" && !userChosen)) current else new ?: current
        var coverPath = b.coverPath
        var coverSource = b.coverSource
        if (withCover && c.coverUrl != null && ("cover" !in locked || userChosen) && (c.coverStorable || userChosen)) {
            runCatching { storage.download(b.id, c.coverUrl!!) }.onSuccess {
                coverPath = it.absolutePath; coverSource = c.source
            }
        }
        val updated = b.copy(
            year = fill("year", b.year, c.year),
            publisher = fill("publisher", b.publisher, c.publisher),
            isbn = fill("isbn", b.isbn, c.isbns.firstOrNull { it.length == 13 } ?: c.isbns.firstOrNull()),
            genre = fill("genre", b.genre, c.subjects.firstOrNull()),
            pageCount = fill("pageCount", b.pageCount, c.pageCount),
            synopsis = fill("synopsis", b.synopsis, c.description),
            synopsisSource = if (b.synopsis.isNullOrBlank() && c.description != null && "synopsis" !in locked) c.attribution else b.synopsisSource,
            coverPath = coverPath,
            coverSource = coverSource,
            lockedFields = if (userChosen && coverPath != b.coverPath) (locked + "cover").filter { it.isNotBlank() }.joinToString(",") else b.lockedFields,
        )
        dao.update(updated)
        updated
    }

    /** Modo automático (al importar o en lote): solo asigna coincidencias de confianza alta. */
    suspend fun auto(bookId: String, assignHigh: Boolean): AutoResult {
        val b = dao.book(bookId) ?: return AutoResult.SKIPPED
        if (b.coverPath != null && b.year != null && b.publisher != null) return AutoResult.SKIPPED
        val ranked = runCatching { search(b, includeGoogle = false) }.getOrElse { return AutoResult.FAILED }
        val best = ranked.firstOrNull() ?: return AutoResult.NOT_FOUND
        return when {
            best.confidence == Confidence.HIGH && assignHigh -> { apply(bookId, best.candidate, userChosen = false, withCover = b.coverPath == null); AutoResult.ASSIGNED }
            best.confidence == Confidence.LOW -> AutoResult.NOT_FOUND
            else -> AutoResult.NEEDS_REVIEW
        }
    }

    suspend fun useOwnImage(bookId: String, uri: Uri) = withContext(Dispatchers.IO) {
        val b = dao.book(bookId) ?: return@withContext
        val f = storage.fromUri(bookId, uri)
        dao.update(b.copy(coverPath = f.absolutePath, coverSource = "user", lockedFields = lock(b, "cover")))
    }

    suspend fun generateTypographic(bookId: String) = withContext(Dispatchers.IO) {
        val b = dao.book(bookId) ?: return@withContext
        val f = storage.generate(bookId, b.title, b.authors.split('\u001F').filter { it.isNotBlank() }.joinToString(", "))
        dao.update(b.copy(coverPath = f.absolutePath, coverSource = "generated", lockedFields = lock(b, "cover")))
    }

    private fun lock(b: BookEntity, field: String) = (b.lockedFields.split(',') + field).filter { it.isNotBlank() }.distinct().joinToString(",")
}
