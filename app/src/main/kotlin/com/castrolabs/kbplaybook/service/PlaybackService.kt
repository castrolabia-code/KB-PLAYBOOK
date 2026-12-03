package com.castrolabs.kbplaybook.service

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.castrolabs.kbplaybook.KbApp
import com.castrolabs.kbplaybook.MainActivity
import com.castrolabs.kbplaybook.narration.PlaybackManager

/**
 * Servicio multimedia en primer plano (tipo mediaPlayback): mantiene la narración con la pantalla apagada
 * y publica la sesión para la notificación, la pantalla bloqueada, auriculares, Bluetooth y el auto.
 */
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        val playback = (application as KbApp).graph.playback
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, AudiobookPlayer(playback))
            .setId("kbplaybook")
            .setSessionActivity(open)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /** Si el usuario descarta la app y no hay reproducción, el servicio se detiene. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        session?.run { release() }
        session = null
        super.onDestroy()
    }
}

/**
 * Traduce los controles del sistema a acciones de audiolibro:
 * - Siguiente/anterior (notificación, auriculares, volante del auto) → capítulo siguiente/anterior.
 * - Avanzar/retroceder → saltos configurados en Ajustes.
 * - Play/pausa → la sesión activa (voz sintetizada o audiolibro).
 */
@OptIn(UnstableApi::class)
class AudiobookPlayer(private val playback: PlaybackManager) : ForwardingPlayer(playback.player) {
    override fun getAvailableCommands(): Player.Commands = super.getAvailableCommands().buildUpon()
        .addAll(
            Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_PREVIOUS,
            Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
            Player.COMMAND_SEEK_BACK, Player.COMMAND_SEEK_FORWARD, Player.COMMAND_PLAY_PAUSE,
        ).build()

    override fun isCommandAvailable(command: Int): Boolean = availableCommands.contains(command)

    override fun seekToNext() = playback.nextChapter()
    override fun seekToNextMediaItem() = playback.nextChapter()
    override fun seekToPrevious() = playback.previousChapter()
    override fun seekToPreviousMediaItem() = playback.previousChapter()
    override fun seekBack() = playback.skipBack()
    override fun seekForward() = playback.skipForward()

    /** Play desde auriculares, Bluetooth o la notificación; sin nada cargado, retoma el último libro. */
    override fun play() {
        if (!playback.player.isPlaying) playback.resumeOrToggle()
    }

    override fun pause() {
        if (playback.player.isPlaying) playback.togglePlayPause()
    }

    override fun getSeekBackIncrement(): Long = playback.rewindMs()
    override fun getSeekForwardIncrement(): Long = playback.forwardMs()
}
