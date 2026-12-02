package com.castrolabs.kbplaybook.diagnostics

import android.app.Application
import android.content.Context
import android.net.Uri
import com.castrolabs.kbplaybook.engine.documents.DocumentError
import com.castrolabs.kbplaybook.library.ImportUi
import com.castrolabs.kbplaybook.library.StoredBook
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
    val books: List<StoredBook> = emptyList(),
    val importing: ImportUi? = null,
    /** Libro abierto en el detalle (lista de capítulos). */
    val openBookId: String? = null,
    val openBookChapters: List<String> = emptyList(),
    /** Libro que se está narrando; null = texto de prueba. */
    val activeBookId: String? = null,
    val activeTextVersion: String? = null,
    /** El libro activo es un audiolibro (se reproduce sin voz sintetizada). */
    val activeIsAudio: Boolean = false,
) {
    /** Hay una voz lista para narrar un libro. */
    val canNarrateBook: Boolean
        get() = when (source) {
            VoiceSource.NEURAL -> selectedNeuralVoiceId != null
            VoiceSource.SYSTEM -> systemStatus == EngineStatus.Ready
        }

    val canNarrate: Boolean
        get() = segments.isNotEmpty() && (activeIsAudio || when (source) {
            VoiceSource.NEURAL -> selectedNeuralVoiceId != null
            VoiceSource.SYSTEM -> systemStatus == EngineStatus.Ready
        })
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
    /** Audiolibros MP3/M4B: reproducción directa, sin síntesis. */
    val audioController = com.castrolabs.kbplaybook.narration.AudioBookController(app, viewModelScope)
    private var audioMode = false

    private val _state = MutableStateFlow(LabState())
    val state: StateFlow<LabState> = _state.asStateFlow()

    private var started = false

    init {
        // El progreso de los libros reales se guarda en la biblioteca (estado, porcentaje, última escucha).
        controller.onPositionSaved = { bookId, pos, index, total ->
            if (bookId != SAMPLE_BOOK_ID) viewModelScope.launch {
                val progress = if (total <= 1) 1f else index.toFloat() / (total - 1)
                graph.library.saveProgress(bookId, pos.chapterIndex, pos.segmentIndex, progress)
            }
        }
        viewModelScope.launch { graph.library.syncFromStore() }
        viewModelScope.launch { graph.importer.state.collect { imp -> _state.update { it.copy(importing = imp) } } }
        viewModelScope.launch {
            graph.importer.imported.collect { id -> refreshBooks(); openBook(id) }
        }
    }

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
        refreshBooks()
        (prefs.getString("neural_voice", null) ?: VoiceCatalog.DEFAULT_VOICE_ID)
            .let { id -> VoiceCatalog.voice(id)?.let { selectNeuralVoice(it) } }
        connectSystem(null)
        viewModelScope.launch { controller.state.collect { n -> if (!audioMode) _state.update { it.copy(narration = n) } } }
        viewModelScope.launch { audioController.state.collect { n -> if (audioMode) _state.update { it.copy(narration = n) } } }
        audioController.onPositionSaved = { bookId, chapter, file, ms, progress ->
            viewModelScope.launch { graph.library.saveAudioProgress(bookId, chapter, file, ms, progress) }
        }
        observePrepare(SAMPLE_BOOK_ID)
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


    private var prepareJob: Job? = null

    private fun observePrepare(bookId: String) {
        prepareJob?.cancel()
        prepareJob = viewModelScope.launch {
            WorkManager.getInstance(getApplication())
                .getWorkInfosForUniqueWorkFlow(PrepareBookWorker.uniqueName(bookId))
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

    // ---------- Libros ----------

    fun refreshBooks() {
        viewModelScope.launch {
            val books = withContext(Dispatchers.IO) { graph.books.list() }
            _state.update { it.copy(books = books) }
        }
    }

    fun retryWithOcr() = graph.importer.retryWithOcr()

    fun importBooks(uris: List<Uri>, allowOcr: Boolean = false) = graph.importer.import(uris, allowOcr)

    fun dismissImportError() = graph.importer.dismiss()

    fun openBook(id: String?) {
        if (id == null) { _state.update { it.copy(openBookId = null, openBookChapters = emptyList()) }; return }
        viewModelScope.launch {
            val titles = withContext(Dispatchers.IO) { runCatching { graph.books.chapters(id).map { it.title } }.getOrDefault(emptyList()) }
            _state.update { it.copy(openBookId = id, openBookChapters = titles) }
        }
    }

    /** Borra la copia administrada del libro y su audio generado. El archivo original del usuario no se toca. */
    fun deleteBook(id: String) {
        if (_state.value.activeBookId == id) controller.stop()
        viewModelScope.launch {
            graph.library.remove(listOf(id)) { bid ->
                graph.audioCache.clearBook(bid)
                graph.positions.clear(bid)
                graph.pinBook(bid, false)
            }
            _state.update { s ->
                s.copy(
                    openBookId = s.openBookId.takeIf { it != id },
                    activeBookId = s.activeBookId.takeIf { it != id },
                    segments = if (s.activeBookId == id) planner.prepare(listOf(RawChapter("Prueba", s.text))).flatMap { it.segments } else s.segments,
                )
            }
            refreshBooks()
        }
    }

    /** Narra el libro [id]; con [chapterIndex] empieza en ese capítulo, si no retoma donde quedó. */
    fun narrateBook(id: String, chapterIndex: Int? = null) {
        viewModelScope.launch {
            val book = graph.library.book(id) ?: return@launch
            if (book.format == "MP3" || book.format == "M4B") {
                val stored = withContext(Dispatchers.IO) { graph.library.stored(id) } ?: return@launch
                val titles = withContext(Dispatchers.IO) { graph.books.chapters(id).map { it.title } }
                val chapters = stored.audioChapters.mapIndexed { i, c -> c.copy(title = titles.getOrElse(i) { "Capítulo ${i + 1}" }) }
                controller.stop(); audioMode = true
                _state.update {
                    it.copy(
                        activeBookId = id, activeTextVersion = book.textVersion, activeIsAudio = true,
                        segments = chapters.mapIndexed { i, c -> com.castrolabs.kbplaybook.engine.text.PreparedSegment(com.castrolabs.kbplaybook.core.model.TextPosition(i, 0), 0, c.title) },
                    )
                }
                audioController.setPlaybackSpeed(_state.value.playbackSpeed)
                audioController.start(id, stored.sources, chapters, book.posSegment, book.posOffsetMs, RESUME_REWIND_MS, chapterIndex)
                return@launch
            }
            audioController.stop(); audioMode = false
            val plan = withContext(Dispatchers.Default) { planner.prepare(graph.books.chapters(id)).flatMap { it.segments } }
            controller.stop()
            _state.update { it.copy(activeBookId = id, activeTextVersion = book.textVersion, activeIsAudio = false, segments = plan) }
            narrate(startAt = chapterIndex?.let { c -> plan.firstOrNull { it.position.chapterIndex == c }?.position })
        }
    }

    fun useSampleText() {
        controller.stop(); audioController.stop(); audioMode = false
        val s = _state.value
        _state.update { it.copy(activeBookId = null, activeTextVersion = null, activeIsAudio = false, segments = planner.prepare(listOf(RawChapter("Prueba", s.text))).flatMap { it.segments }) }
    }

    // ---------- Texto y narración ----------

    fun updateText(text: String) {
        val s = _state.value
        if (s.activeBookId == null) controller.stop()
        val segments = planner.prepare(listOf(RawChapter("Prueba", text))).flatMap { it.segments }
        _state.update { it.copy(text = text, segments = if (it.activeBookId == null) segments else it.segments) }
    }

    fun setPlaybackSpeed(speed: Float) {
        controller.setPlaybackSpeed(speed)
        audioController.setPlaybackSpeed(speed)
        prefs.edit { putFloat("speed", speed) }
        _state.update { it.copy(playbackSpeed = speed) }
    }

    fun setPitch(pitch: Float) = _state.update { it.copy(pitch = pitch) }

    fun narrate() {
        val s = _state.value
        if (audioMode && s.activeBookId != null) { narrateBook(s.activeBookId); return }
        narrate(startAt = null)
    }

    private fun narrate(startAt: com.castrolabs.kbplaybook.core.model.TextPosition?) {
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
            bookId = s.activeBookId ?: SAMPLE_BOOK_ID,
            textVersion = s.activeTextVersion ?: AudioCacheKey.textHash(s.text),
            plan = s.segments,
            synthesizer = synthesizer,
            params = SynthesisParams(pitch = if (s.source == VoiceSource.SYSTEM) s.pitch else 1f),
            paragraphPauseMs = PARAGRAPH_PAUSE_MS,
            resumeRewindMs = RESUME_REWIND_MS,
            startAt = startAt,
        )
    }

    /** Genera todo el audio del texto en segundo plano con la voz neuronal elegida. */
    fun prepareAll() {
        val s = _state.value
        val voiceId = s.selectedNeuralVoiceId ?: return
        if (s.activeBookId != null) {
            PrepareBookWorker.enqueueStoredBook(getApplication(), s.activeBookId, voiceId, PARAGRAPH_PAUSE_MS)
        } else {
            PrepareBookWorker.enqueue(getApplication(), SAMPLE_BOOK_ID, voiceId, s.text, PARAGRAPH_PAUSE_MS)
        }
        observePrepare(s.activeBookId ?: SAMPLE_BOOK_ID)
    }

    fun cancelPrepare() = PrepareBookWorker.cancel(getApplication(), _state.value.activeBookId ?: SAMPLE_BOOK_ID)

    fun togglePlayPause() = if (audioMode) audioController.togglePlayPause() else controller.togglePlayPause()
    fun next() = if (audioMode) audioController.nextChapter() else controller.nextSegment()
    fun previous() = if (audioMode) audioController.previousChapter() else controller.previousSegment()

    fun stop() {
        controller.stop()
        audioController.stop()
        refreshPacks()
    }

    fun restartFromBeginning() {
        controller.stop()
        graph.positions.clear(_state.value.activeBookId ?: SAMPLE_BOOK_ID)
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
        audioController.release()
        system?.shutdown()
    }

    companion object {
        const val SAMPLE_BOOK_ID = "muestra-laboratorio"
        const val PARAGRAPH_PAUSE_MS = 450
        const val RESUME_REWIND_MS = 3_000L
    }
}
