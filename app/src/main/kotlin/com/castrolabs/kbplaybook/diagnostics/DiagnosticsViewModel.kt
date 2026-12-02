package com.castrolabs.kbplaybook.diagnostics

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.castrolabs.kbplaybook.KbApp
import com.castrolabs.kbplaybook.core.model.VoiceDescriptor
import com.castrolabs.kbplaybook.engine.cache.AudioCacheKey
import com.castrolabs.kbplaybook.engine.text.NarrationPlanner
import com.castrolabs.kbplaybook.engine.text.PreparedSegment
import com.castrolabs.kbplaybook.engine.text.RawChapter
import com.castrolabs.kbplaybook.engine.tts.AndroidSystemTtsEngine
import com.castrolabs.kbplaybook.engine.tts.InstalledTtsEngine
import com.castrolabs.kbplaybook.engine.tts.SynthesisParams
import com.castrolabs.kbplaybook.engine.tts.neural.SherpaOnnxEngine
import com.castrolabs.kbplaybook.engine.voicepack.InstallProgress
import com.castrolabs.kbplaybook.engine.voicepack.NeuralVoice
import com.castrolabs.kbplaybook.engine.voicepack.VoiceCatalog
import com.castrolabs.kbplaybook.engine.voicepack.VoicePack
import com.castrolabs.kbplaybook.narration.NarrationController
import com.castrolabs.kbplaybook.narration.NarrationState
import com.castrolabs.kbplaybook.narration.NeuralSynthesizer
import com.castrolabs.kbplaybook.narration.SystemSynthesizer
import com.castrolabs.kbplaybook.narration.PrepareBookWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class VoiceSource { NEURAL, SYSTEM }

sealed interface EngineStatus {
    data object Initializing : EngineStatus
    data object Ready : EngineStatus
    data class Error(val message: String) : EngineStatus
}

/** Estado de un paquete de voz en la UI. */
sealed interface PackStatus {
    data object NotInstalled : PackStatus
    data class Paused(val bytes: Long) : PackStatus
    data class Downloading(val bytes: Long, val total: Long) : PackStatus
    data object Installing : PackStatus
    data object Installed : PackStatus
    data class Failed(val message: String) : PackStatus
}

/** Progreso del modo preparado (generación anticipada en segundo plano). */
data class PrepareState(
    val running: Boolean = false,
    val done: Int = 0,
    val total: Int = 0,
    val finished: Boolean = false,
    val error: String? = null,
)

data class LabState(
    val source: VoiceSource = VoiceSource.NEURAL,
    val packStatus: Map<String, PackStatus> = emptyMap(),
    val selectedNeuralVoiceId: String? = null,
    val systemStatus: EngineStatus = EngineStatus.Initializing,
    val systemEngines: List<InstalledTtsEngine> = emptyList(),
    val selectedSystemEngine: String? = null,
    val systemVoices: List<VoiceDescriptor> = emptyList(),
    val selectedSystemVoiceId: String? = null,
    val showAllLanguages: Boolean = false,
    val text: String = "",
    val segments: List<PreparedSegment> = emptyList(),
    val playbackSpeed: Float = 1.0f,
    val pitch: Float = 1.0f,
    val narration: NarrationState = NarrationState(),
    val cacheBytes: Long = 0,
    val prepare: PrepareState = PrepareState(),
) {
    val canNarrate: Boolean
        get() = segments.isNotEmpty() && when (source) {
            VoiceSource.NEURAL -> selectedNeuralVoiceId != null
            VoiceSource.SYSTEM -> systemStatus == EngineStatus.Ready
        }
}

class DiagnosticsViewModel(app: Application) : AndroidViewModel(app) {

    private val graph = (app as KbApp).graph
    private val prefs = app.getSharedPreferences("kb_lab", Context.MODE_PRIVATE)
    private val planner = NarrationPlanner()
    private val neural = graph.neural
    private var system: AndroidSystemTtsEngine? = null
    private val downloads = mutableMapOf<String, Job>()
    private val cancelled = mutableSetOf<String>()

    val controller = NarrationController(app, viewModelScope, graph.audioCache, graph.positions)

    private val _state = MutableStateFlow(LabState())
    val state: StateFlow<LabState> = _state.asStateFlow()

    private var started = false

