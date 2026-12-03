package com.castrolabs.kbplaybook.narration

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.castrolabs.kbplaybook.library.AudioChapterRef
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

/**
 * Reproduce audiolibros existentes (MP3/M4B) directamente, sin síntesis. Navega por capítulos
 * (internos del M4B o un archivo por capítulo) y guarda la posición (archivo + milisegundos).
 * Expone el mismo [NarrationState] que la narración sintetizada; `currentIndex` es el capítulo.
 */
class AudioBookController(
    context: Context,
    private val scope: CoroutineScope,
    tap: AudioTap? = null,
    private val sharedPlayer: ExoPlayer? = null,
) {
    private val player = sharedPlayer ?: tap?.newPlayer(context) ?: ExoPlayer.Builder(context).build()
    @Volatile var active = false
        private set
    /** Metadatos por archivo para la notificación (título del libro, autor, portada). */
    var itemMetadata: (Int) -> androidx.media3.common.MediaMetadata = { androidx.media3.common.MediaMetadata.EMPTY }
    private val _state = MutableStateFlow(NarrationState())
    val state: StateFlow<NarrationState> = _state.asStateFlow()
    private var chapters: List<AudioChapterRef> = emptyList()
    private var bookId = ""
    private var ticker: Job? = null

    /** (libro, capítulo, índice de archivo, ms en el archivo, progreso 0..1) */
    var onPositionSaved: ((String, Int, Int, Long, Float) -> Unit)? = null

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!active) return
                _state.update { it.copy(playing = isPlaying) }
                if (!isPlaying) save()
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (!active) return
                when (state) {
                    Player.STATE_BUFFERING -> _state.update { it.copy(buffering = true) }
                    Player.STATE_READY -> _state.update { it.copy(buffering = false) }
                    Player.STATE_ENDED -> { _state.update { it.copy(finished = true, playing = false) }; save() }
                    else -> Unit
                }
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                if (!active) return
                _state.update { it.copy(error = error.errorCodeName, playing = false, buffering = false) }
            }
        })
    }

    fun start(bookId: String, sources: List<String>, chapters: List<AudioChapterRef>, startFile: Int, startMs: Long, rewindMs: Long, startChapter: Int? = null) {
        stop()
        active = true
        this.bookId = bookId
        this.chapters = chapters
        player.setMediaItems(sources.mapIndexed { i, s ->
            MediaItem.Builder().setMediaId("audio-$i").setUri(if (s.startsWith("/")) Uri.fromFile(File(s)) else s.toUri()).setMediaMetadata(itemMetadata(i)).build()
        })
        val (file, ms) = startChapter?.let { c -> chapters.getOrNull(c)?.let { it.fileIndex to it.startMs } } ?: (startFile to (startMs - rewindMs).coerceAtLeast(0))
        player.seekTo(file.coerceIn(0, (sources.size - 1).coerceAtLeast(0)), ms)
        player.prepare()
        player.play()
        _state.value = NarrationState(buffering = true, currentIndex = chapterAt(file, ms), preparedUntil = chapters.lastIndex)
        ticker = scope.launch {
            var n = 0
            while (isActive) {
                delay(1_000)
                _state.update { it.copy(currentIndex = chapterAt(player.currentMediaItemIndex, player.currentPosition)) }
                if (++n % 5 == 0 && player.isPlaying) save()
            }
        }
    }

    private fun chapterAt(file: Int, ms: Long): Int =
        chapters.indexOfLast { it.fileIndex < file || (it.fileIndex == file && it.startMs <= ms) }.coerceAtLeast(0)

    fun togglePlayPause() { if (player.isPlaying) player.pause() else player.play() }

    fun nextChapter() {
        val next = chapters.getOrNull(chapterAt(player.currentMediaItemIndex, player.currentPosition) + 1) ?: return
        player.seekTo(next.fileIndex, next.startMs)
    }

    fun previousChapter() {
        val i = chapterAt(player.currentMediaItemIndex, player.currentPosition)
        val cur = chapters.getOrNull(i) ?: return
        // Si se escucharon más de 3 s del capítulo, volver a su inicio; si no, al anterior.
        val target = if (player.currentMediaItemIndex == cur.fileIndex && player.currentPosition - cur.startMs > 3_000) cur else chapters.getOrNull(i - 1) ?: cur
        player.seekTo(target.fileIndex, target.startMs)
    }

    fun seekBy(deltaMs: Long) = player.seekTo((player.currentPosition + deltaMs).coerceAtLeast(0))

    /** Salta a un punto exacto (barra de desplazamiento del libro). */
    fun seekTo(file: Int, ms: Long) {
        if (player.mediaItemCount == 0) return
        player.seekTo(file.coerceIn(0, player.mediaItemCount - 1), ms.coerceAtLeast(0))
        _state.update { it.copy(currentIndex = chapterAt(file, ms)) }
    }

    /** Capítulo que corresponde a (archivo, ms). */
    fun chapterFor(file: Int, ms: Long): Int = chapterAt(file, ms)

    /** Duración de cada archivo según el reproductor; null si todavía no la conoce. */
    fun fileDurations(): List<Long?> {
        val t = player.currentTimeline
        val w = androidx.media3.common.Timeline.Window()
        return (0 until player.mediaItemCount).map { i ->
            if (i < t.windowCount) t.getWindow(i, w).durationMs.takeIf { it != androidx.media3.common.C.TIME_UNSET && it > 0 } else null
        }
    }

    fun setVolume(v: Float) { player.volume = v.coerceIn(0f, 1f) }

    /** Posición actual: (archivo, ms) y duración del archivo actual. */
    fun position(): Pair<Int, Long> = player.currentMediaItemIndex to player.currentPosition.coerceAtLeast(0)
    fun currentFileDuration(): Long = player.duration.coerceAtLeast(0)

    fun setPlaybackSpeed(speed: Float) { player.playbackParameters = PlaybackParameters(speed.coerceIn(0.5f, 3.0f)) }

    private fun save() {
        if (bookId.isEmpty() || player.mediaItemCount == 0) return
        val file = player.currentMediaItemIndex
        val pos = player.currentPosition.coerceAtLeast(0)
        val dur = player.duration.takeIf { it > 0 } ?: 1
        val progress = ((file + pos.toFloat() / dur) / player.mediaItemCount).coerceIn(0f, 1f)
        onPositionSaved?.invoke(bookId, chapterAt(file, pos), file, pos, if (_state.value.finished) 1f else progress)
    }

    fun stop() {
        if (!active) return
        save()
        ticker?.cancel(); ticker = null
        player.stop(); player.clearMediaItems()
        _state.update { it.copy(playing = false, buffering = false) }
        active = false
    }

    fun release() { stop(); if (sharedPlayer == null) player.release() }
}
