package com.castrolabs.kbplaybook.core.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

/** Señales sintéticas (tonos y silencios), nunca voces reales. */
class VoiceSampleImportTest {

    private fun tone(rate: Int, seconds: Double, f: Double, amp: Float = 0.5f) =
        FloatArray((rate * seconds).toInt()) { amp * sin(2 * PI * f * it / rate).toFloat() }

    private fun rms(x: FloatArray, from: Int = 0, to: Int = x.size): Double {
        var s = 0.0
        for (i in from until to) s += x[i].toDouble() * x[i]
        return sqrt(s / (to - from))
    }

    /** "Voz" sintética: sílabas de 200 ms con pausas de 100 ms. */
    private fun syllables(rate: Int, seconds: Double, amp: Float) = FloatArray((rate * seconds).toInt()) { i ->
        val t = i.toDouble() / rate
        if ((t % 0.3) < 0.2) amp * sin(2 * PI * 180 * t).toFloat() * sin(PI * (t % 0.3) / 0.2).toFloat() else 0f
    }

    @Test
    fun monoPromediaCanales() {
        val st = floatArrayOf(1f, 0f, 0.5f, -0.5f, -1f, -1f)
        val m = VoiceSampleImport.toMono(st, 2)
        assertEquals(listOf(0.5f, 0f, -1f), m.toList())
    }

    @Test
    fun remuestreoConservaUnTonoDeVozYEliminaLoQueNoEntra() {
        // 440 Hz pasa de 48 kHz a 24 kHz casi sin cambio de nivel.
        val pass = VoiceSampleImport.resample(tone(48_000, 1.0, 440.0), 48_000, 24_000)
        assertEquals(24_000, pass.size)
        assertEquals(0.5 / sqrt(2.0), rms(pass, 1000, 23_000), 0.01)
        // 15 kHz no cabe en 24 kHz (máximo 12 kHz): debe quedar atenuado y no reaparecer como un tono falso.
        val stop = VoiceSampleImport.resample(tone(48_000, 1.0, 15_000.0), 48_000, 24_000)
        assertTrue("rms=${rms(stop, 1000, 23_000)}", rms(stop, 1000, 23_000) < 0.01)
        // 44,1 kHz → 24 kHz, la frecuencia habitual de los CD y de muchas interfaces.
        val cd = VoiceSampleImport.resample(tone(44_100, 1.0, 300.0), 44_100, 24_000)
        assertEquals(24_000, cd.size)
        assertEquals(0.5 / sqrt(2.0), rms(cd, 1000, 23_000), 0.01)
        // Subir de 16 kHz a 24 kHz también funciona.
        assertEquals(24_000, VoiceSampleImport.resample(tone(16_000, 1.0, 200.0), 16_000, 24_000).size)
    }

    @Test
    fun eligeElTramoConMasVoz() {
        val rate = 24_000
        // 8 s de silencio, 12 s de "voz", 10 s de silencio.
        val x = FloatArray(0) + FloatArray(rate * 8) + syllables(rate, 12.0, 0.3f) + FloatArray(rate * 10)
        val start = VoiceSampleImport.bestSegmentStart(x, rate, 10)
        assertTrue("inicio=${start / rate.toDouble()} s", start in rate * 8..rate * 10)
    }

    @Test
    fun preparaUnaTomaDeEstudioBajaYEstereoAMuestraValida() {
        // Toma a 48 kHz, nivel bajo (-30 dBFS de pico), con 5 s de silencio al principio.
        val rate = 48_000
        val mono = FloatArray(rate * 5) + syllables(rate, 15.0, 0.03f)
        val p = VoiceSampleImport.prepare(mono, rate, 24_000, 10)
        assertEquals(24_000 * 10, p.samples.size)
        assertTrue("empieza en ${p.startSecond}", p.startSecond >= 4.5)
        val peak = p.samples.maxOf { abs(it) }
        assertEquals(VoiceSampleImport.TARGET_PEAK.toDouble(), peak.toDouble(), 0.02)
        val report = VoiceSampleCheck.analyze(p.samples, 24_000)
        assertTrue("informe $report", report.ok)
    }

    @Test
    fun detectaSaturacionAunqueDespuesSeBajeElNivel() {
        val rate = 48_000
        val hot = syllables(rate, 12.0, 3f).map { it.coerceIn(-1f, 1f) }.toFloatArray()
        val p = VoiceSampleImport.prepare(hot, rate, 24_000, 10)
        assertTrue(p.samples.maxOf { abs(it) } <= VoiceSampleImport.TARGET_PEAK + 0.01f)
        assertTrue("informe ${p.check(24_000)}", VoiceSampleIssue.CLIPPED in p.check(24_000).issues)
    }

