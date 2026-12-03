package com.castrolabs.kbplaybook.core.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** Señales sintéticas: "voz" = tono modulado en sílabas con pausas; "ruido" = ruido blanco. */
class VoiceSampleCheckTest {
    private val sr = 24_000

    private fun speechLike(seconds: Double, amp: Float, noiseAmp: Float, seed: Int = 1): FloatArray {
        val rnd = Random(seed)
        val n = (seconds * sr).toInt()
        return FloatArray(n) { i ->
            val t = i.toDouble() / sr
            // Sílabas de 200 ms con 100 ms de pausa.
            val voiced = (t % 0.3) < 0.2
            val v = if (voiced) amp * sin(2 * PI * 180 * t).toFloat() * sin(PI * (t % 0.3) / 0.2).toFloat() else 0f
            v + noiseAmp * (rnd.nextFloat() * 2 - 1)
        }
    }

    @Test
    fun grabacionLimpiaPasa() {
        val r = VoiceSampleCheck.analyze(speechLike(10.0, 0.3f, 0.001f), sr)
        assertTrue("informe $r", r.ok)
        assertTrue(r.snrDb > 30)
        assertTrue(r.speechSeconds in 5.0..10.0)
    }

    @Test
    fun grabacionCortaSeRechaza() {
        val r = VoiceSampleCheck.analyze(speechLike(3.0, 0.3f, 0.001f), sr)
        assertEquals(setOf(VoiceSampleIssue.TOO_SHORT), r.issues)
    }

    @Test
    fun ruidoDeFondoSeDetecta() {
        val r = VoiceSampleCheck.analyze(speechLike(10.0, 0.3f, 0.12f), sr)
        assertTrue("informe $r", VoiceSampleIssue.NOISY in r.issues)
    }

    @Test
    fun saturacionSeDetecta() {
        val s = speechLike(10.0, 1.6f, 0.001f).map { it.coerceIn(-1f, 1f) }.toFloatArray()
        val r = VoiceSampleCheck.analyze(s, sr)
        assertTrue("informe $r", VoiceSampleIssue.CLIPPED in r.issues)
    }

    @Test
    fun silencioSeRechaza() {
        val r = VoiceSampleCheck.analyze(FloatArray(sr * 10), sr)
        assertTrue(VoiceSampleIssue.TOO_QUIET in r.issues)
        assertTrue(VoiceSampleIssue.TOO_SHORT in r.issues)
    }
}
