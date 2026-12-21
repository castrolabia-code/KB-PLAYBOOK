package com.castrolabs.kbplaybook.narration

import com.castrolabs.kbplaybook.R
import android.content.Context
import com.castrolabs.kbplaybook.AppGraph
import com.castrolabs.kbplaybook.core.audio.PcmRingBuffer
import com.castrolabs.kbplaybook.core.database.BookEntity
import com.castrolabs.kbplaybook.core.database.BookmarkEntity
import com.castrolabs.kbplaybook.core.model.TextPosition
import com.castrolabs.kbplaybook.engine.text.NarrationPlanner
import com.castrolabs.kbplaybook.engine.text.PreparedSegment
import com.castrolabs.kbplaybook.engine.tts.AndroidSystemTtsEngine
import com.castrolabs.kbplaybook.engine.tts.SynthesisParams
import com.castrolabs.kbplaybook.engine.voicepack.VoiceCatalog
import com.castrolabs.kbplaybook.library.AudioChapterRef
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Temporizador de descanso. */
sealed interface SleepTimer {
    data object Off : SleepTimer
    data class Minutes(val endsAtMs: Long, val totalMin: Int) : SleepTimer
    data object EndOfChapter : SleepTimer
}

/** Lo que muestran el reproductor y el mini reproductor. */
data class NowPlaying(
    val book: BookEntity? = null,
    val isAudioBook: Boolean = false,
    val chapterTitles: List<String> = emptyList(),
    val currentChapter: Int = 0,
    val segments: List<PreparedSegment> = emptyList(),
    val narration: NarrationState = NarrationState(),
    /** Nombre de la voz (narración sintetizada) o "Audiolibro". */
    val narrator: String = "",
    val elapsedMs: Long = 0,
    val totalMs: Long = 0,
    /** true si los tiempos son estimados (voz sintetizada); false si son reales (audiolibro). */
    val estimated: Boolean = true,
    val chapterElapsedMs: Long = 0,
    val chapterTotalMs: Long = 0,
    val sleep: SleepTimer = SleepTimer.Off,
    val sleepRemainingMs: Long = 0,
    /** Tiempo desde la última escucha del libro al abrirlo (para ofrecer un resumen al retomar). */
    val resumeGapMs: Long = 0,
) {
    val active: Boolean get() = book != null
}

/**
 * Dueño único de la reproducción en toda la app (el mini reproductor sigue sonando al cambiar de pantalla).
 * Elige la vía según el libro: voz sintetizada ([NarrationController]) o audiolibro ([AudioBookController]).
 * La fase 5 lo envolverá en un servicio multimedia para la pantalla apagada y los controles del sistema.
 */
class PlaybackManager(private val context: Context, private val graph: AppGraph, private val scope: CoroutineScope) {
    val pcm = PcmRingBuffer(4096)
    private val tap = AudioTap(pcm)
    private val planner = NarrationPlanner()

