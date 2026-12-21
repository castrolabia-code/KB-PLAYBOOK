package com.castrolabs.kbplaybook.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.castrolabs.kbplaybook.KbApp
import com.castrolabs.kbplaybook.core.database.BookEntity
import com.castrolabs.kbplaybook.core.database.BookmarkEntity
import com.castrolabs.kbplaybook.core.database.LibraryQuery
import com.castrolabs.kbplaybook.core.database.ReadingState
import com.castrolabs.kbplaybook.core.database.SortField
import com.castrolabs.kbplaybook.core.model.VoiceDescriptor
import com.castrolabs.kbplaybook.engine.tts.AndroidSystemTtsEngine
import com.castrolabs.kbplaybook.engine.tts.InstalledTtsEngine
import com.castrolabs.kbplaybook.engine.voicepack.InstallProgress
import com.castrolabs.kbplaybook.engine.voicepack.NeuralVoice
import com.castrolabs.kbplaybook.engine.voicepack.VoiceCatalog
import com.castrolabs.kbplaybook.engine.voicepack.VoicePack
import com.castrolabs.kbplaybook.narration.NowPlaying
import com.castrolabs.kbplaybook.narration.VoiceSource
import com.castrolabs.kbplaybook.settings.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Reproductor y mini reproductor. */
@OptIn(ExperimentalCoroutinesApi::class)
class PlayerViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = (app as KbApp).graph
    val playback = graph.playback
    val now: StateFlow<NowPlaying> = playback.now
    val settings: StateFlow<Settings> = graph.settings.state
    val bookmarks: StateFlow<List<BookmarkEntity>> = playback.now.map { it.book?.id }
        .flatMapLatest { id -> id?.let { graph.database.library().observeBookmarks(it) } ?: flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    fun play(bookId: String, chapter: Int? = null) = playback.play(bookId, chapter)
    fun toggle() = playback.togglePlayPause()
    fun skipBack() = playback.skipBack()
    fun skipForward() = playback.skipForward()
    fun nextChapter() = playback.nextChapter()
    fun previousChapter() = playback.previousChapter()
    fun goToChapter(i: Int) = playback.goToChapter(i)
    fun setSpeed(s: Float) = playback.setSpeed(s)
    fun sleepMinutes(m: Int) = playback.setSleepMinutes(m)
    fun sleepEndOfChapter() = playback.setSleepEndOfChapter()
    fun cancelSleep() = playback.cancelSleep()
    fun setVisualizerActive(a: Boolean) = playback.setVisualizerActive(a)
    fun stop() = playback.stop()
    fun openBookmark(b: BookmarkEntity) = playback.openBookmark(b)
    fun deleteBookmark(b: BookmarkEntity) { viewModelScope.launch { graph.database.library().deleteBookmark(b.id) } }
    fun addBookmark() { viewModelScope.launch { playback.addBookmark()?.let { _toast.value = "bookmark" } } }
    fun consumeToast() { _toast.value = null }
    val repeatSegment: StateFlow<Boolean> = playback.repeatSegment

    // ---- Fase 9.1: sugerencia de voz de bajo consumo con el teléfono caliente (nunca se cambia sola) ----
    val thermal = graph.thermal.level
    fun lowPowerVoiceId(): String? = graph.voiceSettings.lowPowerVoiceId
    fun mainVoiceId(): String? = graph.voiceSettings.neuralVoiceId
    fun switchToLowPower() { lowPowerVoiceId()?.let(playback::switchVoice) }

    // ---- KB Smart Recap ----
    private val _recap = MutableStateFlow<Pair<com.castrolabs.kbplaybook.engine.summary.RecapScope, List<com.castrolabs.kbplaybook.engine.summary.RecapSection>>?>(null)
    val recap: StateFlow<Pair<com.castrolabs.kbplaybook.engine.summary.RecapScope, List<com.castrolabs.kbplaybook.engine.summary.RecapSection>>?> = _recap.asStateFlow()

    fun buildRecap(scope: com.castrolabs.kbplaybook.engine.summary.RecapScope) {
        val n = now.value
        if (n.segments.isEmpty() || n.book == null) return
        viewModelScope.launch {
            val sections = withContext(Dispatchers.Default) {
                val sentences = n.segments.mapIndexed { i, s -> com.castrolabs.kbplaybook.engine.summary.SourceSentence(i, s.position.chapterIndex, s.text) }
                com.castrolabs.kbplaybook.engine.summary.RecapBuilder.build(sentences, n.chapterTitles, n.narration.currentIndex.coerceAtLeast(0), scope)
            }
            _recap.value = scope to sections
        }
    }

    fun closeRecap() { _recap.value = null }

    fun listenRecap() {
        val (_, sections) = _recap.value ?: return
        val book = now.value.book ?: return
        val text = sections.joinToString("\n\n") { s -> (if (s.title.isNotBlank()) s.title + ".\n" else "") + s.picks.joinToString(" ") { it.sentence.text } }
        if (text.isBlank()) return
        _recap.value = null
        playback.playRecapThenResume(text, book.id, book.voiceId)
    }

    /** Ejecuta una orden de voz; devuelve el texto a mostrar como confirmación. */
    fun execute(cmd: com.castrolabs.kbplaybook.extras.VoiceCommand, wasPlaying: Boolean): String {
        val res = getApplication<Application>().resources
        val n = now.value
        fun resumeIfNeeded() { if (wasPlaying && !playback.player.isPlaying) playback.togglePlayPause() }
        return when (cmd) {
            com.castrolabs.kbplaybook.extras.VoiceCommand.Play -> { if (!playback.player.isPlaying) playback.resumeOrToggle(); res.getString(com.castrolabs.kbplaybook.R.string.vc_play) }
            com.castrolabs.kbplaybook.extras.VoiceCommand.Pause -> { if (playback.player.isPlaying) playback.togglePlayPause(); res.getString(com.castrolabs.kbplaybook.R.string.vc_pause) }
            com.castrolabs.kbplaybook.extras.VoiceCommand.NextChapter -> { playback.nextChapter(); resumeIfNeeded(); res.getString(com.castrolabs.kbplaybook.R.string.player_next_chapter) }
            com.castrolabs.kbplaybook.extras.VoiceCommand.PreviousChapter -> { playback.previousChapter(); resumeIfNeeded(); res.getString(com.castrolabs.kbplaybook.R.string.player_prev_chapter) }
            is com.castrolabs.kbplaybook.extras.VoiceCommand.GoToChapter -> {
                val i = cmd.number - 1
                if (i in n.chapterTitles.indices) { playback.goToChapter(i); resumeIfNeeded(); res.getString(com.castrolabs.kbplaybook.R.string.vc_chapter, cmd.number) }
                else { resumeIfNeeded(); res.getString(com.castrolabs.kbplaybook.R.string.vc_no_chapter, cmd.number) }
            }
            is com.castrolabs.kbplaybook.extras.VoiceCommand.Rewind -> { playback.seekBy(-cmd.seconds * 1000L); resumeIfNeeded(); res.getString(com.castrolabs.kbplaybook.R.string.player_rewind, cmd.seconds) }
            is com.castrolabs.kbplaybook.extras.VoiceCommand.Forward -> { playback.seekBy(cmd.seconds * 1000L); resumeIfNeeded(); res.getString(com.castrolabs.kbplaybook.R.string.player_forward, cmd.seconds) }
            is com.castrolabs.kbplaybook.extras.VoiceCommand.Speed -> { playback.setSpeed(cmd.value); resumeIfNeeded(); "%.2f×".format(cmd.value) }
            com.castrolabs.kbplaybook.extras.VoiceCommand.Bookmark -> { addBookmark(); resumeIfNeeded(); res.getString(com.castrolabs.kbplaybook.R.string.player_bookmark_added) }
            is com.castrolabs.kbplaybook.extras.VoiceCommand.SleepMinutes -> { playback.setSleepMinutes(cmd.minutes.coerceIn(1, 600)); resumeIfNeeded(); res.getString(com.castrolabs.kbplaybook.R.string.player_sleep_min, cmd.minutes) }
            com.castrolabs.kbplaybook.extras.VoiceCommand.SleepEndOfChapter -> { playback.setSleepEndOfChapter(); resumeIfNeeded(); res.getString(com.castrolabs.kbplaybook.R.string.player_sleep_chapter_on) }
            com.castrolabs.kbplaybook.extras.VoiceCommand.CancelSleep -> { playback.cancelSleep(); resumeIfNeeded(); res.getString(com.castrolabs.kbplaybook.R.string.vc_sleep_off) }
            com.castrolabs.kbplaybook.extras.VoiceCommand.WhereAmI -> {
                resumeIfNeeded()
                res.getString(com.castrolabs.kbplaybook.R.string.vc_where, n.currentChapter + 1, n.chapterTitles.getOrNull(n.currentChapter).orEmpty(), (if (n.totalMs > 0) n.elapsedMs * 100 / n.totalMs else 0).toInt())
            }
        }
    }

    /** "Reproducir <libro>" por voz: el mejor resultado de la biblioteca; sin texto, retoma el último libro. */
    fun playFromSearch(query: String) {
        if (query.isBlank()) { playback.resumeOrToggle(); return }
        viewModelScope.launch {
            val hit = graph.database.library().query(
                com.castrolabs.kbplaybook.core.database.LibraryQuery(search = query, sort = com.castrolabs.kbplaybook.core.database.SortField.LAST_PLAYED).toSql(limit = 1),
            ).firstOrNull()
            if (hit != null) playback.play(hit.id) else playback.resumeOrToggle()
        }
    }

    fun setMode(m: com.castrolabs.kbplaybook.settings.ListeningMode) {
        graph.settings.update { it.copy(listeningMode = m) }
        // Estudio vuelve a la reproducción normal si se sale con la repetición activa.
        if (m != com.castrolabs.kbplaybook.settings.ListeningMode.STUDY) playback.setRepeatSegment(false)
    }
    fun updateSettings(f: (Settings) -> Settings) = graph.settings.update(f)
    fun setRepeat(on: Boolean) = playback.setRepeatSegment(on)
    fun goToSegment(i: Int) = playback.goToSegment(i)
    fun seekToFraction(f: Float) = playback.seekToFraction(f)
    fun chapterAtFraction(f: Float) = playback.chapterAtFraction(f)
    /** Nota de estudio: un marcador con texto propio. */
    fun addNote(text: String) { viewModelScope.launch { playback.addBookmark(text.trim().take(500).ifBlank { null })?.let { _toast.value = "bookmark" } } }

    fun toggleFavorite() {
        val b = now.value.book ?: return
        viewModelScope.launch { graph.library.setFavorite(listOf(b.id), !b.favorite) }
    }
}

