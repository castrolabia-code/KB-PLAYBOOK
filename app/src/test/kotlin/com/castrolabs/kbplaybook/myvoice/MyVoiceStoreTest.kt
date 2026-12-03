package com.castrolabs.kbplaybook.myvoice

import com.castrolabs.kbplaybook.core.audio.VoiceSampleCheck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import kotlin.math.PI
import kotlin.math.sin

/** Grabaciones sintéticas (tono con pausas), nunca voces reales. */
class MyVoiceStoreTest {
    private val sr = 24_000

    private fun sample(seconds: Int, f: Double = 180.0) = FloatArray(sr * seconds) { i ->
        val t = i.toDouble() / sr
        if ((t % 0.3) < 0.2) 0.3f * sin(2 * PI * f * t).toFloat() else 0f
    }

    @Test
    fun guardaLeeYBorraElPerfil() {
        val store = MyVoiceStore(Files.createTempDirectory("myvoice").toFile())
        assertNull(store.voice())
        val s = sample(20)
        val report = VoiceSampleCheck.analyze(s, sr)
        val p = store.save(s, sr, report, consentAtMs = 1_000, nowMs = 2_000)
        assertEquals(p, store.profile())
        val v = store.voice()!!
        assertEquals(MyVoiceStore.VOICE_ID, v.id)
        assertEquals(p.fingerprint, v.referenceFingerprint)
        // Se guardan exactamente 10 s.
        assertEquals(10_000L, com.castrolabs.kbplaybook.engine.cache.WavWriter.durationMs(store.referenceFile))
        assertTrue(store.delete())
        assertNull(store.profile())
    }

    @Test
    fun otraGrabacionCambiaLaHuella() {
        assertNotEquals(MyVoiceStore.fingerprint(sample(6)), MyVoiceStore.fingerprint(sample(6, 220.0)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun sinConsentimientoNoSeGuarda() {
        val store = MyVoiceStore(Files.createTempDirectory("myvoice").toFile())
        val s = sample(10)
        store.save(s, sr, VoiceSampleCheck.analyze(s, sr), consentAtMs = 0, nowMs = 1)
    }

    @Test(expected = IllegalArgumentException::class)
    fun grabacionDeMenosDeDiezSegundosNoSeGuarda() {
        val store = MyVoiceStore(Files.createTempDirectory("myvoice").toFile())
        val s = sample(8)
        store.save(s, sr, VoiceSampleCheck.analyze(s, sr), consentAtMs = 1, nowMs = 1)
    }

    @Test(expected = IllegalArgumentException::class)
    fun grabacionRechazadaNoSeGuarda() {
        val store = MyVoiceStore(Files.createTempDirectory("myvoice").toFile())
        val s = sample(3)
        store.save(s, sr, VoiceSampleCheck.analyze(s, sr), consentAtMs = 1, nowMs = 1)
    }
}
