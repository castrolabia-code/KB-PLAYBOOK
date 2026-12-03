package com.castrolabs.kbplaybook.service

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.castrolabs.kbplaybook.KbApp
import com.castrolabs.kbplaybook.MainActivity
import com.castrolabs.kbplaybook.narration.PlaybackManager
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Servicio multimedia en primer plano (tipo mediaPlayback): mantiene la narración con la pantalla apagada
 * y publica la sesión para la notificación, la pantalla bloqueada, auriculares, Bluetooth y el auto.
 * Desde la fase 6 es un [MediaLibraryService]: Android Auto puede navegar la biblioteca y elegir un libro.
 */
class PlaybackService : MediaLibraryService() {
    private var session: MediaLibrarySession? = null

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        val graph = (application as KbApp).graph
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val library = AutoLibrary(this, graph.database.library())
        session = MediaLibrarySession.Builder(this, AudiobookPlayer(graph.playback), LibraryCallback(library, graph.appScope, packageName))
            .setId("kbplaybook")
            .setSessionActivity(open)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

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

/** Responde a Android Auto y a otros navegadores con el árbol de [AutoLibrary]. */
@OptIn(UnstableApi::class)
private class LibraryCallback(private val library: AutoLibrary, private val scope: CoroutineScope, private val ownPackage: String) : MediaLibraryService.MediaLibrarySession.Callback {

    /**
     * Privacidad: solo el sistema (controladores de confianza), Android Auto / Automotive y la propia app pueden
     * navegar la biblioteca. Cualquier otra app instalada puede controlar la reproducción, pero no listar los libros.
     */
    private fun canBrowse(c: MediaSession.ControllerInfo): Boolean =
        c.isTrusted || c.packageName == ownPackage || c.packageName in CAR_PACKAGES

    private fun <T : Any> denied(): ListenableFuture<LibraryResult<T>> =
        Futures.immediateFuture(LibraryResult.ofError<T>(androidx.media3.session.SessionError.ERROR_PERMISSION_DENIED))

    private fun <T> async(block: suspend () -> T): ListenableFuture<T> {
        val f = SettableFuture.create<T>()
        scope.launch { runCatching { block() }.onSuccess { f.set(it) }.onFailure { f.setException(it) } }
        return f
    }

    override fun onGetLibraryRoot(
        session: MediaLibraryService.MediaLibrarySession, browser: MediaSession.ControllerInfo, params: MediaLibraryService.LibraryParams?,
    ): ListenableFuture<LibraryResult<MediaItem>> =
        if (!canBrowse(browser)) denied() else Futures.immediateFuture(LibraryResult.ofItem(library.root(), params))

