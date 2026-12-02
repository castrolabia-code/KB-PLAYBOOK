package com.castrolabs.kbplaybook.engine.documents

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.RandomAccessFile
import kotlin.test.Test
import kotlin.test.assertEquals

class Mp4ChaptersTest {
    private fun atom(type: String, body: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(); val d = DataOutputStream(out)
        d.writeInt(8 + body.size); d.writeBytes(type); d.write(body); return out.toByteArray()
    }

    private fun chpl(chapters: List<Pair<Long, String>>): ByteArray {
        val out = ByteArrayOutputStream(); val d = DataOutputStream(out)
        d.writeByte(1); d.write(byteArrayOf(0, 0, 0)); d.writeByte(0); d.writeByte(chapters.size)
        chapters.forEach { (ms, title) -> d.writeLong(ms * 10_000); val b = title.toByteArray(); d.writeByte(b.size); d.write(b) }
        return out.toByteArray()
    }

    @Test
    fun leeCapitulosNero() {
        val file = File.createTempFile("libro", ".m4b")
        file.writeBytes(
            atom("ftyp", "M4B mp42".toByteArray()) +
                atom("moov", atom("mvhd", ByteArray(20)) + atom("udta", atom("chpl", chpl(listOf(0L to "Prólogo", 61_500L to "Capítulo 1", 3_600_000L to "")))) ) +
                atom("mdat", ByteArray(1000)),
        )
        val chapters = RandomAccessFile(file, "r").use { Mp4Chapters.read(it.channel) }
        assertEquals(listOf(AudioChapter("Prólogo", 0), AudioChapter("Capítulo 1", 61_500), AudioChapter("Capítulo 3", 3_600_000)), chapters)
    }

    @Test
    fun sinCapitulosOArchivoRaroDevuelveVacio() {
        val f = File.createTempFile("sin-capitulos", ".m4a").apply { writeBytes(atom("ftyp", ByteArray(8)) + atom("mdat", ByteArray(10))) }
        assertEquals(emptyList(), RandomAccessFile(f, "r").use { Mp4Chapters.read(it.channel) })
        val g = File.createTempFile("archivo-raro", ".m4a").apply { writeBytes(byteArrayOf(0, 0, 0, 99, 1, 2)) }
        assertEquals(emptyList(), RandomAccessFile(g, "r").use { Mp4Chapters.read(it.channel) })
    }
}
