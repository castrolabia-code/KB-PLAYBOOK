package com.castrolabs.kbplaybook.library

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.net.toUri
import com.castrolabs.kbplaybook.engine.documents.BookMetadata
import com.castrolabs.kbplaybook.engine.documents.DocumentError
import com.castrolabs.kbplaybook.engine.documents.DocumentException
import com.castrolabs.kbplaybook.engine.documents.DocumentFormat
import com.castrolabs.kbplaybook.engine.documents.DocumentImporter
import com.castrolabs.kbplaybook.engine.documents.FormatDetector
import com.castrolabs.kbplaybook.engine.documents.Mp4Chapters
import com.castrolabs.kbplaybook.core.database.StorageMode
import com.castrolabs.kbplaybook.engine.documents.ParsedBook
import com.castrolabs.kbplaybook.engine.documents.pdf.PdfExtractor
import com.castrolabs.kbplaybook.engine.documents.pdf.PdfOcr
import com.castrolabs.kbplaybook.engine.text.RawChapter
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.Properties

/** Libro importado (resumen para listas). */
data class StoredBook(
    val id: String,
    val title: String,
    val authors: List<String>,
    val format: DocumentFormat,
    val language: String?,
    val chapterCount: Int,
    val totalChars: Int,
    val coverFile: File?,
    val warnings: List<String>,
    val textVersion: String,
    val originalName: String,
    val isbn: String? = null,
    val publisher: String? = null,
    val year: Int? = null,
    val description: String? = null,
    val storageMode: StorageMode = StorageMode.MANAGED_COPY,
    /** Modo referencia: URI del original. Audiolibros: URIs o rutas de los archivos de audio, en orden. */
    val sources: List<String> = emptyList(),
    val durationMs: Long? = null,
    val audioChapters: List<AudioChapterRef> = emptyList(),
)

/** Capítulo de audiolibro: archivo (índice en [StoredBook.sources]) y comienzo dentro de ese archivo. */
data class AudioChapterRef(val title: String, val fileIndex: Int, val startMs: Long)

sealed interface ImportProgress {
    data object Copying : ImportProgress
    data class ReadingPages(val page: Int, val total: Int) : ImportProgress
    data class Recognizing(val page: Int, val total: Int) : ImportProgress
    data object Processing : ImportProgress
}

/**
 * Biblioteca administrada mínima (la base de datos llega en la fase 3).
 *
 * - Copia el archivo a `filesDir/library/<sha256>/`; **el original del usuario nunca se modifica ni se borra**.
 * - El id es el SHA-256 del contenido: importar dos veces el mismo archivo se detecta como duplicado.
 * - Guarda la representación narrable (capítulos) para no volver a procesar el documento.
 */
class BookStore(private val context: Context) {
    private val root = File(context.filesDir, "library").apply { mkdirs() }

    fun list(): List<StoredBook> = root.listFiles().orEmpty()
        .filter { File(it, MANIFEST).isFile }
        .mapNotNull { runCatching { load(it) }.getOrNull() }
        .sortedByDescending { File(root, it.id).lastModified() }

    fun chapters(id: String): List<RawChapter> {
        val f = File(File(root, safeId(id)), CHAPTERS)
        DataInputStream(f.inputStream().buffered()).use { input ->
            val n = input.readInt()
            return List(n) { RawChapter(readString(input), readString(input)) }
        }
    }

    /** Borra la copia administrada y sus datos derivados. No toca el archivo original del usuario. */
    fun delete(id: String) = File(root, safeId(id)).deleteRecursively()

    /**
     * Importa un documento desde un [uri] del Storage Access Framework o de "Compartir".
     * Devuelve el libro existente si ya estaba importado (duplicado).
     */
    fun import(
        uri: Uri,
        onProgress: (ImportProgress) -> Unit = {},
        isCancelled: () -> Boolean = { false },
        /** Si el PDF no tiene texto, reconocerlo con OCR local (lento: el usuario lo pide explícitamente). */
        allowOcr: Boolean = false,
        /** null = automático: copia para documentos; referencia para audio si el permiso es persistente. */
        mode: StorageMode? = null,
    ): StoredBook {
        onProgress(ImportProgress.Copying)
        val name = displayName(uri) ?: "documento"
        if (looksLikeAudio(uri, name)) return importAudio(listOf(uri), name.substringBeforeLast('.'), mode)
        val tmp = File(context.cacheDir, "import-${System.nanoTime()}").apply { parentFile?.mkdirs() }
        try {
            val md = MessageDigest.getInstance("SHA-256")
            var size = 0L
            (context.contentResolver.openInputStream(uri) ?: throw DocumentException(DocumentError.CORRUPT, "No se pudo abrir el archivo")).use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(256 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        size += n
                        if (size > MAX_IMPORT_BYTES) throw DocumentException(DocumentError.TOO_LARGE, "El archivo supera ${MAX_IMPORT_BYTES / 1_000_000} MB")
                        md.update(buf, 0, n)
                        out.write(buf, 0, n)
                    }
                }
            }
            val id = md.digest().joinToString("") { "%02x".format(it) }
            val dir = File(root, id)
            if (File(dir, MANIFEST).isFile) return load(dir).also { dir.setLastModified(System.currentTimeMillis()) }