    /**
     * Único reproductor de la app (lo comparte la sesión multimedia):
     * - Foco de audio para contenido hablado: pausa en llamadas y ante indicaciones del GPS y reanuda después.
     * - Pausa al desconectar auriculares o Bluetooth ("becoming noisy").
     * - Bloqueo de activación local para seguir con la pantalla apagada.
     */
    val player: androidx.media3.exoplayer.ExoPlayer = tap.newPlayer(context).apply {
        setAudioAttributes(
            androidx.media3.common.AudioAttributes.Builder()
                .setUsage(androidx.media3.common.C.USAGE_MEDIA)
                .setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_SPEECH)
                .build(),
            /* handleAudioFocus = */ true,
        )
        setHandleAudioBecomingNoisy(true)
        setWakeMode(androidx.media3.common.C.WAKE_MODE_LOCAL)
    }
    val narration = NarrationController(context, scope, graph.audioCache, graph.positions, tap, player, graph.inference)
    val audio = AudioBookController(context, scope, tap, player)

    init {
        // Perfil de rendimiento: cuánto audio se prepara por delante (ahorro: menos; alta calidad: más margen).
        scope.launch { graph.performance.collect { narration.targetAheadMs = it.bufferAheadMs } }
    }
    private var systemEngine: AndroidSystemTtsEngine? = null

    private val _now = MutableStateFlow(NowPlaying())
    val now: StateFlow<NowPlaying> = _now.asStateFlow()

    /** Estadísticas de escucha (tiempo real sonando, por libro y día). */
    @Suppress("unused") private val tracker = ListeningTracker(player, graph.database.extras(), scope) { _now.value }

    /** Sonido ambiental de fondo, con volumen propio; sigue a los ajustes. */
    @Suppress("unused") private val ambient = AmbientPlayer(player).also { amb ->
        scope.launch {
            graph.settings.state.collect { s ->
                val kind = s.ambient.takeIf { it.isNotEmpty() }?.let { n -> runCatching { com.castrolabs.kbplaybook.core.audio.AmbientKind.valueOf(n) }.getOrNull() }
                amb.set(kind, s.ambientVolume)
            }
        }
    }

    private var audioChapters: List<AudioChapterRef> = emptyList()
    private var chapterCharStarts: List<Int> = emptyList()
    private var sleepJob: Job? = null
    private var ticker: Job? = null
    /** Despierta al ticker en pausa (salto, cambio de segmento) para refrescar los tiempos una vez. */
    private val tickNow = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)
    /** Sumas acumuladas de caracteres por segmento (índice global y dentro de cada capítulo), para no recorrer el libro cada segundo. */
    private var prefixSegments: List<PreparedSegment> = emptyList()
    private var prefixChars = LongArray(0)
    private var chapterBounds: Map<Int, IntRange> = emptyMap()

    private fun ensurePrefix(segs: List<PreparedSegment>) {
        if (segs === prefixSegments) return
        prefixSegments = segs
        prefixChars = LongArray(segs.size + 1).also { a -> segs.forEachIndexed { i, sg -> a[i + 1] = a[i] + sg.text.length } }
        val bounds = HashMap<Int, IntRange>()
        var start = 0
        for (i in 1..segs.size) {
            if (i == segs.size || segs[i].position.chapterIndex != segs[start].position.chapterIndex) {
                bounds[segs[start].position.chapterIndex] = start until i
                start = i
            }
        }
        chapterBounds = bounds
    }

    /** Metadatos para la notificación, la pantalla bloqueada, Bluetooth y el auto. */
    private fun metadata(chapter: Int): androidx.media3.common.MediaMetadata {
        val n = _now.value
        val b = n.book
        return androidx.media3.common.MediaMetadata.Builder()
            .setTitle(n.chapterTitles.getOrNull(chapter) ?: b?.title)
            .setAlbumTitle(b?.title)
            .setArtist(b?.authors?.split('\u001F')?.filter { it.isNotBlank() }?.joinToString(", "))
            .setArtworkUri(b?.coverPath?.let { android.net.Uri.fromFile(java.io.File(it)) })
            .setTrackNumber(chapter + 1)
            .setIsPlayable(true)
            .setMediaType(androidx.media3.common.MediaMetadata.MEDIA_TYPE_AUDIO_BOOK_CHAPTER)
            .build()
    }

    init {
        narration.itemMetadata = { seg -> metadata(seg.position.chapterIndex) }
        audio.itemMetadata = { file -> metadata(audioChapters.indexOfFirst { it.fileIndex == file }.coerceAtLeast(0)) }
        narration.onPositionSaved = { bookId, pos, index, total ->
            if (bookId != SAMPLE_ID) scope.launch {
                graph.library.saveProgress(bookId, pos.chapterIndex, pos.segmentIndex, if (total <= 1) 1f else index.toFloat() / (total - 1))
            }
        }
        audio.onPositionSaved = { bookId, chapter, file, ms, progress ->
            scope.launch { graph.library.saveAudioProgress(bookId, chapter, file, ms, progress) }
        }
        scope.launch {
            // Fin de libro dentro de una lista → siguiente libro.
            var wasFinished = false
            now.collect { n ->
                val fin = n.active && n.narration.finished
                if (fin && !wasFinished && _queue.value?.let { q -> q.bookIds.getOrNull(q.index) == n.book?.id } == true) advanceQueue()
                wasFinished = fin
            }
        }
        scope.launch {
            combine(narration.state, audio.state) { n, a -> if (_now.value.isAudioBook) a else n }.collect { st ->
                val before = _now.value.narration
                _now.update { it.copy(narration = st) }
                if (before.playing != st.playing || before.currentIndex != st.currentIndex) tickNow.trySend(Unit)
            }
        }
    }

    /** Activa la captura de PCM solo mientras un visualizador está en pantalla (ahorro de batería). */
    fun setVisualizerActive(active: Boolean) {
        tap.enabled = active
        if (!active) pcm.clear()
    }

    // ---------- Listas: al terminar un libro sigue el siguiente ----------
    data class PlayQueue(val name: String, val bookIds: List<String>, val index: Int)
    private val _queue = MutableStateFlow<PlayQueue?>(null)
    val queue: StateFlow<PlayQueue?> = _queue.asStateFlow()

    fun playQueue(name: String, bookIds: List<String>, start: Int = 0) {
        if (bookIds.isEmpty()) return
        val i = start.coerceIn(0, bookIds.size - 1)
        _queue.value = PlayQueue(name, bookIds, i)
        play(bookIds[i], fromQueue = true)
    }

    private fun advanceQueue() {
        val q = _queue.value ?: return
        val next = q.index + 1
        if (next >= q.bookIds.size) { _queue.value = null; return }
        _queue.value = q.copy(index = next)
        play(q.bookIds[next], fromQueue = true)
    }

    /** Reproduce un libro de la biblioteca; con [chapter] empieza ese capítulo, si no retoma donde quedó. */
    fun play(bookId: String, chapter: Int? = null, fromQueue: Boolean = false, segment: Int? = null) {
        if (!fromQueue) _queue.value = null
        scope.launch {
            val found = graph.library.book(bookId) ?: return@launch
            // En una lista, un libro ya terminado vuelve a empezar en lugar de terminar al instante.
            val book = if (fromQueue && chapter == null && (found.progress >= 0.995f || found.readingState == com.castrolabs.kbplaybook.core.database.ReadingState.FINISHED))
                found.copy(posChapter = 0, posSegment = 0, posOffsetMs = 0, progress = 0f) else found
            val restart = book !== found
            val s = graph.settings.value
            if (book.format == "MP3" || book.format == "M4B") {
                val stored = withContext(Dispatchers.IO) { graph.library.stored(bookId) } ?: return@launch
                val titles = withContext(Dispatchers.IO) { graph.books.chapters(bookId).map { it.title } }
                audioChapters = stored.audioChapters.mapIndexed { i, c -> c.copy(title = titles.getOrElse(i) { context.getString(R.string.player_bookmark_chapter, i + 1) }) }
                narration.stop()
                _now.value = NowPlaying(book = book, isAudioBook = true, chapterTitles = audioChapters.map { it.title }, narrator = "", estimated = false, totalMs = stored.durationMs ?: 0)
                audio.setPlaybackSpeed(s.playbackSpeed)
                audio.start(bookId, stored.sources, audioChapters, book.posSegment, book.posOffsetMs, s.resumeRewindSeconds * 1000L, chapter ?: if (restart) 0 else null)
            } else {
                val chapters = withContext(Dispatchers.IO) { graph.library.chapters(bookId) }
                val plan = withContext(Dispatchers.Default) { planner.prepare(chapters).flatMap { it.segments } }
                chapterCharStarts = run {
                    var acc = 0
                    chapters.map { c -> acc.also { acc += c.text.length } }
                }
                audio.stop()
                _now.value = NowPlaying(
                    book = book, isAudioBook = false, chapterTitles = chapters.map { it.title }, segments = plan,
                    narrator = voiceLabel(book), estimated = true, totalMs = estimateMs(book.totalChars),
                    resumeGapMs = found.lastPlayedAt?.let { System.currentTimeMillis() - it }?.takeIf { found.progress > 0f } ?: 0L,
                )
                startNarration(bookId, book.textVersion, plan, book.voiceId, (chapter ?: if (restart) 0 else null)?.let { c ->
                    // Desde el lector: la oración exacta; si no, el principio del capítulo.
                    (segment?.let { sg -> plan.firstOrNull { it.position.chapterIndex == c && it.position.segmentIndex == sg } } ?: plan.firstOrNull { it.position.chapterIndex == c })?.position
                })
            }
            startTicker()
        }
    }

    /** Narra el resumen y, al terminar, vuelve al libro donde estaba (la posición está guardada). */
    fun playRecapThenResume(text: String, bookId: String, voice: String?) {
        playText(text, voice)
        scope.launch {
            now.first { it.book == null && (it.narration.finished || it.narration.error != null) }
            if (_now.value.book == null) play(bookId)
        }
    }

    /** Narra un texto suelto (laboratorio de voces). */
    fun playText(text: String, voiceOverride: String? = null) {
        val plan = planner.prepare(listOf(com.castrolabs.kbplaybook.engine.text.RawChapter("Prueba", text))).flatMap { it.segments }
        audio.stop()
        _now.value = NowPlaying(book = null, segments = plan, narrator = voiceOverride ?: "")
        startNarration(SAMPLE_ID, com.castrolabs.kbplaybook.engine.cache.AudioCacheKey.textHash(text), plan, voiceOverride, null)
    }

    private fun startNarration(bookId: String, textVersion: String, plan: List<PreparedSegment>, bookVoice: String?, startAt: TextPosition?) {
        val s = graph.settings.value
        val synth = synthesizerFor(bookVoice) ?: run {
            _now.update { it.copy(narration = it.narration.copy(error = NO_VOICE)) }
            return
        }
        narration.setPlaybackSpeed(s.playbackSpeed)
        narration.start(
            bookId, textVersion, plan, synth,
            SynthesisParams(pitch = if (graph.voiceSettings.source == VoiceSource.SYSTEM) graph.voiceSettings.pitch else 1f),
            s.paragraphPauseMs, s.resumeRewindSeconds * 1000L, startAt,
        )
    }

    private fun synthesizerFor(bookVoice: String?): SegmentSynthesizer? {
        val vs = graph.voiceSettings
        val neuralId = bookVoice ?: vs.neuralVoiceId
        if (vs.source == VoiceSource.NEURAL || bookVoice != null) {
            val v = neuralId?.let(VoiceCatalog::voice) ?: return null
            val pack = VoiceCatalog.pack(v.packId) ?: return null
            if (!graph.voiceInstaller.isInstalled(pack)) return null
            return graph.neuralSynth(v)
        }
        val engine = systemEngine ?: AndroidSystemTtsEngine(context, vs.systemEngine).also { systemEngine = it }
        return graph.pronounce(SystemSynthesizer(engine, vs.systemVoiceId ?: "default", vs.pitch).also { scope.launch { engine.initialize() } })
    }

    private fun voiceLabel(book: BookEntity): String {
        val id = book.voiceId ?: graph.voiceSettings.neuralVoiceId
        return if (graph.voiceSettings.source == VoiceSource.SYSTEM && book.voiceId == null) context.getString(R.string.lab_source_system)
        else id?.let(VoiceCatalog::voice)?.let { "${it.displayName} · ${it.accentLabel}" } ?: ""
    }

    private fun estimateMs(chars: Int): Long = (chars / com.castrolabs.kbplaybook.library.LibraryRepository.CHARS_PER_SECOND * 1000).toLong()

    /**
     * Actualiza tiempos (transcurrido, total, capítulo) una vez por segundo mientras suena. En pausa no
     * despierta cada segundo: espera un cambio (reanudar, saltar, cambiar de segmento).
     */
    private fun startTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                val n = _now.value
                if (n.isAudioBook) {
                    val (file, ms) = audio.position()
                    val chapter = n.narration.currentIndex.coerceAtLeast(0)
                    val start = audioChapters.getOrNull(chapter)
                    val next = audioChapters.getOrNull(chapter + 1)
                    val chapterStart = if (start != null && start.fileIndex == file) start.startMs else 0
                    val chapterEnd = if (next != null && next.fileIndex == file) next.startMs else audio.currentFileDuration()
                    val elapsed = if (audioChapters.map { it.fileIndex }.distinct().size == 1) ms else elapsedAcrossFiles(file, ms)
                    _now.update { it.copy(currentChapter = chapter, elapsedMs = elapsed, chapterElapsedMs = ms - chapterStart, chapterTotalMs = (chapterEnd - chapterStart).coerceAtLeast(0)) }
                } else if (n.segments.isNotEmpty()) {
                    ensurePrefix(n.segments)
                    val idx = n.narration.currentIndex.coerceIn(0, n.segments.lastIndex)
                    val chapter = n.segments[idx].position.chapterIndex
                    val range = chapterBounds[chapter] ?: (idx..idx)
                    val inSegment = narration.positionInSegmentMs()
                    _now.update {
                        it.copy(
                            currentChapter = chapter,
                            elapsedMs = estimateMs(prefixChars[idx].toInt()) + inSegment,
                            totalMs = estimateMs(prefixChars[n.segments.size].toInt()),
                            chapterElapsedMs = estimateMs((prefixChars[idx] - prefixChars[range.first]).toInt()) + inSegment,
                            chapterTotalMs = estimateMs((prefixChars[range.last + 1] - prefixChars[range.first]).toInt()),
                        )
                    }
                }
                if (player.isPlaying) delay(1_000) else tickNow.receive()
            }
        }
    }

    private var fileDurations = mutableMapOf<Int, Long>()
    private fun elapsedAcrossFiles(file: Int, ms: Long): Long {
        fileDurations[file] = audio.currentFileDuration()
        val durations = audioDurations()
        return (0 until file).sumOf { durations.getOrNull(it) ?: 0 } + ms
    }

    // ---------- Controles ----------
    fun togglePlayPause() {
        val n = _now.value
        if (!n.active && n.segments.isEmpty()) return
        if (n.isAudioBook) audio.togglePlayPause() else narration.togglePlayPause()
    }

    /** Pausa lo que esté sonando (libro o audiolibro), si suena algo. */
    fun pauseIfPlaying() {
        val n = _now.value
        val playing = if (n.isAudioBook) audio.state.value.playing else n.narration.playing
        if (playing) togglePlayPause()
    }

    /** Reanuda; si no hay sesión cargada (p. ej. tras reiniciar el teléfono), retoma el último libro escuchado. */
    fun resumeOrToggle() {
        val n = _now.value
        if (n.active || n.segments.isNotEmpty()) { togglePlayPause(); return }
        scope.launch {
            val last = graph.database.library().query(
                com.castrolabs.kbplaybook.core.database.LibraryQuery(states = setOf(com.castrolabs.kbplaybook.core.database.ReadingState.LISTENING),
                    sort = com.castrolabs.kbplaybook.core.database.SortField.LAST_PLAYED).toSql(),
            ).firstOrNull() ?: return@launch
            play(last.id)
        }
    }

    // ---------- Modo Caminata: reanudar al reconectar auriculares ----------
    private val audioManager = context.getSystemService(android.media.AudioManager::class.java)
    /** Se marca cuando la pausa vino de una desconexión de auriculares (no del usuario). */
    @Volatile private var pausedByDisconnect = false
    private val deviceCallback = object : android.media.AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out android.media.AudioDeviceInfo>) {
            val headset = added.any { it.isSink && it.type in HEADSET_TYPES }
            val s = graph.settings.value
            if (headset && pausedByDisconnect && s.walkAutoResume && s.listeningMode == com.castrolabs.kbplaybook.settings.ListeningMode.WALK) {
                pausedByDisconnect = false
                if (!player.isPlaying) togglePlayPause()
            }
        }

        override fun onAudioDevicesRemoved(removed: Array<out android.media.AudioDeviceInfo>) {
            // ExoPlayer ya pausa por "becoming noisy"; recordamos el motivo para la reanudación.
            if (removed.any { it.isSink && it.type in HEADSET_TYPES } && _now.value.active) pausedByDisconnect = true
        }
    }

    init {
        audioManager?.registerAudioDeviceCallback(deviceCallback, android.os.Handler(android.os.Looper.getMainLooper()))
    }

    // ---------- Modo Estudio: repetir el fragmento actual ----------
    private val _repeatSegment = MutableStateFlow(false)
    val repeatSegment: StateFlow<Boolean> = _repeatSegment.asStateFlow()

    fun setRepeatSegment(on: Boolean) {
        _repeatSegment.value = on
        player.repeatMode = if (on) androidx.media3.common.Player.REPEAT_MODE_ONE else androidx.media3.common.Player.REPEAT_MODE_OFF
    }

    /** Salta a un fragmento concreto (Estudio: tocar un párrafo del texto). */
    fun goToSegment(index: Int) {
        val n = _now.value
        val book = n.book ?: return
        val seg = n.segments.getOrNull(index) ?: return
        if (n.isAudioBook) return
        startNarration(book.id, book.textVersion, n.segments, book.voiceId, seg.position)
    }

    /**
     * Barra de desplazamiento: salta a la fracción [f] (0..1) del libro completo.
     * Narración: al fragmento que contiene esa fracción del texto. Audiolibro: al archivo y milisegundo equivalentes.
     */
    fun seekToFraction(f: Float) {
        val n = _now.value
        if (n.isAudioBook) {
            val (file, ms) = SeekMath.locate(f, audioDurations(), n.totalMs)
            audio.seekTo(file, ms)
            _now.update { it.copy(elapsedMs = (f.coerceIn(0f, 1f) * it.totalMs).toLong()) }
        } else if (n.segments.isNotEmpty()) {
            goToSegment(SeekMath.segmentAt(f, n.segments.map { it.text.length }))
        }
    }

    /** Capítulo que se escucharía en la fracción [f] (vista previa mientras se arrastra la barra). */
    fun chapterAtFraction(f: Float): Int {
        val n = _now.value
        return if (n.isAudioBook) {
            val (file, ms) = SeekMath.locate(f, audioDurations(), n.totalMs)
            audio.chapterFor(file, ms)
        } else {
            n.segments.getOrNull(SeekMath.segmentAt(f, n.segments.map { it.text.length }))?.position?.chapterIndex ?: n.currentChapter
        }
    }

    private fun audioDurations(): List<Long?> {
        val known = audio.fileDurations()
        known.forEachIndexed { i, d -> if (d != null) fileDurations[i] = d }
        return known.indices.map { i -> known[i] ?: fileDurations[i] }
    }

    /** Estado interno legible para diagnóstico (pruebas y, más adelante, la pantalla de diagnóstico). Llamar en el hilo principal. */
    fun diagnostics(): String {
        val n = _now.value
        val states = mapOf(1 to "IDLE", 2 to "BUFFERING", 3 to "READY", 4 to "ENDED")
        return "libro=${n.book?.title} audiolibro=${n.isAudioBook} segmentos=${n.segments.size} narracion=${n.narration} " +
            "estado=${states[player.playbackState]} playWhenReady=${player.playWhenReady} supresion=${player.playbackSuppressionReason} " +
            "isPlaying=${player.isPlaying} items=${player.mediaItemCount} error=${player.playerError?.errorCodeName} voz=${graph.voiceSettings.source}"
    }

    fun rewindMs() = graph.settings.value.rewindSeconds * 1000L
    fun forwardMs() = graph.settings.value.forwardSeconds * 1000L

    fun skipBack() = seekBy(-graph.settings.value.rewindSeconds * 1000L)
    fun skipForward() = seekBy(graph.settings.value.forwardSeconds * 1000L)

    fun seekBy(ms: Long) {
        if (_now.value.isAudioBook) audio.seekBy(ms) else narration.seekBy(ms)
        tickNow.trySend(Unit)
    }

    fun nextChapter() = jumpChapter(+1)
    fun previousChapter() = jumpChapter(-1)
    fun nextParagraph() { if (!_now.value.isAudioBook) narration.nextSegment() }
    fun previousParagraph() { if (!_now.value.isAudioBook) narration.previousSegment() }

    private fun jumpChapter(delta: Int) {
        val n = _now.value
        if (n.isAudioBook) { if (delta > 0) audio.nextChapter() else audio.previousChapter(); return }
        val book = n.book ?: return
        val target = (n.currentChapter + delta).coerceIn(0, (n.chapterTitles.size - 1).coerceAtLeast(0))
        play(book.id, target)
    }

    /**
     * Cambia el narrador del libro en curso a [voiceId] (solo cuando el usuario lo autoriza, p. ej. desde la sugerencia
     * de bajo consumo) y sigue desde la misma frase.
     */
    fun switchVoice(voiceId: String) {
        val n = _now.value
        val book = n.book ?: return
        if (n.isAudioBook) return
        val seg = n.segments.getOrNull(n.narration.currentIndex)
        scope.launch {
            graph.database.library().setVoice(listOf(book.id), voiceId)
            val updated = book.copy(voiceId = voiceId)
            _now.update { it.copy(book = updated, narrator = voiceLabel(updated)) }
            startNarration(book.id, book.textVersion, n.segments, voiceId, seg?.position)
        }
    }

    fun goToChapter(chapter: Int) { _now.value.book?.let { play(it.id, chapter) } }

    fun setSpeed(speed: Float) {
        graph.settings.update { it.copy(playbackSpeed = speed) }
        narration.setPlaybackSpeed(speed); audio.setPlaybackSpeed(speed)
    }

    fun stop() {
        narration.stop(); audio.stop(); ticker?.cancel(); cancelSleep()
        _now.value = NowPlaying()
    }

    // ---------- Marcadores ----------
    suspend fun addBookmark(label: String? = null): BookmarkEntity? {
        val n = _now.value
        val book = n.book ?: return null
        val bm = if (n.isAudioBook) {
            val (file, ms) = audio.position()
            BookmarkEntity(bookId = book.id, chapter = n.currentChapter, segment = file, charOffset = ms.toInt(), label = label,
                excerpt = n.chapterTitles.getOrNull(n.currentChapter), createdAt = System.currentTimeMillis())
        } else {
            val seg = n.segments.getOrNull(n.narration.currentIndex) ?: return null
            BookmarkEntity(bookId = book.id, chapter = seg.position.chapterIndex, segment = seg.position.segmentIndex, label = label,
                excerpt = seg.text.take(160), createdAt = System.currentTimeMillis())
        }
        return bm.copy(id = graph.database.library().insertBookmark(bm))
    }

    fun openBookmark(b: BookmarkEntity) {
        val n = _now.value
        if (n.book?.id != b.bookId) return
        if (n.isAudioBook) {
            scope.launch {
                val stored = withContext(Dispatchers.IO) { graph.library.stored(b.bookId) } ?: return@launch
                audio.start(b.bookId, stored.sources, audioChapters, b.segment, b.charOffset.toLong(), 0)
            }
        } else {
            val book = n.book
            startNarration(book.id, book.textVersion, n.segments, book.voiceId, TextPosition(b.chapter, b.segment))
        }
    }

    // ---------- Temporizador de descanso ----------
    fun setSleepMinutes(minutes: Int) {
        cancelSleep()
        val ends = System.currentTimeMillis() + minutes * 60_000L
        _now.update { it.copy(sleep = SleepTimer.Minutes(ends, minutes)) }
        sleepJob = scope.launch {
            while (isActive) {
                val left = ends - System.currentTimeMillis()
                _now.update { it.copy(sleepRemainingMs = left.coerceAtLeast(0)) }
                if (graph.settings.value.sleepFadeOut && left in 1..30_000) setVolume(left / 30_000f)
                if (left <= 0) { sleepNow(); break }
                delay(500)
            }
        }
    }

    fun setSleepEndOfChapter() {
        cancelSleep()
        val startChapter = _now.value.currentChapter
        _now.update { it.copy(sleep = SleepTimer.EndOfChapter) }
        sleepJob = scope.launch {
            now.collect { n -> if (n.currentChapter != startChapter && n.sleep == SleepTimer.EndOfChapter) { sleepNow(); this@launch.coroutineContext[Job]?.cancel() } }
        }
    }

    fun cancelSleep() {
        sleepJob?.cancel(); sleepJob = null
        setVolume(1f)
        _now.update { it.copy(sleep = SleepTimer.Off, sleepRemainingMs = 0) }
    }

    /** Al dormir: pausa, marcador automático y volumen restaurado para la próxima vez. */
    private suspend fun sleepNow() {
        if (_now.value.narration.playing) togglePlayPause()
        addBookmark(context.getString(R.string.player_sleep))
        setVolume(1f)
        _now.update { it.copy(sleep = SleepTimer.Off, sleepRemainingMs = 0) }
    }

    private fun setVolume(v: Float) { narration.setVolume(v); audio.setVolume(v) }

    companion object {
        private val HEADSET_TYPES = buildSet {
            add(android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET); add(android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES)
            add(android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP); add(android.media.AudioDeviceInfo.TYPE_USB_HEADSET)
            if (android.os.Build.VERSION.SDK_INT >= 31) add(android.media.AudioDeviceInfo.TYPE_BLE_HEADSET)
        }
        const val SAMPLE_ID = "muestra-laboratorio"
        const val NO_VOICE = "NO_VOICE"
    }
}
