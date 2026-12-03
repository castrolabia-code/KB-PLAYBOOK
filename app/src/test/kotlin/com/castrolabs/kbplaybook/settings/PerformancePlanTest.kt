package com.castrolabs.kbplaybook.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PerformancePlanTest {
    private fun auto(ramMb: Long, cores: Int, lowRam: Boolean = false) = PerformancePlan.resolve(PerformanceProfile.AUTO, ramMb, cores, lowRam)

    @Test
    fun automaticoSegunElTelefono() {
        assertEquals(PerformanceProfile.SAVER, auto(3_000, 8).profile)       // 3 GB
        assertEquals(PerformanceProfile.SAVER, auto(8_000, 8, lowRam = true).profile)
        assertEquals(PerformanceProfile.BALANCED, auto(4_000, 8).profile)    // 4 GB
        assertEquals(PerformanceProfile.BALANCED, auto(8_000, 4).profile)    // mucha RAM, pocos núcleos
        assertEquals(PerformanceProfile.QUALITY, auto(8_000, 8).profile)     // 8 GB, 8 núcleos
    }

    @Test
    fun cadaPerfilCambiaHilosBufferYAnimaciones() {
        val saver = PerformancePlan.resolve(PerformanceProfile.SAVER, 8_000, 8, false)
        val bal = PerformancePlan.resolve(PerformanceProfile.BALANCED, 8_000, 8, false)
        val hq = PerformancePlan.resolve(PerformanceProfile.QUALITY, 8_000, 8, false)
        assertEquals(2, saver.synthesisThreads); assertEquals(4, bal.synthesisThreads); assertEquals(6, hq.synthesisThreads)
        assertTrue(saver.bufferAheadMs < bal.bufferAheadMs && bal.bufferAheadMs < hq.bufferAheadMs)
        assertTrue(saver.reduceMotion && !bal.reduceMotion && !hq.reduceMotion)
    }

    @Test
    fun limitesConPocosNucleos() {
        val one = PerformancePlan.resolve(PerformanceProfile.QUALITY, 2_000, 1, false)
        assertEquals(2, one.synthesisThreads)
        assertEquals(1, PerformancePlan.resolve(PerformanceProfile.SAVER, 2_000, 1, false).synthesisThreads)
        assertEquals(1, PerformancePlan.resolve(PerformanceProfile.BALANCED, 2_000, 1, false).synthesisThreads)
    }
}
