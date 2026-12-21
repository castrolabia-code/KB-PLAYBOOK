package com.castrolabs.kbplaybook.narration

/**
 * Estado térmico del teléfono, de menor a mayor. Proviene de PowerManager (estado térmico y, desde Android 11,
 * margen térmico previsto). [UNKNOWN] si el sistema no informa nada: se trata como [NORMAL].
 */
enum class ThermalLevel { UNKNOWN, NORMAL, LIGHT, MODERATE, SEVERE, CRITICAL }

/** Qué debe hacer el productor de audio antes del próximo segmento. */
sealed interface SynthesisDecision {
    /** Sintetizar el próximo segmento ya. */
    data object Synthesize : SynthesisDecision
    /** Reproducción en pausa: no se infiere nada hasta reanudar. */
    data object WaitPaused : SynthesisDecision
    /** Búfer lleno (o en descanso por histéresis): esperar hasta [ms] o hasta un evento del reproductor. */
    data class Wait(val ms: Long, val reason: Reason) : SynthesisDecision

    enum class Reason { BUFFER_FULL, COOLING }
}

/**
 * Reglas del gobernador de síntesis (Fase 9.1, calentamiento). Función pura, probada en la JVM.
 *
 * Principios:
 * - Histéresis: se llena el búfer hasta el umbral alto y luego se descansa hasta que baja del umbral bajo,
 *   en lugar de sintetizar a ráfagas cortas cada vez que se consume un fragmento.
 * - En pausa no se infiere (el modo preparado explícito es otra vía).
 * - Con el teléfono caliente se usan menos hilos, se baja el umbral alto (menos trabajo especulativo que se
 *   pierde al saltar) y se intercalan descansos proporcionales al tiempo de síntesis.
 * - Nunca se cambia la calidad del modelo (pasos de difusión, voz): solo cuándo y con cuántos hilos se infiere.
 * - Si el audio preparado está por agotarse, se sintetiza sin descanso para no cortar la narración.
 */
object SynthesisPolicy {
    /** Por debajo de esto se sintetiza sin descansos (evitar silencios). */
    const val URGENT_MS = 6_000L
    /** Umbral bajo mínimo. */
    const val MIN_LOW_MS = 10_000L
    /** Espera máxima de una sola vez: se reevalúa aunque no haya eventos. */
    const val MAX_WAIT_MS = 30_000L

    /**
     * Tope de hilos para la narración inmediata con el teléfono fresco. Se eligió con la medición de CPU por
     * segundo de audio en el emulador de CI (PERFORMANCE_REPORT, Fase 9.1); pendiente de confirmar en teléfono.
     */
    const val NARRATION_THREAD_CAP = 2

    fun threads(profileThreads: Int, level: ThermalLevel): Int {
        val base = profileThreads.coerceAtLeast(1)
        return when (level) {
            ThermalLevel.UNKNOWN, ThermalLevel.NORMAL -> base.coerceAtMost(NARRATION_THREAD_CAP)
            ThermalLevel.LIGHT -> base.coerceAtMost(2)
            else -> 1
        }
    }

    /** Umbral alto efectivo según la temperatura. */
    fun highWatermark(profileHighMs: Long, level: ThermalLevel): Long {
        val high = profileHighMs.coerceAtLeast(MIN_LOW_MS + 5_000)
        return when (level) {
            ThermalLevel.SEVERE -> high.coerceAtMost(20_000)
            ThermalLevel.CRITICAL -> high.coerceAtMost(URGENT_MS + 4_000)
            else -> high
        }
    }

    /** Umbral bajo: al bajar de aquí se vuelve a sintetizar tras un descanso por búfer lleno. */
    fun lowWatermark(highMs: Long): Long = (highMs * 2 / 5).coerceAtLeast(MIN_LOW_MS).coerceAtMost(highMs - 5_000)

    /**
     * Decide el próximo paso del productor.
     * @param aheadMs audio listo por delante de la posición de reproducción.
     * @param resting true si el productor está descansando tras llenar el búfer (histéresis).
     * @param speed velocidad de reproducción (el audio se consume más rápido a 2×).
     */
    fun decide(
        aheadMs: Long,
        playWhenReady: Boolean,
        resting: Boolean,
        profileHighMs: Long,
        level: ThermalLevel,
        speed: Float = 1f,
    ): SynthesisDecision {
        if (!playWhenReady) return SynthesisDecision.WaitPaused
        val high = highWatermark(profileHighMs, level)
        val low = lowWatermark(high)
        val limit = if (resting) low else high
        if (aheadMs < limit) return SynthesisDecision.Synthesize
        // Tiempo real hasta que el audio preparado baje al umbral bajo.
        val untilLow = ((aheadMs - low) / speed.coerceIn(0.5f, 3f)).toLong()
        return SynthesisDecision.Wait(untilLow.coerceIn(500, MAX_WAIT_MS), SynthesisDecision.Reason.BUFFER_FULL)
    }

    /**
     * Descanso de CPU tras sintetizar un segmento que tardó [synthMs]. Limita el ciclo de trabajo según la
     * temperatura (p. ej. MODERATE: descanso = tiempo de síntesis → como mucho 50 % del tiempo infiriendo).
     * Sin descanso si el audio preparado está por agotarse.
     */
    fun restMs(synthMs: Long, aheadMs: Long, level: ThermalLevel, speed: Float = 1f): Long {
        if (aheadMs < URGENT_MS) return 0
        val factor = when (level) {
            ThermalLevel.UNKNOWN, ThermalLevel.NORMAL -> 0.0
            ThermalLevel.LIGHT -> 0.5
            ThermalLevel.MODERATE -> 1.0
            ThermalLevel.SEVERE -> 2.0
            ThermalLevel.CRITICAL -> 3.0
        }
        val rest = (synthMs * factor).toLong()
        // Nunca descansar tanto como para bajar del umbral urgente.
        val margin = ((aheadMs - URGENT_MS) / speed.coerceIn(0.5f, 3f)).toLong()
        return rest.coerceAtMost(margin).coerceIn(0, MAX_WAIT_MS)
    }

    /**
     * Preparación en segundo plano (modo preparado): cede el motor mientras haya narración y descansa más,
     * porque no hay prisa. A partir de SEVERE espera a que el teléfono se enfríe.
     */
    fun backgroundRestMs(synthMs: Long, level: ThermalLevel): Long {
        val factor = when (level) {
            ThermalLevel.UNKNOWN, ThermalLevel.NORMAL -> 0.25
            ThermalLevel.LIGHT -> 1.0
            ThermalLevel.MODERATE -> 2.0
            ThermalLevel.SEVERE, ThermalLevel.CRITICAL -> 4.0
        }
        return (synthMs * factor).toLong().coerceIn(0, MAX_WAIT_MS)
    }

    fun backgroundMayRun(level: ThermalLevel, narrationActive: Boolean): Boolean =
        !narrationActive && level < ThermalLevel.SEVERE

    /** Mapea el margen térmico previsto (0 = frío, 1 = límite de estrangulamiento) a un nivel. */
    fun levelFromHeadroom(headroom: Float): ThermalLevel = when {
        headroom.isNaN() || headroom <= 0f -> ThermalLevel.UNKNOWN
        headroom >= 1.0f -> ThermalLevel.SEVERE
        headroom >= 0.9f -> ThermalLevel.MODERATE
        headroom >= 0.75f -> ThermalLevel.LIGHT
        else -> ThermalLevel.NORMAL
    }
}
