package com.castrolabs.kbplaybook.extras

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer

/** Metadatos de un archivo exportado (estilo iTunes, los leen casi todos los reproductores). */
data class AudioTags(
    val title: String, val artist: String?, val album: String?, val genre: String?, val comment: String?,
    val track: Int?, val trackTotal: Int?, val cover: ByteArray?, val year: Int? = null,
)

/**
 * Agrega `moov/udta/meta/ilst` a un M4A generado por MediaMuxer. Solo modifica el archivo si `moov` es la última
 * caja (lo habitual en MediaMuxer): así no se desplazan los datos de audio ni sus índices (stco).
 * Devuelve false si no pudo etiquetar (el audio queda intacto).
 */
object Mp4Tags {
    fun write(file: File, tags: AudioTags): Boolean {
        RandomAccessFile(file, "rw").use { f ->
            var pos = 0L
            var moovPos = -1L; var moovSize = 0L
            val len = f.length()
            while (pos + 8 <= len) {
                f.seek(pos)
                var size = f.readInt().toLong() and 0xFFFFFFFFL
                val type = ByteArray(4).also { f.readFully(it) }.toString(Charsets.ISO_8859_1)
                if (size == 1L) size = f.readLong() else if (size == 0L) size = len - pos
                if (size < 8) return false
                if (type == "moov") { moovPos = pos; moovSize = size }
                pos += size
            }
            if (moovPos < 0 || moovSize > Int.MAX_VALUE) return false
            f.seek(moovPos + 8)
            val inner = ByteArray((moovSize - 8).toInt()).also { f.readFully(it) }
            // Si ya hay udta dentro de moov, no se toca (evita duplicar).
            var p = 0
            while (p + 8 <= inner.size) {
                val s = ByteBuffer.wrap(inner, p, 4).int
                if (String(inner, p + 4, 4, Charsets.ISO_8859_1) == "udta") return false
                if (s < 8) return false
                p += s
            }
            val udta = udta(tags)
            if (moovPos + moovSize == len) {
                // moov al final: se agranda en el lugar.
                f.seek(len); f.write(udta)
                f.seek(moovPos); f.writeInt((moovSize + udta.size).toInt())
            } else {
                // moov antes del audio (MediaMuxer lo pone al principio cuando entra): la caja vieja pasa a ser "free"
                // y se escribe una copia completa al final. Los datos de audio no se mueven, así que sus índices siguen valiendo.
                val newSize = (moovSize + udta.size).toInt()
                f.seek(len)
                f.writeInt(newSize); f.write("moov".toByteArray(Charsets.ISO_8859_1)); f.write(inner); f.write(udta)
                f.seek(moovPos + 4); f.write("free".toByteArray(Charsets.ISO_8859_1))
            }
            return true
        }
    }

    private fun box(type: String, vararg payload: ByteArray): ByteArray {
        val body = payload.fold(ByteArray(0)) { a, b -> a + b }
        return ByteBuffer.allocate(8 + body.size).putInt(8 + body.size).put(type.toByteArray(Charsets.ISO_8859_1)).put(body).array()
    }

    /** Caja `data` con su tipo (1 = UTF-8, 0 = binario, 13 = JPEG, 14 = PNG). */
    private fun data(kind: Int, value: ByteArray) = box("data", ByteBuffer.allocate(8).putInt(kind).putInt(0).array(), value)
    private fun text(type: String, v: String?) = v?.takeIf { it.isNotBlank() }?.let { box(type, data(1, it.take(255).toByteArray(Charsets.UTF_8))) } ?: ByteArray(0)

    fun udta(t: AudioTags): ByteArray {
        val items = ByteArrayOutputStream()
        items.write(text("©nam", t.title))
        items.write(text("©ART", t.artist))
        items.write(text("aART", t.artist))
        items.write(text("©alb", t.album))
        items.write(text("©gen", t.genre))
        items.write(text("©cmt", t.comment))
        t.year?.let { items.write(text("©day", it.toString())) }
        if (t.track != null) {
            val trkn = ByteBuffer.allocate(8).putShort(0).putShort(t.track.toShort()).putShort((t.trackTotal ?: 0).toShort()).putShort(0).array()
            items.write(box("trkn", data(0, trkn)))
        }
        t.cover?.let { c ->
            val png = c.size > 4 && c[0] == 0x89.toByte() && c[1] == 'P'.code.toByte()
            items.write(box("covr", data(if (png) 14 else 13, c)))
        }
        val hdlr = box("hdlr", ByteArray(4), ByteArray(4), "mdir".toByteArray(), "appl".toByteArray(), ByteArray(9))
        val meta = box("meta", ByteArray(4), hdlr, box("ilst", items.toByteArray()))
        return box("udta", meta)
    }

    /** Lee el título (©nam) de un M4A etiquetado; para pruebas. */
    fun readTitle(file: File): String? {
        val b = file.readBytes()
        val key = byteArrayOf(0xA9.toByte(), 'n'.code.toByte(), 'a'.code.toByte(), 'm'.code.toByte())
        for (i in 4 until b.size - 4) {
            if (b[i] == key[0] && b[i + 1] == key[1] && b[i + 2] == key[2] && b[i + 3] == key[3]) {
                val size = ByteBuffer.wrap(b, i - 4, 4).int
                // ©nam [data(size,type,locale) valor]
                val valueStart = i + 4 + 16
                val valueEnd = i - 4 + size
                if (valueEnd in valueStart..b.size) return String(b, valueStart, valueEnd - valueStart, Charsets.UTF_8)
            }
        }
        return null
    }
}