/** Inicio: continuar escuchando, recientes, favoritos, colecciones, estadísticas y recomendaciones. */
class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = (app as KbApp).graph
    private val dao = graph.database.library()
    val continueListening = graph.library.observeContinue(10).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val recent = graph.library.observeRecent(12).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val stats = graph.library.observeStats().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val collections = graph.library.observeCollections().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val playlists = graph.playlists.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val extras = graph.database.extras()
    val listening: StateFlow<com.castrolabs.kbplaybook.narration.StatsSummary?> =
        combine(extras.observeAllDays(), extras.observeTotalMs()) { days, total ->
            com.castrolabs.kbplaybook.narration.StatsSummary.from(days.map { it.day to it.ms }, total, java.time.LocalDate.now())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val topBooks = extras.observeTopBooks(5).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // ---- Listas ----
    private val _openList = MutableStateFlow<Pair<com.castrolabs.kbplaybook.core.database.PlaylistWithCount, List<BookEntity>>?>(null)
    val openList: StateFlow<Pair<com.castrolabs.kbplaybook.core.database.PlaylistWithCount, List<BookEntity>>?> = _openList.asStateFlow()
    fun openPlaylist(p: com.castrolabs.kbplaybook.core.database.PlaylistWithCount) { viewModelScope.launch { _openList.value = p to graph.playlists.books(p.id) } }
    fun closePlaylist() { _openList.value = null }
    private fun refreshOpen() { _openList.value?.first?.let { openPlaylist(it) } }
    fun playPlaylist(start: Int = 0) {
        val (p, books) = _openList.value ?: return
        graph.playback.playQueue(p.name, books.map { it.id }, start)
    }
    fun removeFromPlaylist(bookId: String) { val p = _openList.value?.first ?: return; viewModelScope.launch { graph.playlists.remove(p.id, bookId); refreshOpen() } }
    fun moveInPlaylist(index: Int, delta: Int) {
        val (p, books) = _openList.value ?: return
        val j = index + delta
        if (j !in books.indices) return
        val ids = books.map { it.id }.toMutableList().also { java.util.Collections.swap(it, index, j) }
        viewModelScope.launch { graph.playlists.reorder(p.id, ids); refreshOpen() }
    }
    fun renamePlaylist(name: String) { val p = _openList.value?.first ?: return; viewModelScope.launch { graph.playlists.rename(p.id, name); _openList.value = _openList.value?.let { it.first.copy(name = name.trim()) to it.second } } }
    fun deletePlaylist() { val p = _openList.value?.first ?: return; viewModelScope.launch { graph.playlists.delete(p.id); _openList.value = null } }
    fun createPlaylist(name: String) { viewModelScope.launch { graph.playlists.createManual(name) } }
    private val _favorites = MutableStateFlow<List<BookEntity>>(emptyList())
    val favorites: StateFlow<List<BookEntity>> = _favorites.asStateFlow()
    private val _finished = MutableStateFlow<List<BookEntity>>(emptyList())
    val finished: StateFlow<List<BookEntity>> = _finished.asStateFlow()
    private val _recommended = MutableStateFlow<List<BookEntity>>(emptyList())
    /** Recomendaciones solo a partir de tu propia biblioteca: pendientes del mismo autor o género que lo que escuchás. */
    val recommended: StateFlow<List<BookEntity>> = _recommended.asStateFlow()

    init {
        viewModelScope.launch {
            graph.library.observeStats().collect { refresh() }
        }
    }

    private suspend fun refresh() {
        _favorites.value = dao.query(LibraryQuery(favoritesOnly = true, sort = SortField.LAST_PLAYED).toSql()).take(12)
        _finished.value = dao.query(LibraryQuery(states = setOf(ReadingState.FINISHED), sort = SortField.LAST_PLAYED).toSql()).take(12)
        val recentlyPlayed = dao.query(LibraryQuery(states = setOf(ReadingState.LISTENING, ReadingState.FINISHED), sort = SortField.LAST_PLAYED).toSql()).take(10)
        val authors = recentlyPlayed.flatMap { it.authors.split('\u001F') }.filter { it.isNotBlank() }.toSet()
        val genres = recentlyPlayed.mapNotNull { it.genre }.toSet()
        val pending = dao.query(LibraryQuery(states = setOf(ReadingState.PENDING), sort = SortField.ADDED).toSql())
        _recommended.value = pending
            .map { b -> b to (if (b.authors.split('\u001F').any { it in authors }) 2 else 0) + (if (b.genre != null && b.genre in genres) 1 else 0) }
            .filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }.take(10)
    }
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

