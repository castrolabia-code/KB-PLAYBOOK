package com.castrolabs.kbplaybook.settings

/** Perfil de rendimiento elegido en Ajustes (§25). AUTO lo decide según la memoria y los núcleos del teléfono. */
enum class PerformanceProfile { AUTO, SAVER, BALANCED, QUALITY }

/**
 * Lo que cada perfil cambia de verdad: hilos de la voz neuronal, cuánto audio se prepara por delante y si se
 * reducen las animaciones. Función pura: se prueba en la JVM con teléfonos simulados.
 */
data class PerformancePlan(
    /** Perfil efectivo (nunca AUTO). */
    val profile: PerformanceProfile,
    val synthesisThreads: Int,
    val bufferAheadMs: Long,
    val reduceMotion: Boolean,
) {
    companion object {
        fun resolve(chosen: PerformanceProfile, totalRamMb: Long, cores: Int, lowRamDevice: Boolean): PerformancePlan {
            val c = cores.coerceAtLeast(1)
            val effective = if (chosen != PerformanceProfile.AUTO) chosen else when {
                lowRamDevice || totalRamMb < 3_500 -> PerformanceProfile.SAVER
                totalRamMb >= 6_000 && c >= 8 -> PerformanceProfile.QUALITY
                else -> PerformanceProfile.BALANCED
            }
            return when (effective) {
                PerformanceProfile.SAVER -> PerformancePlan(effective, (c / 4).coerceIn(1, 2), 25_000, reduceMotion = true)
                PerformanceProfile.QUALITY -> PerformancePlan(effective, (c - 2).coerceIn(2, 6), 120_000, reduceMotion = false)
                else -> PerformancePlan(PerformanceProfile.BALANCED, (c / 2).coerceIn(1, 4), 45_000, reduceMotion = false)
            }
        }
    }
}