            val format = FormatDetector.detect(tmp, name) ?: throw DocumentException(DocumentError.UNSUPPORTED, "Formato no reconocido: $name")
            onProgress(ImportProgress.Processing)
            val parsed = when {
                format == DocumentFormat.PDF -> try {
                    PdfExtractor(context).parse(tmp, name, { p, t -> onProgress(ImportProgress.ReadingPages(p, t)) }, isCancelled)
                } catch (e: DocumentException) {
                    if (e.error != DocumentError.NO_TEXT || !allowOcr) throw e
                    // OCR reanudable: el texto de cada página queda en caché por hash del archivo.
                    val work = File(context.cacheDir, "ocr/$id")
                    PdfOcr(context).parse(tmp, work, name, { onProgress(ImportProgress.Recognizing(it.page, it.total)) }, isCancelled)
                        .also { work.deleteRecursively() }
                }
                format.isAudio -> throw DocumentException(DocumentError.UNSUPPORTED, "Los audiolibros MP3/M4B se incorporan con la biblioteca (fase 3)")
                else -> DocumentImporter.parseText(tmp, name)
            }
            val staging = File(root, ".$id.tmp").apply { deleteRecursively(); mkdirs() }
            val ext = format.extensions.first()
            val reference = mode == StorageMode.REFERENCE && persist(uri)
            if (!reference) tmp.copyTo(File(staging, "original.$ext"))
            save(staging, id, name, parsed, if (reference) StorageMode.REFERENCE else StorageMode.MANAGED_COPY, if (reference) listOf(uri.toString()) else emptyList())
            if (!staging.renameTo(dir)) throw DocumentException(DocumentError.CORRUPT, "No se pudo guardar el libro")
            return load(dir)
        } finally {
            tmp.delete()
        }
    }

    private fun save(dir: File, id: String, originalName: String, book: ParsedBook, mode: StorageMode = StorageMode.MANAGED_COPY, sources: List<String> = emptyList()) {
        book.cover?.let { File(dir, COVER).writeBytes(it.bytes) }
        DataOutputStream(File(dir, CHAPTERS).outputStream().buffered()).use { out ->
            out.writeInt(book.chapters.size)
            book.chapters.forEach { writeString(out, it.title); writeString(out, it.text) }
        }
        val m: BookMetadata = book.metadata
        Properties().apply {
            setProperty("id", id)
            setProperty("title", m.title ?: originalName)
            setProperty("authors", m.authors.joinToString("\u001F"))
            setProperty("format", book.format.name)
            m.language?.let { setProperty("language", it) }
            m.isbn?.let { setProperty("isbn", it) }
            m.publisher?.let { setProperty("publisher", it) }
            m.year?.let { setProperty("year", it.toString()) }
            m.description?.let { setProperty("description", it.take(4000)) }
            setProperty("chapters", book.chapters.size.toString())
            setProperty("chars", book.totalChars.toString())
            setProperty("warnings", book.warnings.joinToString("\u001F"))
            setProperty("textVersion", "${book.extractorVersion};${NARRATION_TEXT_VERSION}")
            setProperty("originalName", originalName)
            setProperty("storageMode", mode.name)
            setProperty("sources", sources.joinToString("\u001F"))
            File(dir, MANIFEST).outputStream().use { store(it, "KB-PLAYBOOK") }
        }
    }

    // ---------------- Audiolibros (MP3, M4B/M4A) ----------------

    private fun looksLikeAudio(uri: Uri, name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        if (ext in AUDIO_EXTENSIONS) return true
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
        return mime.startsWith("audio/")
    }

    /**
     * Importa un audiolibro formado por uno o varios archivos (p. ej. una carpeta de MP3). El audio no se
     * vuelve a sintetizar: se reproduce tal cual. En modo referencia no se copia (los audiolibros pesan mucho).
     */
    fun importAudio(uris: List<Uri>, title: String, mode: StorageMode? = null): StoredBook {
        require(uris.isNotEmpty())
        val md = MessageDigest.getInstance("SHA-256")
        uris.forEach { u ->
            (context.contentResolver.openInputStream(u) ?: throw DocumentException(DocumentError.CORRUPT, "No se pudo abrir el audio")).use { input ->
                val buf = ByteArray(256 * 1024)
                while (true) { val n = input.read(buf); if (n < 0) break; md.update(buf, 0, n) }
            }
        }
        val id = md.digest().joinToString("") { "%02x".format(it) }
        val dir = File(root, id)
        if (File(dir, MANIFEST).isFile) return load(dir)

        val staging = File(root, ".$id.tmp").apply { deleteRecursively(); mkdirs() }
        val wantReference = mode != StorageMode.MANAGED_COPY
        val reference = wantReference && uris.all { persist(it) }
        val sources = uris.mapIndexed { i, u ->
            if (reference) u.toString() else {
                val ext = (displayName(u) ?: "a.mp3").substringAfterLast('.', "mp3").lowercase().takeIf { it in AUDIO_EXTENSIONS } ?: "mp3"
                val f = File(staging, "audio-%03d.%s".format(i, ext))
                context.contentResolver.openInputStream(u)!!.use { inp -> f.outputStream().use { inp.copyTo(it) } }
                f.absolutePath.replace(staging.absolutePath, dir.absolutePath)
            }
        }
        // Metadatos y portada del primer archivo; duración y capítulos de todos.
        var bookTitle = title; var author: String? = null; var cover: ByteArray? = null; var year: Int? = null; var genre: String? = null
        val chapters = mutableListOf<AudioChapterRef>()
        var total = 0L
        uris.forEachIndexed { i, u ->
            val mmr = android.media.MediaMetadataRetriever()
            try {
                mmr.setDataSource(context, u)
                val dur = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                val fileTitle = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_TITLE)
                if (i == 0) {
                    val album = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_ALBUM)
                    bookTitle = (if (uris.size > 1) album else album ?: fileTitle)?.takeIf { it.isNotBlank() } ?: title
                    author = (mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_AUTHOR)
                        ?: mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                        ?: mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_ARTIST))?.takeIf { it.isNotBlank() }
                    cover = mmr.embeddedPicture
                    year = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_YEAR)?.take(4)?.toIntOrNull()
                    genre = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_GENRE)?.takeIf { it.isNotBlank() }
                }
                val inner = runCatching {
                    context.contentResolver.openFileDescriptor(u, "r")?.use { pfd ->
                        java.io.FileInputStream(pfd.fileDescriptor).channel.use { Mp4Chapters.read(it) }
                    }
                }.getOrNull().orEmpty()
                if (inner.size > 1) {
                    inner.forEach { c -> chapters += AudioChapterRef(c.title, i, c.startMs) }
                } else {
                    val fallback = if (uris.size > 1) (fileTitle?.takeIf { it.isNotBlank() } ?: displayName(u)?.substringBeforeLast('.') ?: "Parte ${i + 1}") else bookTitle
                    chapters += AudioChapterRef(fallback, i, 0)
                }
                total += dur
            } catch (e: Exception) {
                staging.deleteRecursively()
                throw DocumentException(DocumentError.CORRUPT, "Audio dañado o no compatible: ${e.message}", e)
            } finally {
                mmr.release()
            }
        }
        cover?.let { File(staging, COVER).writeBytes(it) }
        DataOutputStream(File(staging, CHAPTERS).outputStream().buffered()).use { out ->
            out.writeInt(chapters.size)
            chapters.forEach { writeString(out, it.title); writeString(out, "") }
        }
        File(staging, AUDIO_CHAPTERS).writeText(chapters.joinToString("\n") { "${it.fileIndex}\t${it.startMs}" })
        val format = if (uris.all { (displayName(it) ?: "").lowercase().endsWith(".mp3") }) DocumentFormat.MP3 else DocumentFormat.M4B
        Properties().apply {
            setProperty("id", id); setProperty("title", bookTitle)
            setProperty("authors", author.orEmpty()); setProperty("format", format.name)
            setProperty("chapters", chapters.size.toString()); setProperty("chars", "0")
            setProperty("warnings", ""); setProperty("textVersion", "audio-1")
            setProperty("originalName", displayName(uris.first()).orEmpty())
            setProperty("storageMode", (if (reference) StorageMode.REFERENCE else StorageMode.MANAGED_COPY).name)
            setProperty("sources", sources.joinToString("\u001F"))
            setProperty("durationMs", total.toString())
            year?.let { setProperty("year", it.toString()) }
            genre?.let { setProperty("genre", it) }
            File(staging, MANIFEST).outputStream().use { store(it, "KB-PLAYBOOK") }
        }
        if (!staging.renameTo(dir)) throw DocumentException(DocumentError.CORRUPT, "No se pudo guardar el audiolibro")
        return load(dir)
    }

    /** Pide permiso persistente de lectura (selector de documentos o carpetas). Falla para URIs temporales de "Compartir". */
    private fun persist(uri: Uri): Boolean = runCatching {
        context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION); true
    }.getOrDefault(false) || context.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }

    /** ¿El original referenciado sigue disponible? */
    fun isAvailable(source: String): Boolean = runCatching {
        if (source.startsWith("/")) File(source).isFile
        else context.contentResolver.openFileDescriptor(source.toUri(), "r")?.use { true } ?: false
    }.getOrDefault(false)

    private fun load(dir: File): StoredBook {
        val p = Properties().apply { File(dir, MANIFEST).inputStream().use { load(it) } }
        fun list(key: String) = p.getProperty(key).orEmpty().split('\u001F').filter { it.isNotBlank() }
        return StoredBook(
            id = p.getProperty("id"),
            title = p.getProperty("title"),
            authors = list("authors"),
            format = DocumentFormat.valueOf(p.getProperty("format")),
            language = p.getProperty("language"),
            chapterCount = p.getProperty("chapters").toInt(),
            totalChars = p.getProperty("chars").toInt(),
            coverFile = File(dir, COVER).takeIf { it.isFile },
            warnings = list("warnings"),
            textVersion = p.getProperty("textVersion"),
            originalName = p.getProperty("originalName").orEmpty(),
            storageMode = runCatching { StorageMode.valueOf(p.getProperty("storageMode")) }.getOrDefault(StorageMode.MANAGED_COPY),
            sources = list("sources"),
            durationMs = p.getProperty("durationMs")?.toLongOrNull(),
            audioChapters = File(dir, AUDIO_CHAPTERS).takeIf { it.isFile }?.readLines()?.mapIndexedNotNull { i, l ->
                val parts = l.split('\t'); if (parts.size != 2) null else AudioChapterRef("", parts[0].toInt(), parts[1].toLong())
            }.orEmpty(),
            isbn = p.getProperty("isbn"),
            publisher = p.getProperty("publisher"),
            year = p.getProperty("year")?.toIntOrNull(),
            description = p.getProperty("description"),
        )
    }

    private fun displayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment

    private fun safeId(id: String): String {
        require(id.matches(Regex("[0-9a-f]{64}"))) { "Id de libro inválido" }
        return id
    }

    private fun writeString(out: DataOutputStream, s: String) {
        val b = s.toByteArray(Charsets.UTF_8); out.writeInt(b.size); out.write(b)
    }

    private fun readString(input: DataInputStream): String {
        val n = input.readInt(); require(n in 0..MAX_IMPORT_BYTES) ; val b = ByteArray(n); input.readFully(b); return String(b, Charsets.UTF_8)
    }

    companion object {
        const val MAX_IMPORT_BYTES = 512 * 1024 * 1024
        /** Versión de la preparación de texto para narración (normalizador y segmentador). */
        const val NARRATION_TEXT_VERSION = "narr-1"
        private const val MANIFEST = "book.properties"
        private const val CHAPTERS = "chapters.bin"
        private const val COVER = "cover.img"
        private const val AUDIO_CHAPTERS = "audio_chapters.tsv"
        val AUDIO_EXTENSIONS = setOf("mp3", "m4b", "m4a", "aac", "ogg", "opus", "flac")

        val IMPORT_MIME_TYPES = arrayOf(
            "application/epub+zip", "application/pdf", "text/plain", "text/html", "application/xhtml+xml",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/x-fictionbook+xml", "application/x-fictionbook", "application/octet-stream", "application/zip",
            "audio/mpeg", "audio/mp4", "audio/x-m4b", "audio/x-m4a", "audio/aac",
        )
    }
}
