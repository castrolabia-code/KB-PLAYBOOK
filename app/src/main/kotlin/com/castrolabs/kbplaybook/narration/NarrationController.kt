package com.castrolabs.kbplaybook.narration

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.castrolabs.kbplaybook.core.model.TextPosition
import com.castrolabs.kbplaybook.engine.cache.AudioSegmentCache
import com.castrolabs.kbplaybook.engine.text.PreparedSegment
import com.castrolabs.kbplaybook.engine.tts.SpeakRequest
import com.castrolabs.kbplaybook.engine.tts.SynthesisParams
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

/** Fuente de síntesis: produce el WAV de un segmento. */
interface SegmentSynthesizer {
    /** Identifica voz y motor en la clave de caché. */
    val voiceKey: String
    val modelVersion: String
    suspend fun synthesize(text: String, target: File, trailingSilenceMs: Int): Result<Long>
}

data class NarrationState(
    val playing: Boolean = false,
    val buffering: Boolean = false,
    /** Índice global del segmento en reproducción, o -1. */
    val currentIndex: Int = -1,
    /** Segmentos con audio listo, desde el inicio de la sesión. */
    val preparedUntil: Int = -1,
    val bufferedAheadMs: Long = 0,
    val lastRtf: Double? = null,
    val averageRtf: Double? = null,
    val underruns: Int = 0,
    val finished: Boolean = false,
    val error: String? = null,
)

/**
 * Narración en modo inmediato: sintetiza por delante de la reproducción, guarda cada segmento en la
 * caché persistente y reproduce la cola sin huecos con ExoPlayer. Guarda la posición textual en cada
 * cambio de segmento y periódicamente (Smart Resume).
 *
 * Debe usarse desde el hilo principal.
 */