    @Test
    fun noAmplificaElSilencio() {
        val x = FloatArray(1000)
        assertTrue(VoiceSampleImport.normalizePeak(x).all { it == 0f })
    }

    private fun wav(rate: Int, channels: Int, bits: Int, format: Int, frames: FloatArray, extensible: Boolean = false, extraChunk: Boolean = true): ByteArray {
        val bytesPer = bits / 8
        val data = ByteBuffer.allocate(frames.size * bytesPer).order(ByteOrder.LITTLE_ENDIAN)
        for (s in frames) when {
            format == 3 && bits == 32 -> data.putFloat(s)
            format == 3 -> data.putDouble(s.toDouble())
            bits == 8 -> data.put(((s * 127).toInt() + 128).toByte())
            bits == 16 -> data.putShort((s * 32767).toInt().toShort())
            bits == 24 -> { val v = (s * 8388607).toInt(); data.put(v.toByte()); data.put((v shr 8).toByte()); data.put((v shr 16).toByte()) }
            else -> data.putInt((s * 2147483647.0).toInt())
        }
        val fmtSize = if (extensible) 40 else 16
        val fmt = ByteBuffer.allocate(fmtSize).order(ByteOrder.LITTLE_ENDIAN)
        fmt.putShort((if (extensible) 0xFFFE else format).toShort()).putShort(channels.toShort()).putInt(rate)
            .putInt(rate * channels * bytesPer).putShort((channels * bytesPer).toShort()).putShort(bits.toShort())
        if (extensible) { fmt.putShort(22).putShort(bits.toShort()).putInt(0); fmt.putShort(format.toShort()) }
        val out = ByteArrayOutputStream()
        fun chunk(id: String, body: ByteArray) {
            out.write(id.toByteArray(Charsets.US_ASCII))
            out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(body.size).array())
            out.write(body); if (body.size % 2 == 1) out.write(0)
        }
        out.write("RIFF".toByteArray()); out.write(ByteArray(4)); out.write("WAVE".toByteArray())
        chunk("fmt ", fmt.array())
        if (extraChunk) chunk("LIST", "INFOISFT\u0005\u0000\u0000\u0000test\u0000".toByteArray(Charsets.ISO_8859_1))
        chunk("data", data.array())
        return out.toByteArray()
    }

    @Test
    fun leeLosFormatosWavDeEstudio() {
        val frames = FloatArray(4800) { 0.5f * sin(2 * PI * 300 * it / 48_000).toFloat() }
        val stereo = FloatArray(frames.size * 2) { frames[it / 2] }
        val cases = listOf(
            Triple(16, 1, false), Triple(24, 1, false), Triple(32, 1, false), Triple(8, 1, false), Triple(24, 1, true),
        )
        for ((bits, fmt, ext) in cases) {
            val d = WavReader.read(ByteArrayInputStream(wav(48_000, 2, bits, fmt, stereo, extensible = ext)))
            assertEquals(48_000, d.sampleRate); assertEquals(2, d.channels); assertEquals(4800, d.mono.size)
            assertEquals("bits=$bits ext=$ext", 0.5 / sqrt(2.0), rms(d.mono), if (bits == 8) 0.02 else 0.002)
        }
        for (bits in listOf(32, 64)) {
            val d = WavReader.read(ByteArrayInputStream(wav(44_100, 1, bits, 3, frames)))
            assertEquals(44_100, d.sampleRate)
            assertEquals(0.5 / sqrt(2.0), rms(d.mono), 0.001)
        }
    }

    @Test
    fun limitaLoLeidoYRechazaLoQueNoEsWav() {
        val long = FloatArray(8_000 * 5) { 0.1f }
        val d = WavReader.read(ByteArrayInputStream(wav(8_000, 1, 16, 1, long)), maxSeconds = 2)
        assertEquals(16_000, d.mono.size)
        assertTrue(d.truncated)
        try {
            WavReader.read(ByteArrayInputStream("ID3 no soy un wav".toByteArray()))
            fail("debía rechazarlo")
        } catch (e: UnsupportedAudioException) { /* esperado */ }
        try {
            WavReader.read(ByteArrayInputStream(wav(48_000, 1, 12, 1, FloatArray(0))))
            fail("debía rechazar 12 bits")
        } catch (e: UnsupportedAudioException) { /* esperado */ }
    }
}
