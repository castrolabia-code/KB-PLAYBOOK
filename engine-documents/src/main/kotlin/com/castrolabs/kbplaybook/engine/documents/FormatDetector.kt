package com.castrolabs.kbplaybook.engine.documents

import java.io.File
import java.util.zip.ZipFile

/** Detecta el formato por contenido (firmas) y, como respaldo, por extensión. */
object FormatDetector {
    fun detect(file: File, displayName: String = file.name): DocumentFormat? {
        val head = ByteArray(64)
        val n = file.inputStream().use { it.read(head) }.coerceAtLeast(0)
        val h = head.copyOf(n)
        fun startsWith(vararg b: Int) = h.size >= b.size && b.indices.all { (h[it].toInt() and 0xFF) == b[it] }
        val ext = displayName.substringAfterLast('.', "").lowercase()
        return when {
            startsWith(0x25, 0x50, 0x44, 0x46) -> DocumentFormat.PDF // %PDF
            startsWith(0x50, 0x4B, 0x03, 0x04) -> zipKind(file, ext)
            startsWith(0x49, 0x44, 0x33) -> DocumentFormat.MP3 // ID3
            n >= 2 && (h[0].toInt() and 0xFF) == 0xFF && (h[1].toInt() and 0xE0) == 0xE0 && ext == "mp3" -> DocumentFormat.MP3
            n >= 8 && String(h, 4, 4, Charsets.ISO_8859_1) == "ftyp" -> DocumentFormat.M4B
            else -> {
                val text = String(h, Charsets.ISO_8859_1).lowercase()
                when {
                    ext == "fb2" || (text.contains("<?xml") && peekContains(file, "<fictionbook")) -> DocumentFormat.FB2
                    ext in DocumentFormat.HTML.extensions || text.contains("<html") || text.contains("<!doctype html") -> DocumentFormat.HTML
                    ext in DocumentFormat.TXT.extensions -> DocumentFormat.TXT
                    else -> DocumentFormat.entries.firstOrNull { ext in it.extensions && !it.isAudio }
                }
            }
        }
    }

    private fun zipKind(file: File, ext: String): DocumentFormat? = runCatching {
        ZipFile(file).use { z ->
            val mimetype = z.getEntry("mimetype")?.let { e -> z.getInputStream(e).use { String(it.readNBytes(64)).trim() } }
            when {
                mimetype == "application/epub+zip" || z.getEntry("META-INF/container.xml") != null -> DocumentFormat.EPUB
                z.getEntry("word/document.xml") != null -> DocumentFormat.DOCX
                z.entries().asSequence().any { it.name.lowercase().endsWith(".fb2") } -> DocumentFormat.FB2
                else -> null
            }
        }
    }.getOrNull() ?: if (ext == "epub") DocumentFormat.EPUB else null

    private fun peekContains(file: File, needle: String): Boolean =
        file.inputStream().use { String(it.readNBytes(4096), Charsets.ISO_8859_1).lowercase().contains(needle) }
}
