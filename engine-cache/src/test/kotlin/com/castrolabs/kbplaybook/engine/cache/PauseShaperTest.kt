package com.castrolabs.kbplaybook.engine.cache

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PauseShaperTest {
    private val sr = 10_000
    private fun tone(ms: Int) = FloatArray(sr * ms / 1000) { 0.3f }
    private fun silence(ms: Int) = FloatArray(sr * ms / 1000)
    private fun cat(vararg p: FloatArray): FloatArray { val o = FloatArray(p.sumOf { it.size }); var i = 0; for (x in p) { x.copyInto(o, i); i += x.size }; return o }

    @Test
    fun acortaPausasSinSignoYConservaLasDeLosSignos() {
        // sonido · 400 ms (coma) · sonido · 350 ms (inventada) · sonido · 300 ms (inventada) · sonido
        val pcm = cat(silence(200), tone(500), silence(400), tone(500), silence(350), tone(500), silence(300), tone(500), silence(200))
        val r = PauseShaper.shape(pcm, sr, keep = 1)
        assertEquals(2, r.shortened)
        assertEquals((350 - 120 + 300 - 120).toLong(), r.removedMs)
        assertEquals(pcm.size - sr * 410 / 1000, r.samples.size)
    }

    @Test
    fun noTocaPausasCortasNiBordes() {
        val pcm = cat(silence(500), tone(300), silence(150), tone(300), silence(500))
        val r = PauseShaper.shape(pcm, sr, keep = 0)
        assertEquals(0, r.shortened)
        assertTrue(r.samples === pcm)
    }

    @Test
    fun cuentaLosSignosInternos() {
        assertEquals(0, PauseShaper.punctuationPauses("Cuando el tren salió de la estación todavía era de noche."))
        assertEquals(3, PauseShaper.punctuationPauses("Llegó, miró y, sin decir nada, se fue."))
    }
}