data class VoiceLabUi(
    val source: VoiceSource = VoiceSource.NEURAL,
    val packStatus: Map<String, PackStatus> = emptyMap(),
    val selectedNeural: String? = null,
    val systemReady: Boolean = false,
    val systemError: String? = null,
    val systemEngines: List<InstalledTtsEngine> = emptyList(),
    val selectedSystemEngine: String? = null,
    val systemVoices: List<VoiceDescriptor> = emptyList(),
    val selectedSystemVoice: String? = null,
    val pitch: Float = 1f,
    val showAllLanguages: Boolean = false,
    val previewing: String? = null,
    val lowPowerVoice: String? = null,
)

/** KB Voice Lab: catálogo, descargas, voz global, voz del sistema, vista previa. */
class VoiceLabViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = (app as KbApp).graph
    private val vs = graph.voiceSettings
    private val _ui = MutableStateFlow(VoiceLabUi(source = vs.source, selectedNeural = vs.neuralVoiceId, pitch = vs.pitch, lowPowerVoice = vs.lowPowerVoiceId))
    val ui: StateFlow<VoiceLabUi> = _ui.asStateFlow()
    private val downloads = mutableMapOf<String, Job>()
    private val cancelled = mutableSetOf<String>()
    private var system: AndroidSystemTtsEngine? = null
    val now = graph.playback.now

    init {
        refreshPacks()
        connectSystem(vs.systemEngine)
    }

    fun refreshPacks() {
        viewModelScope.launch {
            val st = withContext(Dispatchers.IO) {
                VoiceCatalog.packs.associate { p ->
                    p.id to when {
                        graph.voiceInstaller.isInstalled(p) -> PackStatus.Installed
                        graph.voiceInstaller.partialBytes(p) > 0 -> PackStatus.Paused(graph.voiceInstaller.partialBytes(p))
                        else -> PackStatus.NotInstalled
                    }
                }
            }
            _ui.update { u -> u.copy(packStatus = st.mapValues { (id, s) -> if (id in downloads) u.packStatus[id] ?: s else s }) }
        }
    }

    fun setSource(s: VoiceSource) { vs.source = s; _ui.update { it.copy(source = s) } }

    fun download(pack: VoicePack) {
        if (downloads.containsKey(pack.id)) return
        cancelled -= pack.id
        _ui.update { it.copy(packStatus = it.packStatus + (pack.id to PackStatus.Downloading(graph.voiceInstaller.partialBytes(pack), pack.sizeBytes))) }
        downloads[pack.id] = viewModelScope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    graph.voiceInstaller.install(pack, onProgress = { p ->
                        val st = when (p) {
                            is InstallProgress.Downloading -> PackStatus.Downloading(p.bytes, p.total)
                            InstallProgress.Verifying, is InstallProgress.Extracting -> PackStatus.Installing
                            is InstallProgress.Installed -> PackStatus.Installed
                        }
                        _ui.update { it.copy(packStatus = it.packStatus + (pack.id to st)) }
                    }, isCancelled = { pack.id in cancelled })
                }
            }
            downloads.remove(pack.id)
            r.onFailure { e ->
                val st = if (pack.id in cancelled) PackStatus.Paused(graph.voiceInstaller.partialBytes(pack)) else PackStatus.Failed(e.message ?: "error")
                _ui.update { it.copy(packStatus = it.packStatus + (pack.id to st)) }
            }.onSuccess {
                val installedSelected = _ui.value.selectedNeural?.let(VoiceCatalog::voice)?.let { v -> VoiceCatalog.pack(v.packId)?.let(graph.voiceInstaller::isInstalled) } == true
                if (!installedSelected) VoiceCatalog.voices.firstOrNull { it.packId == pack.id }?.let(::selectNeural)
            }
        }
    }

    fun cancel(pack: VoicePack) { cancelled += pack.id }

    fun delete(pack: VoicePack) {
        viewModelScope.launch {
            graph.neural.shutdown()
            withContext(Dispatchers.IO) { graph.voiceInstaller.uninstall(pack) }
            refreshPacks()
        }
    }

    fun selectNeural(v: NeuralVoice) {
        val pack = VoiceCatalog.pack(v.packId) ?: return
        if (!graph.voiceInstaller.isInstalled(pack)) return
        vs.neuralVoiceId = v.id; vs.source = VoiceSource.NEURAL
        _ui.update { it.copy(selectedNeural = v.id, source = VoiceSource.NEURAL) }
    }

    /** Vista previa con un texto de prueba y la voz indicada (sin cambiar la voz global). */
    fun preview(v: NeuralVoice, text: String) {
        _ui.update { it.copy(previewing = v.id) }
        graph.playback.playText(text, v.id)
    }

    fun previewSystem(text: String) { vs.source = VoiceSource.SYSTEM; graph.playback.playText(text, null) }

    fun stopPreview() { graph.playback.stop(); _ui.update { it.copy(previewing = null) } }

    // ---------- Eficiencia de voces (Fase 9.1) ----------
    val bench = graph.voiceBench.results
    val ratings = graph.voiceBench.ratings
    val benchState get() = graph.benchmark.state
    val thermal = graph.thermal.level
    val telemetry = graph.inference.telemetry
    private var benchJob: Job? = null
    @Volatile private var benchCancelled = false

    /** Prueba local voluntaria: detiene la reproducción y mide las voces instaladas con el mismo texto. */
    fun runBenchmark(includeSystem: Boolean) {
        if (benchJob?.isActive == true) return
        graph.playback.stop()
        benchCancelled = false
        val ids = graph.benchmark.installedVoices().map { it.id }
        benchJob = viewModelScope.launch { graph.benchmark.run(ids, graph.voiceBench, includeSystem) { benchCancelled } }
    }

    fun cancelBenchmark() { benchCancelled = true }
    fun rate(voiceId: String, stars: Int?) = graph.voiceBench.rate(voiceId, stars)
    fun lowPowerVoice(): String? = vs.lowPowerVoiceId
    fun setLowPower(voiceId: String?) { vs.lowPowerVoiceId = voiceId; _ui.update { it.copy(lowPowerVoice = voiceId) } }

    fun selectSystemEngine(pkg: String) { vs.systemEngine = pkg; connectSystem(pkg) }

    private fun connectSystem(pkg: String?) {
        system?.shutdown()
        val engine = AndroidSystemTtsEngine(getApplication(), pkg)
        system = engine
        viewModelScope.launch {
            val r = engine.initialize()
            if (r.isFailure) { _ui.update { it.copy(systemReady = false, systemError = r.exceptionOrNull()?.message) }; return@launch }
            val voices = engine.voices()
            _ui.update {
                it.copy(
                    systemReady = true, systemEngines = engine.installedEngines(), selectedSystemEngine = pkg ?: engine.installedEngines().firstOrNull()?.packageName,
                    systemVoices = voices, selectedSystemVoice = vs.systemVoiceId ?: voices.firstOrNull { v -> !v.requiresNetwork && v.languageTag.startsWith("es") }?.id,
                )
            }
        }
    }

    fun selectSystemVoice(v: VoiceDescriptor) { vs.systemVoiceId = v.id; vs.source = VoiceSource.SYSTEM; _ui.update { it.copy(selectedSystemVoice = v.id, source = VoiceSource.SYSTEM) } }
    fun setPitch(p: Float) { vs.pitch = p; _ui.update { it.copy(pitch = p) } }
    fun setShowAll(b: Boolean) = _ui.update { it.copy(showAllLanguages = b) }

    override fun onCleared() { system?.shutdown() }
}

