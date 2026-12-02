package com.castrolabs.kbplaybook

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBarItem
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.castrolabs.kbplaybook.core.design.KbTheme
import com.castrolabs.kbplaybook.library.LibraryViewModel
import com.castrolabs.kbplaybook.diagnostics.DiagnosticsViewModel

class MainActivity : ComponentActivity() {
    private val vm: DiagnosticsViewModel by viewModels()
    private val libraryVm: LibraryViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            KbTheme {
                MainScaffold(libraryVm, vm)
            }
        }
        if (savedInstanceState == null) handleIncoming(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncoming(intent)
    }

    /** Libros recibidos con "Compartir" o "Abrir con": se importan como copia; el original no se toca. */
    private fun handleIncoming(intent: Intent?) {
        val uris: List<Uri> = when (intent?.action) {
            Intent.ACTION_VIEW -> listOfNotNull(intent.data)
            Intent.ACTION_SEND -> listOfNotNull(intent.parcelable(Intent.EXTRA_STREAM))
            Intent.ACTION_SEND_MULTIPLE -> intent.parcelableList(Intent.EXTRA_STREAM)
            else -> emptyList()
        }
        if (uris.isNotEmpty()) libraryVm.import(uris)
    }

    @Suppress("DEPRECATION")
    private fun Intent.parcelable(key: String): Uri? =
        if (Build.VERSION.SDK_INT >= 33) getParcelableExtra(key, Uri::class.java) else getParcelableExtra(key)

    @Suppress("DEPRECATION")
    private fun Intent.parcelableList(key: String): List<Uri> =
        (if (Build.VERSION.SDK_INT >= 33) getParcelableArrayListExtra(key, Uri::class.java) else getParcelableArrayListExtra(key)).orEmpty()
}

private enum class Tab { LIBRARY, NARRATION }

@androidx.compose.runtime.Composable
private fun MainScaffold(libraryVm: LibraryViewModel, labVm: DiagnosticsViewModel) {
    var tab by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(Tab.LIBRARY) }
    androidx.compose.material3.Scaffold(
        bottomBar = {
            androidx.compose.material3.NavigationBar {
                NavigationBarItem(
                    selected = tab == Tab.LIBRARY, onClick = { tab = Tab.LIBRARY },
                    icon = { androidx.compose.material3.Text("▦") },
                    label = { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.nav_library)) },
                )
                NavigationBarItem(
                    selected = tab == Tab.NARRATION, onClick = { tab = Tab.NARRATION },
                    icon = { androidx.compose.material3.Text("▶") },
                    label = { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.nav_narration)) },
                )
            }
        },
    ) { padding ->
        val modifier = androidx.compose.ui.Modifier.padding(padding)
        when (tab) {
            Tab.LIBRARY -> com.castrolabs.kbplaybook.library.LibraryScreen(
                libraryVm,
                onListen = { id -> labVm.narrateBook(id); tab = Tab.NARRATION },
                modifier = modifier,
            )
            Tab.NARRATION -> androidx.compose.foundation.layout.Box(modifier) { com.castrolabs.kbplaybook.diagnostics.DiagnosticsScreen(labVm) }
        }
    }
}