    fun start(sampleText: String) {
        if (started) return
        started = true
        updateText(sampleText)
        _state.update {
            it.copy(
                source = runCatching { VoiceSource.valueOf(prefs.getString("source", "NEURAL")!!) }.getOrDefault(VoiceSource.NEURAL),
                playbackSpeed = prefs.getFloat("speed", 1.0f),
            )
        }
        refreshPacks()
        (prefs.getString("neural_voice", null) ?: VoiceCatalog.DEFAULT_VOICE_ID)
            .let { id -> VoiceCatalog.voice(id)?.let { selectNeuralVoice(it) } }
        connectSystem(null)
        viewModelScope.launch { controller.state.collect { n -> _state.update { it.copy(narration = n) } } }
        viewModelScope.launch {
            WorkManager.getInstance(getApplication())
                .getWorkInfosForUniqueWorkFlow(PrepareBookWorker.uniqueName(SAMPLE_BOOK_ID))
                .collect { infos ->
                    val info = infos.firstOrNull() ?: return@collect
                    val data = if (info.state.isFinished) info.outputData else info.progress
                    val p = PrepareState(
                        running = info.state == WorkInfo.State.RUNNING || info.state == WorkInfo.State.ENQUEUED,
                        done = data.getInt(PrepareBookWorker.KEY_DONE, 0),
                        total = data.getInt(PrepareBookWorker.KEY_TOTAL, 0),
                        finished = info.state == WorkInfo.State.SUCCEEDED,
                        error = data.getString(PrepareBookWorker.KEY_ERROR),
                    )
                    _state.update { it.copy(prepare = p) }
                    if (info.state.isFinished) refreshPacks()
                }
        }
    }

    private fun refreshPacks() {
        viewModelScope.launch {
            val statuses = withContext(Dispatchers.IO) {
                VoiceCatalog.packs.associate { p ->
                    p.id to when {
                        graph.voiceInstaller.isInstalled(p) -> PackStatus.Installed
                        graph.voiceInstaller.partialBytes(p) > 0 -> PackStatus.Paused(graph.voiceInstaller.partialBytes(p))
                        else -> PackStatus.NotInstalled
                    }
                }
            }
            val cache = withContext(Dispatchers.IO) { graph.audioCache.sizeBytes() }
            _state.update { s ->
                s.copy(packStatus = statuses.mapValues { (id, st) -> if (id in downloads) s.packStatus[id] ?: st else st }, cacheBytes = cache)
            }
        }
    }

    fun setSource(source: VoiceSource) {
        controller.stop()
        prefs.edit { putString("source", source.name) }
        _state.update { it.copy(source = source) }
    }

    // ---------- Voces neuronales ----------

