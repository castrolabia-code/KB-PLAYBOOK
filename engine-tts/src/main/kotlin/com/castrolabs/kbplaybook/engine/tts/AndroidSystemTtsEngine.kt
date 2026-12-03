package com.castrolabs.kbplaybook.engine.tts

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.castrolabs.kbplaybook.core.model.EngineCapabilities
import com.castrolabs.kbplaybook.core.model.EngineKind
import com.castrolabs.kbplaybook.core.model.VoiceDescriptor
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Motor TTS instalado en el dispositivo, accedido mediante la API estándar TextToSpeech. */
data class InstalledTtsEngine(val packageName: String, val label: String)

/**
 * Adaptador del motor TTS del sistema Android (alternativa universal sin descargas).
 * [enginePackage] null usa el motor predeterminado del usuario.
 */
class AndroidSystemTtsEngine(
    context: Context,
    private val enginePackage: String? = null,
) : TtsEngine {

    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private val voiceCache = ConcurrentHashMap<String, Voice>()
    private val pendingFiles = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()

    private val _events = MutableSharedFlow<NarrationEvent>(
        extraBufferCapacity = 256,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val events: Flow<NarrationEvent> = _events.asSharedFlow()

    override val engineId: String get() = "android:" + (enginePackage ?: tts?.defaultEngine ?: "default")
    override val kind = EngineKind.ANDROID_SYSTEM
    override val capabilities = EngineCapabilities(
        supportsSpeechRate = true,
        supportsPitch = true,
        // La API del sistema no entrega PCM en vivo al reproducir; sí al sintetizar a archivo.
        supportsPcmOutput = false,
        supportsSynthesisToFile = true,
        requiresNetwork = false,
    )

    /** Evita crear dos instancias si se inicializa desde dos lugares a la vez. */
    private val initLock = kotlinx.coroutines.sync.Mutex()

    override suspend fun initialize(): Result<Unit> = initLock.withLock { initializeLocked() }

    private suspend fun initializeLocked(): Result<Unit> {
        if (tts != null) return Result.success(Unit)
        val ready = CompletableDeferred<Int>()
        val instance = TextToSpeech(appContext, { status -> ready.complete(status) }, enginePackage)
        val status = withTimeoutOrNull(INIT_TIMEOUT_MS) { ready.await() }
        if (status != TextToSpeech.SUCCESS) {
            instance.shutdown()
            return Result.failure(IllegalStateException("El motor TTS no se inicializó (estado=$status)"))
        }
        instance.setOnUtteranceProgressListener(listener)
        tts = instance
        return Result.success(Unit)
    }

    /** Motores TTS instalados. Requiere un motor inicializado. */
    fun installedEngines(): List<InstalledTtsEngine> =
        tts?.engines.orEmpty().map { InstalledTtsEngine(it.name, it.label) }

    override suspend fun voices(): List<VoiceDescriptor> {
        val engine = tts ?: return emptyList()
        val voices = runCatching { engine.voices }.getOrNull().orEmpty()
        voiceCache.clear()
        return voices
            .filterNot { it.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) == true }
            .map { v ->
                voiceCache[v.name] = v
                VoiceDescriptor(
                    id = v.name,
                    engineId = engineId,
                    engineKind = kind,
                    displayName = v.name,
                    languageTag = v.locale.toLanguageTag(),
                    requiresNetwork = v.isNetworkConnectionRequired,
                )
            }
            .sortedWith(compareBy({ it.requiresNetwork }, { it.languageTag }, { it.displayName }))
    }

    override fun selectVoice(voice: VoiceDescriptor): Boolean {
        val engine = tts ?: return false
        val v = voiceCache[voice.id] ?: return false
        return engine.setVoice(v) == TextToSpeech.SUCCESS
    }

    override fun speak(requests: List<SpeakRequest>, params: SynthesisParams, flush: Boolean): Boolean {
        val engine = tts ?: return false
        engine.setSpeechRate(params.speechRate)
        engine.setPitch(params.pitch)
        requests.forEachIndexed { i, r ->
            val mode = if (flush && i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            if (engine.speak(r.text, mode, Bundle(), r.utteranceId) != TextToSpeech.SUCCESS) return false
        }
        return true
    }

    override suspend fun synthesizeToFile(request: SpeakRequest, params: SynthesisParams, target: File): Result<File> {
        val engine = tts ?: return Result.failure(IllegalStateException("Motor no inicializado"))
        target.parentFile?.mkdirs()
        val done = CompletableDeferred<Boolean>()
        pendingFiles[request.utteranceId] = done
        engine.setSpeechRate(params.speechRate)
        engine.setPitch(params.pitch)
        if (engine.synthesizeToFile(request.text, Bundle(), target, request.utteranceId) != TextToSpeech.SUCCESS) {
            pendingFiles.remove(request.utteranceId)
            return Result.failure(IllegalStateException("synthesizeToFile rechazado"))
        }
        val ok = withTimeoutOrNull(FILE_TIMEOUT_MS) { done.await() } ?: false
        pendingFiles.remove(request.utteranceId)
        return if (ok && target.length() > 0) Result.success(target)
        else Result.failure(IllegalStateException("La síntesis a archivo falló o expiró"))
    }

    override fun stop() {
        tts?.stop()
    }

    override fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        pendingFiles.values.forEach { it.complete(false) }
        pendingFiles.clear()
    }

    private val listener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String) {
            if (!pendingFiles.containsKey(utteranceId)) _events.tryEmit(NarrationEvent.Started(utteranceId))
        }

        override fun onDone(utteranceId: String) {
            pendingFiles[utteranceId]?.complete(true) ?: _events.tryEmit(NarrationEvent.Done(utteranceId))
        }

        override fun onStop(utteranceId: String, interrupted: Boolean) {
            pendingFiles[utteranceId]?.complete(false) ?: _events.tryEmit(NarrationEvent.Stopped(utteranceId))
        }

        @Deprecated("Requerido por la API 29; se usa la variante con código de error.")
        override fun onError(utteranceId: String) = onError(utteranceId, TextToSpeech.ERROR)

        override fun onError(utteranceId: String, errorCode: Int) {
            pendingFiles[utteranceId]?.complete(false) ?: _events.tryEmit(NarrationEvent.Failed(utteranceId, errorCode))
        }
    }

    private companion object {
        const val INIT_TIMEOUT_MS = 10_000L
        const val FILE_TIMEOUT_MS = 60_000L
    }
}
