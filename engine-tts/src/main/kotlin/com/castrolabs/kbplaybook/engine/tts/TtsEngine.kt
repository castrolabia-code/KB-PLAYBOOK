package com.castrolabs.kbplaybook.engine.tts

import com.castrolabs.kbplaybook.core.model.EngineCapabilities
import com.castrolabs.kbplaybook.core.model.EngineKind
import com.castrolabs.kbplaybook.core.model.VoiceDescriptor
import kotlinx.coroutines.flow.Flow
import java.io.File

/** Parámetros de síntesis. Solo se aplican los que el motor declara en sus capacidades. */
data class SynthesisParams(
    /** 1.0 = velocidad normal. */
    val speechRate: Float = 1.0f,
    /** 1.0 = tono normal. */
    val pitch: Float = 1.0f,
)

/** Unidad de trabajo para el motor: un segmento ya preparado por engine-text. */
data class SpeakRequest(val utteranceId: String, val text: String)

/** Eventos de narración emitidos por el motor, en el orden en que ocurren. */
sealed interface NarrationEvent {
    val utteranceId: String

    data class Started(override val utteranceId: String) : NarrationEvent
    data class Done(override val utteranceId: String) : NarrationEvent
    data class Stopped(override val utteranceId: String) : NarrationEvent
    data class Failed(override val utteranceId: String, val errorCode: Int) : NarrationEvent
}

/**
 * Abstracción común de los motores de síntesis (sistema Android, neuronal local, online opcional).
 * Permite reemplazar o agregar motores sin modificar la UI ni el reproductor.
 */
interface TtsEngine {
    val engineId: String
    val kind: EngineKind
    val capabilities: EngineCapabilities

    /** Eventos de las locuciones encoladas con [speak]. */
    val events: Flow<NarrationEvent>

    /** Inicializa el motor. Debe llamarse antes de cualquier otra operación. */
    suspend fun initialize(): Result<Unit>

    suspend fun voices(): List<VoiceDescriptor>

    fun selectVoice(voice: VoiceDescriptor): Boolean

    /** Encola segmentos para reproducción directa. Reemplaza la cola si [flush] es true. */
    fun speak(requests: List<SpeakRequest>, params: SynthesisParams, flush: Boolean = true): Boolean

    /** Sintetiza un segmento a un archivo de audio (base de la caché persistente). */
    suspend fun synthesizeToFile(request: SpeakRequest, params: SynthesisParams, target: File): Result<File>

    fun stop()

    fun shutdown()
}
