package com.castrolabs.kbplaybook.narration

import android.os.SystemClock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** Qué está haciendo el productor de audio de la narración (diagnóstico térmico). */
enum class ProducerState { IDLE, SYNTHESIZING, BUFFER_FULL, PAUSED, COOLING }

/**
 * Medidas reales del teléfono durante la narración, para la pantalla de diagnóstico. Todo se mide en el
 * dispositivo; nada se estima ni se rellena.
 */
data class SynthesisTelemetry(
    val level: ThermalLevel = ThermalLevel.UNKNOWN,
    val headroom: Float = Float.NaN,
    val threads: Int = 0,
    val spinning: Boolean = true,
    val state: ProducerState = ProducerState.IDLE,
    val bufferedAheadMs: Long = 0,
    val highMs: Long = 0,
    val lowMs: Long = 0,
    /** Ventana de medición: desde que empezó la narración actual. */
    val windowStartMs: Long = 0,
    val segments: Int = 0,
    val synthMs: Long = 0,
    val cpuMs: Long = 0,
    val audioMs: Long = 0,
    val restMs: Long = 0,
    /** Veces que la preparación en segundo plano cedió el motor a la narración o esperó por temperatura. */
    val backgroundYields: Int = 0,
    /** Memoria del proceso (Java + nativa) en MB tras la última síntesis. */
    val memoryMb: Int = 0,
    /** Frases en la cola del reproductor (acotada desde la Fase 9.2). */
    val queuedItems: Int = 0,
    /** Veces que se acabó el audio preparado antes de la síntesis (pausas por falta de búfer). */
    val underruns: Int = 0,
) {
    /** Fracción del tiempo de la ventana que se pasó infiriendo. */
    fun dutyCycle(nowMs: Long): Double? = (nowMs - windowStartMs).takeIf { it > 0 && segments > 0 }?.let { synthMs.toDouble() / it }
    /** Segundos de CPU del proceso por segundo de audio generado. */
    val cpuPerAudio: Double? get() = audioMs.takeIf { it > 0 }?.let { cpuMs.toDouble() / it }
    val rtf: Double? get() = audioMs.takeIf { it > 0 }?.let { synthMs.toDouble() / it }
}

/**
 * Coordina la inferencia neuronal de toda la app (Fase 9.1):
 * - Lee la temperatura antes de cada síntesis y fija los hilos de ONNX Runtime ([SynthesisPolicy.threads]).
 *   Bajar hilos es inmediato; volver a subirlos exige 60 s seguidos de temperatura menor (evita recargar el
 *   modelo a cada oscilación).
 * - Desactiva la espera activa de los hilos de ONNX Runtime.
 * - Marca cuándo hay narración en curso para que la preparación en segundo plano ceda el motor.
 */
class InferenceGovernor(
    private val thermal: ThermalMonitor?,
    /** Hilos del perfil de rendimiento elegido. */
    private val profileThreads: () -> Int,
    /** Aplica hilos y espera activa al motor neuronal (recarga el modelo solo si cambian). */
    private val applyRuntime: suspend (threads: Int, spinning: Boolean) -> Unit,
) {
    private val _telemetry = MutableStateFlow(SynthesisTelemetry())
    val telemetry: StateFlow<SynthesisTelemetry> = _telemetry.asStateFlow()

    private val _narrationActive = MutableStateFlow(false)
    /** true mientras una narración inmediata quiere el motor (reproduciendo o por reproducir). */
    val narrationActive: StateFlow<Boolean> = _narrationActive.asStateFlow()

    private var appliedThreads = 0
    private var calmSince = 0L
    private val lock = Mutex()

    fun level(): ThermalLevel = thermal?.refresh() ?: ThermalLevel.UNKNOWN

    /** Llamar justo antes de sintetizar. Devuelve el nivel térmico usado para decidir. */
    suspend fun beforeSynthesis(): ThermalLevel = lock.withLock {
        val level = level()
        val wanted = SynthesisPolicy.threads(profileThreads(), level)
        val now = SystemClock.elapsedRealtime()
        val threads = when {
            appliedThreads == 0 || wanted < appliedThreads -> { calmSince = 0; wanted }
            wanted > appliedThreads -> {
                if (calmSince == 0L) calmSince = now
                if (now - calmSince >= 60_000) { calmSince = 0; wanted } else appliedThreads
            }
            else -> { calmSince = 0; appliedThreads }
        }
        // Idempotente: el motor solo recarga el modelo si los hilos cambian de verdad.
        applyRuntime(threads, false)
        appliedThreads = threads
        _telemetry.update { it.copy(level = level, headroom = thermal?.lastHeadroom ?: Float.NaN, threads = threads, spinning = false) }
        level
    }

    fun setNarrationActive(active: Boolean) { _narrationActive.value = active }

    fun startWindow() {
        _telemetry.update { SynthesisTelemetry(level = it.level, headroom = it.headroom, threads = it.threads, spinning = it.spinning, windowStartMs = SystemClock.elapsedRealtime(), backgroundYields = it.backgroundYields) }
    }

    fun producer(state: ProducerState, aheadMs: Long, highMs: Long, lowMs: Long) {
        _telemetry.update { it.copy(state = state, bufferedAheadMs = aheadMs, highMs = highMs, lowMs = lowMs) }
    }

    fun recordSynthesis(r: RenderedSegment) {
        if (!r.synthesized) return
        _telemetry.update { it.copy(segments = it.segments + 1, synthMs = it.synthMs + r.synthMs, cpuMs = it.cpuMs + r.cpuMs, audioMs = it.audioMs + r.durationMs, memoryMb = processMemoryMb()) }
    }

    fun recordQueue(items: Int) { _telemetry.update { it.copy(queuedItems = items) } }

    fun recordUnderrun() { _telemetry.update { it.copy(underruns = it.underruns + 1) } }

    private fun processMemoryMb(): Int {
        val rt = Runtime.getRuntime()
        val bytes = (rt.totalMemory() - rt.freeMemory()) + android.os.Debug.getNativeHeapAllocatedSize()
        return (bytes / (1024 * 1024)).toInt()
    }

    fun recordRest(ms: Long) { if (ms > 0) _telemetry.update { it.copy(restMs = it.restMs + ms) } }

    /**
     * Para la preparación en segundo plano: espera mientras haya narración o el teléfono esté muy caliente.
     * Revisa la temperatura cada 30 s mientras espera.
     */
    suspend fun awaitBackgroundTurn() {
        var yielded = false
        while (true) {
            val level = level()
            if (SynthesisPolicy.backgroundMayRun(level, _narrationActive.value)) break
            if (!yielded) { yielded = true; _telemetry.update { it.copy(backgroundYields = it.backgroundYields + 1) } }
            if (_narrationActive.value) withTimeoutOrNull(60_000) { _narrationActive.first { !it } } else delay(30_000)
        }
        beforeSynthesis()
    }
}
