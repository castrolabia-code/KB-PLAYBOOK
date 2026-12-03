package com.castrolabs.kbplaybook.engine.cache

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class WavWriterTest {
    @Test
    fun cabeceraYDuracionCorrectas() {
        val f = File(Files.createTempDirectory("wav").toFile(), "a.wav")
        val samples = FloatArray(22_050) { if (it % 2 == 0) 0.5f else -2f } // 1 s, con un valor fuera de rango
        WavWriter.writeMono16(f, samples, 22_050, trailingSilenceMs = 500)
        assertEquals(44L + (22_050 + 11_025) * 2, f.length())
        assertEquals(1_500L, WavWriter.durationMs(f))
        val bytes = f.readBytes()
        assertEquals("RIFF", String(bytes, 0, 4)); assertEquals("WAVE", String(bytes, 8, 4))
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(16384.toShort(), bb.getShort(44)) // 0.5 * 32767 redondeado
        assertEquals((-32767).toShort(), bb.getShort(46)) // -2 recortado a -1
    }

    @Test
    fun lecturaIdaYVuelta() {
        val f = File(Files.createTempDirectory("wav").toFile(), "b.wav")
        val samples = FloatArray(2_400) { ((it % 100) - 50) / 100f }
        WavWriter.writeMono16(f, samples, 24_000)
        val (read, sr) = WavWriter.readMono16(f)
        assertEquals(24_000, sr)
        assertEquals(samples.size, read.size)
        for (i in samples.indices) kotlin.test.assertTrue(kotlin.math.abs(samples[i] - read[i]) < 1e-4f)
    }
}
