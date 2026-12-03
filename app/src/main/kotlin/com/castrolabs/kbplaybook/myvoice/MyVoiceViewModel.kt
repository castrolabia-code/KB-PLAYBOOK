package com.castrolabs.kbplaybook.myvoice

import android.Manifest
import android.app.Application
import androidx.annotation.RequiresPermission
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.castrolabs.kbplaybook.KbApp
import com.castrolabs.kbplaybook.core.audio.VoiceSampleCheck
import com.castrolabs.kbplaybook.core.audio.VoiceSampleReport
import com.castrolabs.kbplaybook.engine.voicepack.VoiceCatalog
import com.castrolabs.kbplaybook.narration.VoiceSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class MyVoiceUi(
    val profile: MyVoiceProfile? = null,
    /** El paquete del modelo existe en esta versión del catálogo. */
    val modelAvailable: Boolean = false,
    val modelInstalled: Boolean = false,
    val consent: Boolean = false,
    val recording: Boolean = false,
    val elapsedMs: Long = 0,
    val level: Float = 0f,
    /** Resultado de la última grabación, pendiente de guardar o descartar. */
    val report: VoiceSampleReport? = null,
    val recordedMs: Long = 0,
    val selected: Boolean = false,
    /** La última grabación pasó la revisión, dura al menos 10 s y puede guardarse. */
    val canSave: Boolean = false,
    val error: String? = null,
)

/**
 * KB My Voice: consentimiento, grabación, revisión de calidad, guardado, prueba y borrado.
 * Todo ocurre en el teléfono; la grabación nunca se envía a ningún servicio.
 */
class MyVoiceViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = (app as KbApp).graph
    private val store = graph.myVoice
    private val _ui = MutableStateFlow(MyVoiceUi())
    val ui: StateFlow<MyVoiceUi> = _ui.asStateFlow()

    private var recorder: MicRecorder? = null
    private var recordJob: Job? = null
    private var pending: FloatArray? = null

    init { refresh() }

    fun refresh() {
        val pack = VoiceCatalog.pack(MyVoiceStore.PACK_ID)
        _ui.update {
            it.copy(
                profile = store.profile(),
                modelAvailable = pack != null,
                modelInstalled = pack != null && graph.voiceInstaller.isInstalled(pack),
                selected = graph.voiceSettings.source == VoiceSource.NEURAL && graph.voiceSettings.neuralVoiceId == MyVoiceStore.VOICE_ID,
            )
        }
    }

    fun setConsent(value: Boolean) = _ui.update { it.copy(consent = value) }

    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    fun startRecording() {
        if (!_ui.value.consent || recordJob != null) return
        pending = null
        val r = MicRecorder(maxSeconds = MAX_RECORD_SECONDS).also { recorder = it }
        _ui.update { it.copy(recording = true, elapsedMs = 0, level = 0f, report = null, canSave = false, error = null) }
        recordJob = viewModelScope.launch {
            val result = runCatching { r.record { ms, rms -> _ui.update { it.copy(elapsedMs = ms, level = rms) } } }
            recordJob = null
            recorder = null
            result.onSuccess { samples ->
                val report = withContext(Dispatchers.Default) { VoiceSampleCheck.analyze(samples, MyVoiceStore.SAMPLE_RATE) }
                val longEnough = samples.size >= MyVoiceStore.SAMPLE_RATE * MyVoiceStore.REFERENCE_SECONDS
                pending = samples.takeIf { report.ok && longEnough }
                _ui.update {
                    it.copy(recording = false, report = report, canSave = pending != null, recordedMs = samples.size * 1000L / MyVoiceStore.SAMPLE_RATE)
                }
            }.onFailure { e -> _ui.update { it.copy(recording = false, error = e.message) } }
        }
    }

    fun stopRecording() { recorder?.stop() }

    fun save() {
        val samples = pending ?: return
        val report = _ui.value.report ?: return
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    store.save(samples, MyVoiceStore.SAMPLE_RATE, report, consentAtMs = System.currentTimeMillis(), nowMs = System.currentTimeMillis())
                }
            }.onSuccess { pending = null; _ui.update { it.copy(report = null, canSave = false) }; refresh() }
                .onFailure { e -> _ui.update { it.copy(error = e.message) } }
        }
    }

    fun discard() { pending = null; _ui.update { it.copy(report = null, canSave = false, recordedMs = 0) } }

    fun use() {
        val v = store.voice() ?: return
        if (!_ui.value.modelInstalled) return
        graph.voiceSettings.neuralVoiceId = v.id
        graph.voiceSettings.source = VoiceSource.NEURAL
        refresh()
    }

    fun preview(text: String) {
        if (store.voice() == null || !_ui.value.modelInstalled) return
        graph.playback.playText(text, MyVoiceStore.VOICE_ID)
    }

    /**
     * Borra la grabación, el perfil y el audio ya generado (la caché no distingue voces por nombre, así que se
     * vacía entera: los libros con otras voces se vuelven a sintetizar al escucharlos).
     */
    fun delete() {
        viewModelScope.launch {
            if (graph.voiceSettings.neuralVoiceId == MyVoiceStore.VOICE_ID) {
                graph.playback.stop()
                graph.voiceSettings.neuralVoiceId = VoiceCatalog.DEFAULT_VOICE_ID
            }
            withContext(Dispatchers.IO) {
                store.delete()
                graph.audioCache.clearAll()
            }
            refresh()
        }
    }

    override fun onCleared() { recorder?.stop() }

    companion object {
        const val MAX_RECORD_SECONDS = 20
    }
}
