package com.castrolabs.kbplaybook.narration

import com.castrolabs.kbplaybook.engine.cache.WavWriter
import com.castrolabs.kbplaybook.engine.tts.AndroidSystemTtsEngine
import com.castrolabs.kbplaybook.engine.tts.SpeakRequest
import com.castrolabs.kbplaybook.engine.tts.SynthesisParams
import com.castrolabs.kbplaybook.engine.tts.neural.SherpaOnnxEngine
import com.castrolabs.kbplaybook.engine.voicepack.NeuralVoice
import java.io.File
import java.util.concurrent.atomic.AtomicLong

private val utteranceCounter = AtomicLong()

/** Voz neuronal local (sherpa-onnx). La velocidad se aplica en el reproductor, no en la síntesis. */
class NeuralSynthesizer(
    private val engine: SherpaOnnxEngine,
    private val voice: NeuralVoice,
) : SegmentSynthesizer {
    override val voiceKey = "neural:${voice.id}"
    override val modelVersion = engine.modelVersionFor(voice)
    override fun cacheSuffix(text: String): String = engine.cacheSuffixFor(voice, text)

    override suspend fun synthesize(text: String, target: File, trailingSilenceMs: Int): Result<Long> =
        engine.synthesizeToFile(
            voice,
            SpeakRequest("n-${utteranceCounter.incrementAndGet()}", text),
            SynthesisParams(speechRate = 1.0f),
            target,
            trailingSilenceMs,
        ).map { WavWriter.durationMs(it) }
}

/**
 * Voz del motor TTS del sistema, sintetizada a archivo. El motor decide sus propias pausas: la pausa
 * entre párrafos no se agrega aquí porque el formato del WAV depende del motor instalado.
 */
class SystemSynthesizer(
    private val engine: AndroidSystemTtsEngine,
    voiceId: String,
    private val pitch: Float,
) : SegmentSynthesizer {
    override val voiceKey = "system:${engine.engineId}:$voiceId"
    override val modelVersion = "system"

    override suspend fun synthesize(text: String, target: File, trailingSilenceMs: Int): Result<Long> {
        // El motor del sistema se conecta de forma asíncrona: se espera a que esté listo antes del primer fragmento.
        engine.initialize().onFailure { return Result.failure(it) }
        return engine.synthesizeToFile(
            SpeakRequest("s-${utteranceCounter.incrementAndGet()}", text),
            SynthesisParams(speechRate = 1.0f, pitch = pitch),
            target,
        ).map { it.length() }
    }
}