/** Ajustes. */
class SettingsViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = (app as KbApp).graph
    val settings: StateFlow<Settings> = graph.settings.state
    private val _cacheBytes = MutableStateFlow(0L)
    val cacheBytes: StateFlow<Long> = _cacheBytes.asStateFlow()
    val coverAuto = MutableStateFlow(graph.coverSettings.autoOnImport)
    val coverWifiOnly = MutableStateFlow(graph.coverSettings.batchWifiOnly)
    val performance: StateFlow<com.castrolabs.kbplaybook.settings.PerformancePlan> = graph.performance

    init { refreshCache() }

    // ---- Respaldos ----
    sealed interface BackupUi {
        data object Idle : BackupUi
        data class Working(val done: Int, val total: Int) : BackupUi
        data class Created(val bytes: Long) : BackupUi
        data class NeedsPassword(val uri: android.net.Uri, val wrong: Boolean) : BackupUi
        data class Review(val uri: android.net.Uri, val password: CharArray?, val info: com.castrolabs.kbplaybook.extras.BackupInfo) : BackupUi
        data class Restored(val r: com.castrolabs.kbplaybook.extras.RestoreResult) : BackupUi
        data class Failed(val message: String) : BackupUi
    }
    private val _backup = MutableStateFlow<BackupUi>(BackupUi.Idle)
    val backup: StateFlow<BackupUi> = _backup.asStateFlow()
    fun dismissBackup() { _backup.value = BackupUi.Idle }

    fun createBackup(target: android.net.Uri, includeFiles: Boolean, password: CharArray?) {
        _backup.value = BackupUi.Working(0, 0)
        viewModelScope.launch {
            runCatching { graph.backups.export(target, includeFiles, password) { d, t -> _backup.value = BackupUi.Working(d, t) } }
                .onSuccess { _backup.value = BackupUi.Created(it) }
                .onFailure { _backup.value = BackupUi.Failed(it.message ?: it.javaClass.simpleName) }
            password?.fill(' ')
        }
    }

    fun openBackup(uri: android.net.Uri, password: CharArray? = null) {
        _backup.value = BackupUi.Working(0, 0)
        viewModelScope.launch {
            runCatching { graph.backups.inspect(uri, password) }
                .onSuccess { _backup.value = BackupUi.Review(uri, password, it) }
                .onFailure { e ->
                    _backup.value = when (e) {
                        is com.castrolabs.kbplaybook.extras.BackupManager.PasswordRequiredException -> BackupUi.NeedsPassword(uri, false)
                        is com.castrolabs.kbplaybook.extras.BackupCrypto.WrongPasswordException -> BackupUi.NeedsPassword(uri, true)
                        else -> BackupUi.Failed(e.message ?: e.javaClass.simpleName)
                    }
                }
        }
    }

    fun restore(parts: Set<com.castrolabs.kbplaybook.extras.BackupPart>) {
        val r = _backup.value as? BackupUi.Review ?: return
        _backup.value = BackupUi.Working(0, 0)
        viewModelScope.launch {
            runCatching { graph.backups.restore(r.uri, r.password, parts) }
                .onSuccess {
                    if (it.settingsRestored) graph.settings.reload()
                    graph.library.syncFromStore()
                    _backup.value = BackupUi.Restored(it)
                }
                .onFailure { _backup.value = BackupUi.Failed(it.message ?: it.javaClass.simpleName) }
            r.password?.fill(' ')
        }
    }

    fun update(f: (Settings) -> Settings) {
        graph.settings.update(f)
        graph.audioCache.maxBytes = graph.settings.value.cacheLimitMb * 1024L * 1024L
    }

    fun refreshCache() { viewModelScope.launch { _cacheBytes.value = withContext(Dispatchers.IO) { graph.audioCache.sizeBytes() } } }

    fun clearCache() {
        graph.playback.stop()
        viewModelScope.launch { withContext(Dispatchers.IO) { graph.audioCache.clearAll() }; refreshCache() }
    }

    fun setCoverAuto(v: Boolean) { graph.coverSettings.autoOnImport = v; graph.coverSettings.consentAsked = true; coverAuto.value = v }
    fun setCoverWifiOnly(v: Boolean) { graph.coverSettings.batchWifiOnly = v; coverWifiOnly.value = v }
}

