package com.castrolabs.kbplaybook

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings as SystemSettings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.castrolabs.kbplaybook.core.design.CustomTheme
import com.castrolabs.kbplaybook.core.design.KbTheme
import com.castrolabs.kbplaybook.core.design.LocalReduceMotion
import com.castrolabs.kbplaybook.library.LibraryScreen
import com.castrolabs.kbplaybook.library.LibraryViewModel
import com.castrolabs.kbplaybook.ui.HomeScreen
import com.castrolabs.kbplaybook.ui.HomeViewModel
import com.castrolabs.kbplaybook.ui.MiniPlayer
import com.castrolabs.kbplaybook.ui.PlayerScreen
import com.castrolabs.kbplaybook.ui.PlayerViewModel
import com.castrolabs.kbplaybook.ui.SettingsScreen
import com.castrolabs.kbplaybook.ui.SettingsViewModel
import com.castrolabs.kbplaybook.ui.VoiceLabScreen
import com.castrolabs.kbplaybook.ui.VoiceLabViewModel

class MainActivity : ComponentActivity() {
    private val libraryVm: LibraryViewModel by viewModels()
    private val playerVm: PlayerViewModel by viewModels()
    private val homeVm: HomeViewModel by viewModels()
    private val voiceVm: VoiceLabViewModel by viewModels()
    private val settingsVm: SettingsViewModel by viewModels()

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(newBase)
        com.castrolabs.kbplaybook.settings.AppLanguage.overrideFor(newBase)?.let { applyOverrideConfiguration(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Animaciones desactivadas en el sistema (accesibilidad): se respetan además del ajuste propio.
        val systemNoAnim = SystemSettings.Global.getFloat(contentResolver, SystemSettings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        setContent {
            val s by settingsVm.settings.collectAsStateWithLifecycle()
            val perf by (application as KbApp).graph.performance.collectAsStateWithLifecycle()
            KbTheme(mode = s.theme, reduceMotion = s.reduceMotion || systemNoAnim || perf.reduceMotion, custom = CustomTheme(Color(s.customAccent), s.customDark)) {
                AppScaffold(libraryVm, playerVm, homeVm, voiceVm, settingsVm)
            }
        }
        if (savedInstanceState == null) handleIncoming(intent)
    }

    private var controller: com.google.common.util.concurrent.ListenableFuture<androidx.media3.session.MediaController>? = null

    /** Conecta la app con el servicio multimedia: la sesión existe mientras la app está abierta o reproduce. */
    /** En el lector, las teclas de volumen pueden pasar páginas (opción del lector). */
    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean =
        com.castrolabs.kbplaybook.reader.ReaderKeys.dispatch(event) || super.onKeyDown(keyCode, event)

    override fun onKeyUp(keyCode: Int, event: android.view.KeyEvent): Boolean =
        com.castrolabs.kbplaybook.reader.ReaderKeys.dispatch(event) || super.onKeyUp(keyCode, event)

    override fun onStart() {
        super.onStart()
        val token = androidx.media3.session.SessionToken(this, android.content.ComponentName(this, com.castrolabs.kbplaybook.service.PlaybackService::class.java))
        controller = androidx.media3.session.MediaController.Builder(this, token).buildAsync()
    }

    override fun onStop() {
        controller?.let { androidx.media3.session.MediaController.releaseFuture(it) }
        controller = null
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncoming(intent)
    }

    /** Libros recibidos con "Compartir" o "Abrir con": se importan; el original no se toca. */
    private fun handleIncoming(intent: Intent?) {
        val uris: List<Uri> = when (intent?.action) {
            Intent.ACTION_VIEW -> listOfNotNull(intent.data)
            Intent.ACTION_SEND -> listOfNotNull(intent.parcelable(Intent.EXTRA_STREAM))
            Intent.ACTION_SEND_MULTIPLE -> intent.parcelableList(Intent.EXTRA_STREAM)
            else -> emptyList()
        }
        if (uris.isNotEmpty()) libraryVm.import(uris)
        if (intent?.action == android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH) {
            playerVm.playFromSearch(intent.getStringExtra(android.app.SearchManager.QUERY).orEmpty())
        }
    }

    @Suppress("DEPRECATION")
    private fun Intent.parcelable(key: String): Uri? =
        if (Build.VERSION.SDK_INT >= 33) getParcelableExtra(key, Uri::class.java) else getParcelableExtra(key)

    @Suppress("DEPRECATION")
    private fun Intent.parcelableList(key: String): List<Uri> =
        (if (Build.VERSION.SDK_INT >= 33) getParcelableArrayListExtra(key, Uri::class.java) else getParcelableArrayListExtra(key)).orEmpty()
}

enum class Tab(val glyph: String, val label: Int) {
    HOME("⌂", R.string.nav_home), LIBRARY("▦", R.string.nav_library), VOICES("◉", R.string.nav_voices), SETTINGS("⚙", R.string.nav_settings)
}

@Composable
private fun AppScaffold(libraryVm: LibraryViewModel, playerVm: PlayerViewModel, homeVm: HomeViewModel, voiceVm: VoiceLabViewModel, settingsVm: SettingsViewModel) {
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var playerOpen by rememberSaveable { mutableStateOf(false) }
    // Libro abierto en el lector (pantalla completa, encima de todo).
    var readerBook by rememberSaveable { mutableStateOf<String?>(null) }
    val readerVm: com.castrolabs.kbplaybook.reader.ReaderViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val now by playerVm.now.collectAsStateWithLifecycle()
    val reduce = LocalReduceMotion.current
    val listen: (String) -> Unit = { id -> playerVm.play(id); playerOpen = true }

    BackHandler(enabled = playerOpen) { playerOpen = false }
    // Tablets y teléfonos plegables abiertos (≥ 600 dp): navegación lateral en lugar de la barra inferior.
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    Box(Modifier.fillMaxSize()) {
      Row(Modifier.fillMaxSize()) {
        if (wide) {
            NavigationRail(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start + WindowInsetsSides.Vertical))) {
                Spacer(Modifier.weight(1f))
                Tab.entries.forEach { t ->
                    NavigationRailItem(
                        selected = tab == t, onClick = { tab = t },
                        icon = { Text(t.glyph, style = MaterialTheme.typography.titleLarge) },
                        label = { Text(stringResource(t.label)) },
                    )
                }
                Spacer(Modifier.weight(1f))
            }
        }
        Scaffold(
            modifier = Modifier.weight(1f),
            bottomBar = {
                Column {
                    if (now.active) MiniPlayer(now, onOpen = { playerOpen = true }, onToggle = playerVm::toggle)
                    if (!wide) NavigationBar {
                        Tab.entries.forEach { t ->
                            NavigationBarItem(
                                selected = tab == t, onClick = { tab = t },
                                icon = { Text(t.glyph, style = MaterialTheme.typography.titleLarge) },
                                label = { Text(stringResource(t.label)) },
                            )
                        }
                    }
                }
            },
        ) { padding ->
            AnimatedContent(
                targetState = tab, modifier = Modifier.padding(padding), label = "tabs",
                transitionSpec = { if (reduce) EnterTransition.None togetherWith ExitTransition.None else fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
            ) { t ->
                when (t) {
                    Tab.HOME -> HomeScreen(homeVm, onPlay = listen, onOpenLibrary = { tab = Tab.LIBRARY }, onOpenCollection = { libraryVm.setCollection(it); tab = Tab.LIBRARY }, onOpenPlayer = { playerOpen = true })
                    Tab.LIBRARY -> LibraryScreen(libraryVm, onListen = listen, onRead = { readerBook = it })
                    // Listas de ajustes y voces: ancho de lectura cómodo en pantallas grandes.
                    Tab.VOICES -> ReadableWidth { VoiceLabScreen(voiceVm, settingsVm) }
                    Tab.SETTINGS -> ReadableWidth { SettingsScreen(settingsVm) }
                }
            }
        }
      }
        AnimatedVisibility(
            visible = playerOpen,
            enter = if (reduce) EnterTransition.None else slideInVertically(tween(280)) { it } + fadeIn(),
            exit = if (reduce) ExitTransition.None else slideOutVertically(tween(220)) { it } + fadeOut(),
        ) {
            Box(Modifier.fillMaxSize().padding()) {
                PlayerScreen(playerVm, onClose = { playerOpen = false }, onOpenVoiceLab = { playerOpen = false; tab = Tab.VOICES })
            }
        }
        readerBook?.let { id ->
            com.castrolabs.kbplaybook.reader.ReaderScreen(readerVm, id, onClose = { readerBook = null }, onListen = { readerBook = null; playerOpen = true })
        }
    }
}

/** Centra el contenido y limita su ancho a 760 dp (tablets en horizontal). */
@Composable
private fun ReadableWidth(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = 760.dp).fillMaxSize()) { content() }
    }
}