class NarrationController(
    context: Context,
    private val scope: CoroutineScope,
    private val cache: AudioSegmentCache,
    private val positions: PositionStore,
    tap: AudioTap? = null,
    /** Reproductor compartido con [AudioBookController] (una sola sesión multimedia). */
    private val sharedPlayer: ExoPlayer? = null,
) {
    private val player: ExoPlayer = sharedPlayer ?: tap?.newPlayer(context) ?: ExoPlayer.Builder(context).build()
    /** Solo el controlador activo reacciona a los eventos del reproductor compartido. */
    @Volatile var active = false
        private set
    /** Metadatos para la notificación y la pantalla bloqueada (título, autor, capítulo, portada). */
    var itemMetadata: (PreparedSegment) -> androidx.media3.common.MediaMetadata = { androidx.media3.common.MediaMetadata.EMPTY }
    private val _state = MutableStateFlow(NarrationState())
    val state: StateFlow<NarrationState> = _state.asStateFlow()

    private var segments: List<PreparedSegment> = emptyList()
    private var bookId: String = ""
    private var textVersion: String = ""
    private var firstIndex = 0
    private var producer: Job? = null
    private var saver: Job? = null
    private var rtfSum = 0.0
    private var rtfCount = 0
    private val durationsMs = mutableMapOf<Int, Long>()

    /** Se llama al guardar la posición: (libro, posición, índice del segmento, total de segmentos). */
    var onPositionSaved: ((String, TextPosition, Int, Int) -> Unit)? = null

    /** Audio preparado por delante de la posición actual antes de pausar la síntesis. */
    var targetAheadMs: Long = 45_000

    init {
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (!active) return
                val idx = mediaItem?.mediaId?.toIntOrNull() ?: return
                _state.update { it.copy(currentIndex = idx) }
                savePosition()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!active) return
                _state.update { it.copy(playing = isPlaying) }
                if (!isPlaying) savePosition()
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                if (!active) return
                _state.update { it.copy(error = error.errorCodeName, playing = false, buffering = false) }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (!active) return
                when (playbackState) {
                    Player.STATE_ENDED -> {
                        val allQueued = _state.value.preparedUntil >= segments.lastIndex
                        if (allQueued) {
                            _state.update { it.copy(finished = true, playing = false, buffering = false) }
                        } else {
                            // Se terminó el audio preparado antes que la síntesis: falta de búfer.
                            _state.update { it.copy(buffering = true, underruns = it.underruns + 1) }
                        }
                    }
                    Player.STATE_BUFFERING -> _state.update { it.copy(buffering = true) }
                    Player.STATE_READY -> _state.update { it.copy(buffering = false) }
                    else -> Unit
                }
            }
        })
    }

    /**
     * Empieza a narrar [plan] desde la posición guardada (si coincide la versión del texto), retrocediendo
     * [resumeRewindMs] para recuperar el contexto.
     */
    fun start(
        bookId: String,
        textVersion: String,
        plan: List<PreparedSegment>,
        synthesizer: SegmentSynthesizer,
        params: SynthesisParams,
        paragraphPauseMs: Int,
        resumeRewindMs: Long,
        /** Si se indica, empieza en esta posición (p. ej. el usuario eligió un capítulo) en lugar de la guardada. */
        startAt: TextPosition? = null,
    ) {
        stop()
        active = true
        this.bookId = bookId
        this.textVersion = textVersion
        this.segments = plan
        durationsMs.clear(); rtfSum = 0.0; rtfCount = 0
        if (plan.isEmpty()) return
        if (startAt != null) positions.save(bookId, SavedPosition(startAt, 0, textVersion))
        val saved = positions.load(bookId)?.takeIf { it.textVersion == textVersion }
        val startIndex = saved?.let { s -> plan.indexOfFirst { it.position == s.position.copy(charOffset = 0) } }
            ?.takeIf { it >= 0 } ?: 0
        val startOffset = (saved?.offsetInSegmentMs ?: 0L) - if (startAt != null) 0 else resumeRewindMs
        firstIndex = if (startOffset < 0 && startIndex > 0) startIndex - 1 else startIndex
        val seekMs = if (firstIndex == startIndex) startOffset.coerceAtLeast(0) else 0L
        _state.value = NarrationState(buffering = true, currentIndex = firstIndex, preparedUntil = firstIndex - 1)
        player.clearMediaItems()
        player.playWhenReady = true

        val renderer = SegmentRenderer(cache, synthesizer, params, paragraphPauseMs, bookId)
        producer = scope.launch {
            var i = firstIndex
            while (isActive && i < plan.size) {
                // Control del búfer: no sintetizar más de lo necesario (ahorro de batería y almacenamiento).
                while (isActive && aheadMs(i) > targetAheadMs) delay(250)
                val rendered = renderer.render(plan, i).getOrElse { e ->
                    _state.update { it.copy(error = e.message ?: "Error de síntesis", buffering = false) }
                    return@launch
                }
                rendered.rtf?.let(::recordRtf)
                durationsMs[i] = rendered.durationMs
                val item = MediaItem.Builder().setMediaId(i.toString()).setUri(Uri.fromFile(rendered.file)).setMediaMetadata(itemMetadata(plan[i])).build()
                player.addMediaItem(item)
                if (i == firstIndex) {
                    player.prepare()
                    if (seekMs > 0) player.seekTo(0, seekMs)
                } else if (player.playbackState == Player.STATE_ENDED) {
                    // Recuperación de una falta de búfer: continuar con el nuevo segmento.
                    player.seekTo(player.mediaItemCount - 1, 0)
                    player.prepare()
                }
                _state.update { it.copy(preparedUntil = i, bufferedAheadMs = aheadMs(i + 1)) }
                i++
            }
        }
        saver = scope.launch {
            while (isActive) { delay(2_000); if (player.isPlaying) savePosition() }
        }
    }

    private fun recordRtf(rtf: Double) {
        rtfSum += rtf; rtfCount++
        _state.update { it.copy(lastRtf = rtf, averageRtf = rtfSum / rtfCount) }
    }

    /** Milisegundos de audio listos desde el segmento en reproducción hasta [nextToPrepare] (excluido). */
    private fun aheadMs(nextToPrepare: Int): Long {
        val current = currentGlobalIndex().coerceAtLeast(firstIndex)
        var total = -player.currentPosition.coerceAtLeast(0)
        for (k in current until nextToPrepare) total += durationsMs[k] ?: 0
        return total.coerceAtLeast(0)
    }

    private fun currentGlobalIndex(): Int =
        player.currentMediaItem?.mediaId?.toIntOrNull() ?: firstIndex

    /** Retrocede o avanza [deltaMs] cruzando segmentos ya preparados. */
    fun seekBy(deltaMs: Long) {
        var item = player.currentMediaItemIndex
        var pos = player.currentPosition + deltaMs
        while (pos < 0 && item > 0) { item--; pos += durationsMs[itemSegment(item)] ?: 0 }
        while (item < player.mediaItemCount - 1 && pos > (durationsMs[itemSegment(item)] ?: Long.MAX_VALUE)) {
            pos -= durationsMs[itemSegment(item)] ?: 0; item++
        }
        player.seekTo(item, pos.coerceAtLeast(0))
    }

    private fun itemSegment(item: Int): Int = player.getMediaItemAt(item).mediaId.toIntOrNull() ?: item

    /** Posición dentro del segmento actual (ms) y duración de los segmentos ya conocidos. */
    fun positionInSegmentMs(): Long = player.currentPosition.coerceAtLeast(0)

    fun setVolume(v: Float) { player.volume = v.coerceIn(0f, 1f) }

    fun togglePlayPause() {
        if (player.isPlaying) player.pause() else player.play()
    }

    fun pause() = player.pause()

    fun nextSegment() { if (player.hasNextMediaItem()) player.seekToNextMediaItem() }

    fun previousSegment() {
        if (player.hasPreviousMediaItem()) player.seekToPreviousMediaItem() else player.seekTo(0)
    }

    /** Velocidad de reproducción (conserva el tono); no invalida la caché. */
    fun setPlaybackSpeed(speed: Float) {
        player.playbackParameters = PlaybackParameters(speed.coerceIn(0.5f, 3.0f))
    }

    fun savePosition() {
        if (bookId.isEmpty() || segments.isEmpty()) return
        val idx = currentGlobalIndex().takeIf { it in segments.indices } ?: return
        positions.save(bookId, SavedPosition(segments[idx].position, player.currentPosition.coerceAtLeast(0), textVersion))
        onPositionSaved?.invoke(bookId, segments[idx].position, idx, segments.size)
    }

    fun stop() {
        if (!active) return
        savePosition()
        producer?.cancel(); producer = null
        saver?.cancel(); saver = null
        player.stop()
        player.clearMediaItems()
        _state.update { it.copy(playing = false, buffering = false) }
        active = false
    }

    fun release() {
        stop()
        if (sharedPlayer == null) player.release()
    }

    /** Posición actual expresada como [TextPosition] (para la UI y las pruebas). */
    fun currentPosition(): TextPosition? = segments.getOrNull(currentGlobalIndex())?.position
}
