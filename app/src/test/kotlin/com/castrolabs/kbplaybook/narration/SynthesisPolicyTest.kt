package com.castrolabs.kbplaybook.narration

import com.castrolabs.kbplaybook.narration.SynthesisDecision.Reason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SynthesisPolicyTest {

    @Test
    fun enPausaNoSeInfiere() {
        assertEquals(SynthesisDecision.WaitPaused, SynthesisPolicy.decide(0, playWhenReady = false, resting = false, profileHighMs = 45_000, level = ThermalLevel.NORMAL))
        assertEquals(SynthesisDecision.WaitPaused, SynthesisPolicy.decide(2_000, playWhenReady = false, resting = true, profileHighMs = 45_000, level = ThermalLevel.NORMAL))
    }

    @Test
    fun histeresisLlenaHastaElAltoYDescansaHastaElBajo() {
        val high = 45_000L
        val low = SynthesisPolicy.lowWatermark(high)
        assertEquals(18_000L, low)
        // Llenando: sintetiza hasta alcanzar el umbral alto.
        assertEquals(SynthesisDecision.Synthesize, SynthesisPolicy.decide(30_000, true, resting = false, profileHighMs = high, level = ThermalLevel.NORMAL))
        val full = SynthesisPolicy.decide(46_000, true, resting = false, profileHighMs = high, level = ThermalLevel.NORMAL)
        assertTrue(full is SynthesisDecision.Wait && full.reason == Reason.BUFFER_FULL)
        // Descansando: no vuelve a sintetizar entre el bajo y el alto (no hay ráfagas cortas).
        assertTrue(SynthesisPolicy.decide(30_000, true, resting = true, profileHighMs = high, level = ThermalLevel.NORMAL) is SynthesisDecision.Wait)
        assertEquals(SynthesisDecision.Synthesize, SynthesisPolicy.decide(17_000, true, resting = true, profileHighMs = high, level = ThermalLevel.NORMAL))
    }

    @Test
    fun laEsperaSeCalculaYNoSondea() {
        // 46 s listos, bajo en 18 s: unos 28 s hasta tener que volver, recortado al máximo de 30 s.
        val w = SynthesisPolicy.decide(46_000, true, false, 45_000, ThermalLevel.NORMAL) as SynthesisDecision.Wait
        assertEquals(28_000L, w.ms)
        // A 2× el audio se consume el doble de rápido.
        val w2 = SynthesisPolicy.decide(46_000, true, false, 45_000, ThermalLevel.NORMAL, speed = 2f) as SynthesisDecision.Wait
        assertEquals(14_000L, w2.ms)
        val wMax = SynthesisPolicy.decide(130_000, true, false, 120_000, ThermalLevel.NORMAL) as SynthesisDecision.Wait
        assertEquals(SynthesisPolicy.MAX_WAIT_MS, wMax.ms)
    }

    @Test
    fun hilosSegunTemperatura() {
        assertEquals(SynthesisPolicy.NARRATION_THREAD_CAP, SynthesisPolicy.threads(4, ThermalLevel.NORMAL))
        assertEquals(1, SynthesisPolicy.threads(1, ThermalLevel.NORMAL))
        assertEquals(2, SynthesisPolicy.threads(6, ThermalLevel.LIGHT))
        assertEquals(1, SynthesisPolicy.threads(4, ThermalLevel.MODERATE))
        assertEquals(1, SynthesisPolicy.threads(4, ThermalLevel.SEVERE))
        assertEquals(1, SynthesisPolicy.threads(4, ThermalLevel.CRITICAL))
    }

    @Test
    fun conCalorBajaElUmbralAlto() {
        assertEquals(120_000L, SynthesisPolicy.highWatermark(120_000, ThermalLevel.MODERATE))
        assertEquals(20_000L, SynthesisPolicy.highWatermark(120_000, ThermalLevel.SEVERE))
        assertEquals(10_000L, SynthesisPolicy.highWatermark(45_000, ThermalLevel.CRITICAL))
        assertTrue(SynthesisPolicy.lowWatermark(10_000) < 10_000)
    }

    @Test
    fun descansosProporcionalesYNuncaConElBuferPorAgotarse() {
        assertEquals(0L, SynthesisPolicy.restMs(2_000, 40_000, ThermalLevel.NORMAL))
        assertEquals(1_000L, SynthesisPolicy.restMs(2_000, 40_000, ThermalLevel.LIGHT))
        assertEquals(2_000L, SynthesisPolicy.restMs(2_000, 40_000, ThermalLevel.MODERATE))
        assertEquals(4_000L, SynthesisPolicy.restMs(2_000, 40_000, ThermalLevel.SEVERE))
        // Poco audio listo: sin descanso aunque esté caliente.
        assertEquals(0L, SynthesisPolicy.restMs(2_000, 3_000, ThermalLevel.SEVERE))
        // El descanso no deja caer el búfer por debajo del umbral urgente.
        assertEquals(2_000L, SynthesisPolicy.restMs(5_000, SynthesisPolicy.URGENT_MS + 2_000, ThermalLevel.SEVERE))
    }

    @Test
    fun laPreparacionEnSegundoPlanoCede() {
        assertFalse(SynthesisPolicy.backgroundMayRun(ThermalLevel.NORMAL, narrationActive = true))
        assertFalse(SynthesisPolicy.backgroundMayRun(ThermalLevel.SEVERE, narrationActive = false))
        assertTrue(SynthesisPolicy.backgroundMayRun(ThermalLevel.MODERATE, narrationActive = false))
        assertTrue(SynthesisPolicy.backgroundRestMs(1_000, ThermalLevel.MODERATE) > SynthesisPolicy.backgroundRestMs(1_000, ThermalLevel.NORMAL))
    }

    @Test
    fun margenTermico() {
        assertEquals(ThermalLevel.UNKNOWN, SynthesisPolicy.levelFromHeadroom(Float.NaN))
        assertEquals(ThermalLevel.NORMAL, SynthesisPolicy.levelFromHeadroom(0.4f))
        assertEquals(ThermalLevel.LIGHT, SynthesisPolicy.levelFromHeadroom(0.8f))
        assertEquals(ThermalLevel.MODERATE, SynthesisPolicy.levelFromHeadroom(0.95f))
        assertEquals(ThermalLevel.SEVERE, SynthesisPolicy.levelFromHeadroom(1.1f))
    }
}
