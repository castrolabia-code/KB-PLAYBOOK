package com.castrolabs.kbplaybook.engine.documents

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

/** Capítulo de un audiolibro: título y comienzo en milisegundos. */
data class AudioChapter(val title: String, val startMs: Long)

/**
 * Lee los capítulos de un M4B/M4A desde el átomo Nero `chpl` (moov/udta/chpl), el formato de capítulos
 * más común en audiolibros. Recorre solo las cabeceras de los átomos: no carga el audio en memoria.
 * Si no hay capítulos, devuelve una lista vacía (el libro se reproduce como un solo capítulo).
 */
object Mp4Chapters {
    private const val MAX_ATOM_READ = 4 * 1024 * 1024

    fun read(channel: FileChannel): List<AudioChapter> {
        val moov = findAtom(channel, 0, channel.size(), "moov") ?: return emptyList()
        val udta = findAtom(channel, moov.first, moov.second, "udta") ?: return emptyList()
        val chpl = findAtom(channel, udta.first, udta.second, "chpl") ?: return emptyList()
        val len = (chpl.second - chpl.first).toInt()
        if (len <= 0 || len > MAX_ATOM_READ) return emptyList()
        val buf = ByteBuffer.allocate(len).order(ByteOrder.BIG_ENDIAN)
        channel.read(buf, chpl.first)
        buf.flip()
        return parseChpl(buf)
    }

    /** Contenido de `chpl`: versión(1) flags(3) [reservado(1) si versión 1] cantidad(1 o 4) y entradas (tiempo en 100 ns, largo, título UTF-8). */
    internal fun parseChpl(buf: ByteBuffer): List<AudioChapter> = runCatching {
        val version = buf.get().toInt()
        buf.position(buf.position() + 3)
        val count = if (version == 1) { buf.get(); buf.get().toInt() and 0xFF } else buf.int
        val out = ArrayList<AudioChapter>(count)
        repeat(count) {
            val start100ns = buf.long
            val n = buf.get().toInt() and 0xFF
            val bytes = ByteArray(n).also { b -> buf.get(b) }
            out += AudioChapter(String(bytes, Charsets.UTF_8).trim().ifEmpty { "Capítulo ${out.size + 1}" }, start100ns / 10_000)
        }
        out.sortedBy { it.startMs }
    }.getOrDefault(emptyList())

    /** Busca un átomo hijo dentro de [start, end). Devuelve el rango de su contenido. */
    private fun findAtom(ch: FileChannel, start: Long, end: Long, type: String): Pair<Long, Long>? {
        var pos = start
        val header = ByteBuffer.allocate(16).order(ByteOrder.BIG_ENDIAN)
        while (pos + 8 <= end) {
            header.clear(); header.limit(8)
            if (ch.read(header, pos) < 8) return null
            header.flip()
            var size = header.int.toLong() and 0xFFFFFFFFL
            val t = ByteArray(4).also { header.get(it) }.toString(Charsets.ISO_8859_1)
            var headerLen = 8L
            if (size == 1L) { // tamaño de 64 bits
                header.clear(); header.limit(8)
                if (ch.read(header, pos + 8) < 8) return null
                header.flip(); size = header.long; headerLen = 16
            } else if (size == 0L) {
                size = end - pos
            }
            if (size < headerLen || pos + size > end) return null
            if (t == type) return (pos + headerLen) to (pos + size)
            pos += size
        }
        return null
    }
}
