package com.castrolabs.kbplaybook.myvoice

import android.Manifest
import android.app.Application
import android.net.Uri
import androidx.annotation.RequiresPermission
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.castrolabs.kbplaybook.KbApp
import com.castrolabs.kbplaybook.R
import com.castrolabs.kbplaybook.engine.voicepack.VoicePackException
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
import java.io.File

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
    /** Instalando el modelo desde un archivo elegido por el usuario. */
    val installing: Boolean = false,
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

    /**
     * Instala el modelo desde un archivo (el `.tar.bz2` o el `.zip` del artefacto de CI). Solo se acepta si su
     * SHA-256 coincide con el del catálogo; el archivo original del usuario no se modifica.
     */
    fun installFromFile(uri: Uri) {
        val pack = VoiceCatalog.pack(MyVoiceStore.PACK_ID) ?: return
        if (_ui.value.installing) return
        val app = getApplication<Application>()
        _ui.update { it.copy(installing = true, error = null) }
        viewModelScope.launch {
            val tmp = File(app.cacheDir, "myvoice-pack.tar.bz2")
            runCatching {
                withContext(Dispatchers.IO) {
                    val input = app.contentResolver.openInputStream(uri) ?: error(app.getString(R.string.myvoice_install_unreadable))
                    input.use { PackArchive.extract(it, tmp, pack.sizeBytes + 1) }
                    graph.voiceInstaller.installFromArchive(pack, tmp)
                }
            }.onFailure { e ->
                val msg = if (e is VoicePackException && e.message.orEmpty().startsWith("Integridad")) app.getString(R.string.myvoice_install_wrong) else e.message
                _ui.update { it.copy(error = msg) }
            }
            withContext(Dispatchers.IO) { tmp.delete() }
            _ui.update { it.copy(installing = false) }
            refresh()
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
