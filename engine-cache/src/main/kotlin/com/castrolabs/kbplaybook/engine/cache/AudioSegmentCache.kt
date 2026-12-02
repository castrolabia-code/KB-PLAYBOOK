package com.castrolabs.kbplaybook.engine.cache

import java.io.File

/**
 * Caché persistente de segmentos de audio en un directorio propio.
 *
 * - Nunca lee ni borra nada fuera de [directory] (los documentos originales están en otro lugar).
 * - Libera espacio por antigüedad de uso (LRU por fecha de modificación) al superar [maxBytes].
 * - Los libros en [pinnedBooks] no se liberan automáticamente.
 */
class AudioSegmentCache(
    val directory: File,
    @Volatile var maxBytes: Long,
) {
    private val pinned = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    init {
        require(maxBytes > 0) { "maxBytes debe ser positivo" }
        directory.mkdirs()
    }

    fun pin(bookId: String) { pinned += bookId }
    fun unpin(bookId: String) { pinned -= bookId }
    val pinnedBooks: Set<String> get() = pinned.toSet()

    /** Archivo de destino para [key], dentro del subdirectorio del libro. */
    fun fileFor(key: AudioCacheKey): File = File(bookDir(key.bookId), key.fileName())

    /** Devuelve el archivo si existe y no está vacío; actualiza su fecha de uso. */
    fun get(key: AudioCacheKey): File? {
        val f = fileFor(key)
        if (!f.isFile || f.length() == 0L) return null
        f.setLastModified(System.currentTimeMillis())
        return f
    }

    /**
     * Escribe de forma atómica: el productor escribe en un temporal y se renombra al final, para que un
     * corte a mitad de síntesis nunca deje un WAV truncado considerado válido.
     */
    fun put(key: AudioCacheKey, writer: (File) -> Unit): File {
        val target = fileFor(key)
        target.parentFile.mkdirs()
        val tmp = File(target.parentFile, target.name + ".tmp")
        try {
            writer(tmp)
            check(tmp.isFile && tmp.length() > 0) { "El productor no escribió audio" }
            if (!tmp.renameTo(target)) {
                target.delete()
                check(tmp.renameTo(target)) { "No se pudo mover el audio a la caché" }
            }
        } finally {
            tmp.delete()
        }
        trimToSize()
        return target
    }

    /** Archivo temporal donde un productor asíncrono escribe el audio de [key] antes de [commit]. */
    fun tempFileFor(key: AudioCacheKey): File {
        val target = fileFor(key)
        target.parentFile.mkdirs()
        return File(target.parentFile, target.name + ".tmp")
    }

    /** Publica de forma atómica el temporal de [key]; si está vacío o falta, lo descarta y falla. */
    fun commit(key: AudioCacheKey, tmp: File): File {
        try {
            check(tmp.isFile && tmp.length() > 0) { "El productor no escribió audio" }
            val target = fileFor(key)
            if (!tmp.renameTo(target)) {
                target.delete()
                check(tmp.renameTo(target)) { "No se pudo mover el audio a la caché" }
            }
            trimToSize()
            return target
        } finally {
            tmp.delete()
        }
    }

    fun sizeBytes(): Long = audioFiles().sumOf { it.length() }

    fun bookSizeBytes(bookId: String): Long =
        bookDir(bookId).listFiles().orEmpty().filter { it.isFile }.sumOf { it.length() }

    /** Borra el audio generado de un libro (no toca el documento original). */
    fun clearBook(bookId: String) {
        bookDir(bookId).listFiles().orEmpty().filter { it.isFile }.forEach { it.delete() }
        bookDir(bookId).delete()
    }

    fun clearAll() {
        directory.listFiles().orEmpty().forEach { d ->
            if (d.isDirectory) d.listFiles().orEmpty().filter { it.isFile }.forEach { it.delete() }
            d.delete()
        }
    }

    /** Libera los archivos usados hace más tiempo hasta quedar bajo [maxBytes]. */
    @Synchronized
    fun trimToSize() {
        var total = sizeBytes()
        if (total <= maxBytes) return
        val candidates = directory.listFiles().orEmpty()
            .filter { it.isDirectory && it.name !in pinnedDirNames() }
            .flatMap { it.listFiles().orEmpty().filter { f -> f.isFile && f.name.endsWith(".wav") } }
            .sortedBy { it.lastModified() }
        for (f in candidates) {
            if (total <= maxBytes) break
            val len = f.length()
            if (f.delete()) total -= len
        }
    }

    private fun audioFiles(): List<File> = directory.listFiles().orEmpty()
        .filter { it.isDirectory }
        .flatMap { it.listFiles().orEmpty().filter { f -> f.isFile && f.name.endsWith(".wav") } }

    private fun pinnedDirNames(): Set<String> = pinned.map { dirName(it) }.toSet()

    private fun bookDir(bookId: String) = File(directory, dirName(bookId))

    /** El id del libro se convierte en hash para impedir rutas maliciosas (`../`). */
    private fun dirName(bookId: String) = AudioCacheKey.sha256Hex(bookId).take(24)
}
