package com.castrolabs.kbplaybook

import com.castrolabs.kbplaybook.extras.AudioTags
import com.castrolabs.kbplaybook.extras.Mp4Tags
import java.io.File
import java.nio.ByteBuffer
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class Mp4TagsTest {
    private fun box(type: String, body: ByteArray) = ByteBuffer.allocate(8 + body.size).putInt(8 + body.size).put(type.toByteArray()).put(body).array()
    private val audio = ByteArray(1000) { (it % 251).toByte() }
    private val tags = AudioTags("Capítulo uno", "Autora", "Libro", "Ensayo", "Narrado", 1, 3, null)

    /** Recorre las cajas de primer nivel: (tipo, posición, tamaño). */
    private fun boxes(b: ByteArray): List<Triple<String, Int, Int>> {
        val out = mutableListOf<Triple<String, Int, Int>>(); var p = 0
        while (p + 8 <= b.size) { val s = ByteBuffer.wrap(b, p, 4).int; out += Triple(String(b, p + 4, 4), p, s); p += s }
        return out
    }

    private fun check(f: File) {
        val b = f.readBytes()
        val top = boxes(b)
        assertEquals(b.size, top.sumOf { it.third }, "las cajas cubren el archivo")
        val mdat = top.first { it.first == "mdat" }
        assertContentEquals(audio, b.copyOfRange(mdat.second + 8, mdat.second + mdat.third), "el audio no se movió")
        assertEquals(1, top.count { it.first == "moov" })
        assertEquals("Capítulo uno", Mp4Tags.readTitle(f))
    }

    @Test fun moovAlFinal() {
        val f = File.createTempFile("mp4tags", ".m4a")
        f.writeBytes(box("ftyp", "M4A ".toByteArray()) + box("mdat", audio) + box("moov", box("mvhd", ByteArray(100))))
        assertTrue(Mp4Tags.write(f, tags)); check(f)
        assertEquals(false, Mp4Tags.write(f, tags), "no duplica")
        f.delete()
    }

    @Test fun moovAlPrincipio() {
        val f = File.createTempFile("mp4tags", ".m4a")
        f.writeBytes(box("ftyp", "M4A ".toByteArray()) + box("moov", box("mvhd", ByteArray(100))) + box("free", ByteArray(50)) + box("mdat", audio))
        assertTrue(Mp4Tags.write(f, tags)); check(f)
        assertTrue(boxes(f.readBytes()).last().first == "moov")
        f.delete()
    }
}
