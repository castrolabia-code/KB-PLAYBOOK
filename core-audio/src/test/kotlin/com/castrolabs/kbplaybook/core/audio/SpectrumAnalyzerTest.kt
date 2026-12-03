package com.castrolabs.kbplaybook.core.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SpectrumAnalyzerTest {
    private fun tone(freq: Double, rate: Int, n: Int, amp: Float = 0.8f) = FloatArray(n) { (sin(2 * PI * freq * it / rate) * amp).toFloat() }

    @Test
    fun silencioNoProduceMovimiento() {
        val f = SpectrumAnalyzer().analyze(FloatArray(1024), 44_100, smoothing = 0f)
        assertTrue(f.bands.all { it == 0f }, "sin audio no hay barras")
        assertEquals(0f, f.level)
    }

    @Test
    fun tonoGraveYAgudoActivanBandasDistintas() {
        val a = SpectrumAnalyzer(bandCount = 16)
        val grave = a.analyze(tone(150.0, 44_100, 1024), 44_100, smoothing = 0f).bands
        val agudo = SpectrumAnalyzer(bandCount = 16).analyze(tone(6_000.0, 44_100, 1024), 44_100, smoothing = 0f).bands
        val picoGrave = grave.indices.maxBy { grave[it] }
        val picoAgudo = agudo.indices.maxBy { agudo[it] }
        assertTrue(picoGrave < 5, "150 Hz en bandas bajas (fue $picoGrave)")
        assertTrue(picoAgudo > 10, "6 kHz en bandas altas (fue $picoAgudo)")
    }

    @Test
    fun nivelCreceConLaAmplitud() {
        val bajo = SpectrumAnalyzer().analyze(tone(440.0, 22_050, 1024, 0.05f), 22_050).level
        val alto = SpectrumAnalyzer().analyze(tone(440.0, 22_050, 1024, 0.5f), 22_050).level
        assertTrue(alto > bajo)
    }

    @Test
    fun fftDeUnaDeltaEsPlana() {
        val re = FloatArray(8).also { it[0] = 1f }; val im = FloatArray(8)
        SpectrumAnalyzer.fft(re, im)
        re.forEach { assertEquals(1f, it, 1e-5f) }
    }

    @Test
    fun ringBufferYConversionEstereo() {
        val ring = PcmRingBuffer(8)
        ring.write(floatArrayOf(1f, 2f, 3f, 4f, 5f, 6f, 7f, 8f, 9f, 10f), 10, 16_000)
        val out = FloatArray(4); ring.latest(out)
        assertEquals(listOf(7f, 8f, 9f, 10f), out.toList())
        val bb = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putShort(16384).putShort(-16384).putShort(32767).putShort(32767)
        bb.flip()
        val mono = FloatArray(4)
        assertEquals(2, PcmConvert.int16ToMono(bb, 2, mono))
        assertEquals(0f, mono[0], 1e-4f); assertTrue(mono[1] > 0.99f)
    }
}