    fun download(pack: VoicePack) {
        if (downloads.containsKey(pack.id)) return
        cancelled -= pack.id
        _state.update { it.copy(packStatus = it.packStatus + (pack.id to PackStatus.Downloading(graph.voiceInstaller.partialBytes(pack), pack.sizeBytes))) }
        downloads[pack.id] = viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    graph.voiceInstaller.install(
                        pack,
                        onProgress = { p ->
                            val st = when (p) {
                                is InstallProgress.Downloading -> PackStatus.Downloading(p.bytes, p.total)
                                InstallProgress.Verifying, is InstallProgress.Extracting -> PackStatus.Installing
                                is InstallProgress.Installed -> PackStatus.Installed
                            }
                            _state.update { it.copy(packStatus = it.packStatus + (pack.id to st)) }
                        },
                        isCancelled = { pack.id in cancelled },
                    )
                }
            }
            downloads.remove(pack.id)
            result.onFailure { e ->
                val st = if (pack.id in cancelled) PackStatus.Paused(graph.voiceInstaller.partialBytes(pack))
                else PackStatus.Failed(e.message ?: "error")
                _state.update { it.copy(packStatus = it.packStatus + (pack.id to st)) }
            }.onSuccess {
                if (_state.value.selectedNeuralVoiceId == null) {
                    VoiceCatalog.voices.firstOrNull { it.packId == pack.id }?.let(::selectNeuralVoice)
                }
                refreshPacks()
            }
        }
    }

    fun cancelDownload(pack: VoicePack) {
        cancelled += pack.id
    }

    fun deletePack(pack: VoicePack) {
        if (_state.value.selectedNeuralVoiceId?.let { VoiceCatalog.voice(it)?.packId } == pack.id) {
            controller.stop()
            neural.shutdown()
            _state.update { it.copy(selectedNeuralVoiceId = null) }
            prefs.edit { remove("neural_voice") }
        }
        viewModelScope.launch {
            withContext(Dispatchers.IO) { graph.voiceInstaller.uninstall(pack) }
            refreshPacks()
        }
    }

    fun selectNeuralVoice(voice: NeuralVoice) {
        val pack = VoiceCatalog.pack(voice.packId) ?: return
        if (!graph.voiceInstaller.isInstalled(pack)) return
        controller.stop()
        if (neural.selectVoice(with(SherpaOnnxEngine) { voice.toDescriptor() })) {
            prefs.edit { putString("neural_voice", voice.id) }
            _state.update { it.copy(selectedNeuralVoiceId = voice.id) }
        }
    }

    // ---------- Motor del sistema ----------

    fun selectSystemEngine(packageName: String) {
        if (packageName != _state.value.selectedSystemEngine) connectSystem(packageName)
    }

    private fun connectSystem(packageName: String?) {
        system?.shutdown()
        _state.update { it.copy(systemStatus = EngineStatus.Initializing, systemVoices = emptyList(), selectedSystemVoiceId = null) }
        val engine = AndroidSystemTtsEngine(getApplication(), packageName)
        system = engine
        viewModelScope.launch {
            val r = engine.initialize()
            if (r.isFailure) {
                _state.update { it.copy(systemStatus = EngineStatus.Error(r.exceptionOrNull()?.message ?: "?")) }
                return@launch
            }
            val engines = engine.installedEngines()
            val voices = engine.voices()
            val preferred = voices.firstOrNull { !it.requiresNetwork && it.languageTag.startsWith("es") }
            preferred?.let { engine.selectVoice(it) }
            _state.update {
                it.copy(
                    systemStatus = EngineStatus.Ready, systemEngines = engines,
                    selectedSystemEngine = packageName ?: engines.firstOrNull()?.packageName,
                    systemVoices = voices, selectedSystemVoiceId = preferred?.id,
                )
            }
        }
    }

    fun selectSystemVoice(voice: VoiceDescriptor) {
        controller.stop()
        if (system?.selectVoice(voice) == true) _state.update { it.copy(selectedSystemVoiceId = voice.id) }
    }

    fun setShowAllLanguages(show: Boolean) = _state.update { it.copy(showAllLanguages = show) }

    // ---------- Texto y narración ----------

    fun updateText(text: String) {
        controller.stop()
        val segments = planner.prepare(listOf(RawChapter("Prueba", text))).flatMap { it.segments }
        _state.update { it.copy(text = text, segments = segments) }
    }

    fun setPlaybackSpeed(speed: Float) {
        controller.setPlaybackSpeed(speed)
        prefs.edit { putFloat("speed", speed) }
        _state.update { it.copy(playbackSpeed = speed) }
    }

    fun setPitch(pitch: Float) = _state.update { it.copy(pitch = pitch) }

    fun narrate() {
        val s = _state.value
        if (!s.canNarrate) return
        val synthesizer = when (s.source) {
            VoiceSource.NEURAL -> {
                val v = VoiceCatalog.voice(s.selectedNeuralVoiceId ?: return) ?: return
                NeuralSynthesizer(neural, v)
            }
            VoiceSource.SYSTEM -> SystemSynthesizer(system ?: return, s.selectedSystemVoiceId ?: "default", s.pitch)
        }
        controller.setPlaybackSpeed(s.playbackSpeed)
        controller.start(
            bookId = SAMPLE_BOOK_ID,
            textVersion = AudioCacheKey.textHash(s.text),
            plan = s.segments,
            synthesizer = synthesizer,
            params = SynthesisParams(pitch = if (s.source == VoiceSource.SYSTEM) s.pitch else 1f),
            paragraphPauseMs = PARAGRAPH_PAUSE_MS,
            resumeRewindMs = RESUME_REWIND_MS,
        )
    }

    /** Genera todo el audio del texto en segundo plano con la voz neuronal elegida. */
    fun prepareAll() {
        val s = _state.value
        val voiceId = s.selectedNeuralVoiceId ?: return
        PrepareBookWorker.enqueue(getApplication(), SAMPLE_BOOK_ID, voiceId, s.text, PARAGRAPH_PAUSE_MS)
    }

    fun cancelPrepare() = PrepareBookWorker.cancel(getApplication(), SAMPLE_BOOK_ID)

    fun togglePlayPause() = controller.togglePlayPause()
    fun next() = controller.nextSegment()
    fun previous() = controller.previousSegment()

    fun stop() {
        controller.stop()
        refreshPacks()
    }

    fun restartFromBeginning() {
        controller.stop()
        graph.positions.clear(SAMPLE_BOOK_ID)
        narrate()
    }

    fun clearAudioCache() {
        controller.stop()
        viewModelScope.launch {
            withContext(Dispatchers.IO) { graph.audioCache.clearAll() }
            refreshPacks()
        }
    }

    override fun onCleared() {
        controller.release()
        system?.shutdown()
    }

    companion object {
        const val SAMPLE_BOOK_ID = "muestra-laboratorio"
        const val PARAGRAPH_PAUSE_MS = 450
        const val RESUME_REWIND_MS = 3_000L
    }
}