    override fun onGetChildren(
        session: MediaLibraryService.MediaLibrarySession, browser: MediaSession.ControllerInfo, parentId: String,
        page: Int, pageSize: Int, params: MediaLibraryService.LibraryParams?,
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = if (!canBrowse(browser)) denied() else async {
        LibraryResult.ofItemList(paged(library.children(parentId), page, pageSize), params)
    }

    override fun onGetItem(
        session: MediaLibraryService.MediaLibrarySession, browser: MediaSession.ControllerInfo, mediaId: String,
    ): ListenableFuture<LibraryResult<MediaItem>> = if (!canBrowse(browser)) denied() else async {
        library.item(mediaId)?.let { LibraryResult.ofItem(it, null) } ?: LibraryResult.ofError(androidx.media3.session.SessionError.ERROR_BAD_VALUE)
    }

    override fun onSearch(
        session: MediaLibraryService.MediaLibrarySession, browser: MediaSession.ControllerInfo, query: String, params: MediaLibraryService.LibraryParams?,
    ): ListenableFuture<LibraryResult<Void>> = if (!canBrowse(browser)) denied() else async {
        session.notifySearchResultChanged(browser, query, library.search(query).size, params)
        LibraryResult.ofVoid()
    }

    override fun onGetSearchResult(
        session: MediaLibraryService.MediaLibrarySession, browser: MediaSession.ControllerInfo, query: String,
        page: Int, pageSize: Int, params: MediaLibraryService.LibraryParams?,
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = if (!canBrowse(browser)) denied() else async {
        LibraryResult.ofItemList(paged(library.search(query), page, pageSize), params)
    }

    /** Los elementos elegidos en el auto llegan solo con su id: se resuelven aquí y los intercepta [AudiobookPlayer]. */
    override fun onAddMediaItems(
        mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>,
    ): ListenableFuture<MutableList<MediaItem>> = if (!canBrowse(controller)) Futures.immediateFuture(mediaItems) else async {
        mediaItems.map { m ->
            // "Reproducir <título>" por voz en el auto llega como una búsqueda sin id.
            val q = m.requestMetadata.searchQuery
            if (m.mediaId.isEmpty() && q != null) library.search(q).firstOrNull() ?: m
            else library.item(m.mediaId) ?: m
        }.toMutableList()
    }

    /** "Reanudar" desde el auto o desde el sistema sin la app abierta: el último libro en curso. */
    override fun onPlaybackResumption(
        mediaSession: MediaSession, controller: MediaSession.ControllerInfo, isForPlayback: Boolean,
    ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = async {
        val last = library.children(AutoLibrary.CONTINUE).firstOrNull()
            ?: throw UnsupportedOperationException("sin libros en curso")
        MediaSession.MediaItemsWithStartPosition(listOf(last), 0, androidx.media3.common.C.TIME_UNSET)
    }

    companion object {
        /** Android Auto (teléfono), Android Automotive y la interfaz multimedia del sistema del auto. */
        val CAR_PACKAGES = setOf(
            "com.google.android.projection.gearhead", "com.google.android.carassistant",
            "com.android.car.media", "com.google.android.car.media",
        )
    }

    private fun paged(items: List<MediaItem>, page: Int, pageSize: Int): ImmutableList<MediaItem> {
        if (pageSize <= 0 || pageSize == Int.MAX_VALUE) return ImmutableList.copyOf(items)
        val from = (page.toLong() * pageSize).coerceAtMost(items.size.toLong()).toInt()
        return ImmutableList.copyOf(items.subList(from, (from + pageSize).coerceAtMost(items.size)))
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
            Player.COMMAND_SET_MEDIA_ITEM, Player.COMMAND_CHANGE_MEDIA_ITEMS, Player.COMMAND_PREPARE,
        ).build()

    override fun isCommandAvailable(command: Int): Boolean = availableCommands.contains(command)

    /**
     * Cuando ExoPlayer avisa que cambiaron sus comandos, el aviso trae los suyos (sin capítulo siguiente/anterior):
     * se reemplazan por los de este reproductor para que la notificación, los auriculares y el auto no los pierdan.
     */
    private val wrappers = java.util.IdentityHashMap<Player.Listener, Player.Listener>()

    override fun addListener(listener: Player.Listener) {
        val w = object : Player.Listener by listener {
            override fun onAvailableCommandsChanged(availableCommands: Player.Commands) =
                listener.onAvailableCommandsChanged(this@AudiobookPlayer.availableCommands)
        }
        synchronized(wrappers) { wrappers[listener] = w }
        super.addListener(w)
    }

    override fun removeListener(listener: Player.Listener) {
        super.removeListener(synchronized(wrappers) { wrappers.remove(listener) } ?: listener)
    }

    override fun seekToNext() = playback.nextChapter()
    override fun seekToNextMediaItem() = playback.nextChapter()
    override fun seekToPrevious() = playback.previousChapter()
    override fun seekToPreviousMediaItem() = playback.previousChapter()
    override fun seekBack() = playback.skipBack()
    override fun seekForward() = playback.skipForward()

    /** Play desde auriculares, Bluetooth o la notificación; sin nada cargado, retoma el último libro. */
    override fun play() {
        if (startingFromBrowser) { startingFromBrowser = false; return } // el libro ya arranca solo
        if (!playback.player.isPlaying) playback.resumeOrToggle()
    }

    override fun pause() {
        if (playback.player.isPlaying) playback.togglePlayPause()
    }

    // ---- Libros elegidos desde Android Auto u otro navegador ----
    /** true entre "elegir libro" y el play() que manda la sesión, para no alternar pausa por error. */
    private var startingFromBrowser = false

    private fun startFromBrowser(items: List<MediaItem>, index: Int): Boolean {
        val id = items.getOrNull(index.coerceAtLeast(0))?.mediaId ?: return false
        if (!id.startsWith(AutoLibrary.BOOK_PREFIX)) return false
        startingFromBrowser = true
        playback.play(id.removePrefix(AutoLibrary.BOOK_PREFIX))
        return true
    }

    override fun setMediaItems(mediaItems: MutableList<MediaItem>) {
        if (!startFromBrowser(mediaItems, 0)) super.setMediaItems(mediaItems)
    }

    override fun setMediaItems(mediaItems: MutableList<MediaItem>, resetPosition: Boolean) {
        if (!startFromBrowser(mediaItems, 0)) super.setMediaItems(mediaItems, resetPosition)
    }

    override fun setMediaItems(mediaItems: MutableList<MediaItem>, startIndex: Int, startPositionMs: Long) {
        if (!startFromBrowser(mediaItems, startIndex)) super.setMediaItems(mediaItems, startIndex, startPositionMs)
    }

    override fun setMediaItem(mediaItem: MediaItem) {
        if (!startFromBrowser(listOf(mediaItem), 0)) super.setMediaItem(mediaItem)
    }

    override fun setMediaItem(mediaItem: MediaItem, startPositionMs: Long) {
        if (!startFromBrowser(listOf(mediaItem), 0)) super.setMediaItem(mediaItem, startPositionMs)
    }

    override fun setMediaItem(mediaItem: MediaItem, resetPosition: Boolean) {
        if (!startFromBrowser(listOf(mediaItem), 0)) super.setMediaItem(mediaItem, resetPosition)
    }

    override fun prepare() {
        if (!startingFromBrowser) super.prepare()
    }

    override fun getSeekBackIncrement(): Long = playback.rewindMs()
    override fun getSeekForwardIncrement(): Long = playback.forwardMs()
}
