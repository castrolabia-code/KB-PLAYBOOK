package com.castrolabs.kbplaybook.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.castrolabs.kbplaybook.R

/**
 * Márgenes del lector que no cambian cuando se ocultan las barras del sistema. Si el área de lectura cambiara de tamaño
 * al mostrar u ocultar los controles, el libro se volvería a paginar y la página visible podría cambiar.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun readerInsets(): WindowInsets = WindowInsets.systemBarsIgnoringVisibility.union(WindowInsets.displayCutout)

/**
 * Pantalla completa: con [hide] se ocultan la barra de estado y la de navegación (reaparecen un momento al deslizar desde
 * el borde). Al salir del lector se restauran.
 */
@Composable
fun ImmersiveEffect(hide: Boolean) {
    val activity = LocalContext.current.findActivity() ?: return
    DisposableEffect(hide) {
        val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (hide) controller.hide(WindowInsetsCompat.Type.systemBars()) else controller.show(WindowInsetsCompat.Type.systemBars())
        onDispose { controller.show(WindowInsetsCompat.Type.systemBars()) }
    }
}

/** Una entrada del menú ⋮ de la barra superior. */
class ReaderMenuItem(val label: String, val tag: String, val onClick: () -> Unit)

/**
 * Controles superpuestos del lector: barra superior (volver, título, capítulo, menú y ajustes) y barra inferior (las
 * acciones y el progreso). Se superponen a la página sin cambiar su tamaño, así mostrar u ocultar no mueve el texto.
 */
@Composable
fun ReaderChromeOverlay(
    visible: Boolean,
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    onSettings: () -> Unit,
    menu: List<ReaderMenuItem>,
    bottom: @Composable () -> Unit,
) {
    val insets = readerInsets()
    // Fuera de un Surface el color de contenido por defecto es negro: se fija el del tema (claro sobre grafito).
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible,
            modifier = Modifier.align(Alignment.TopCenter),
            enter = slideInVertically(tween(220)) { -it } + fadeIn(tween(220)),
            exit = slideOutVertically(tween(180)) { -it } + fadeOut(tween(180)),
        ) {
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).testTag("reader_top_bar")) {
                Row(
                    Modifier.fillMaxWidth().windowInsetsPadding(insets).padding(horizontal = 4.dp).heightIn(min = 60.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ChromeIcon("‹", stringResource(R.string.reader_back), onBack, Modifier.testTag("reader_close"))
                    Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                        Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (subtitle.isNotBlank()) {
                            Text(
                                subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("reader_chapter_title"),
                            )
                        }
                    }
                    var open by remember { mutableStateOf(false) }
                    Box {
                        ChromeIcon("⋮", stringResource(R.string.reader_menu), { open = true }, Modifier.testTag("reader_menu"))
                        DropdownMenu(open, onDismissRequest = { open = false }) {
                            menu.forEach { item ->
                                DropdownMenuItem(
                                    text = { Text(item.label) }, onClick = { open = false; item.onClick() },
                                    modifier = Modifier.heightIn(min = 52.dp).testTag(item.tag),
                                )
                            }
                        }
                    }
                    ChromeIcon("Aa", stringResource(R.string.reader_settings), onSettings, Modifier.testTag("reader_settings"))
                }
                // Filete dorado, como el resto de la app.
                HorizontalDivider(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), thickness = 1.dp)
            }
        }
        AnimatedVisibility(
            visible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(220)) { it } + fadeIn(tween(220)),
            exit = slideOutVertically(tween(180)) { it } + fadeOut(tween(180)),
        ) {
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).testTag("reader_bottom_bar")) {
                HorizontalDivider(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), thickness = 1.dp)
                Column(Modifier.fillMaxWidth().windowInsetsPadding(insets).padding(horizontal = 12.dp, vertical = 6.dp)) { bottom() }
            }
        }
    }
    }
}

/** Fila de acciones grandes (ícono y nombre) de la barra inferior. */
@Composable
fun ReaderActionRow(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically, content = content)
}

@Composable
fun RowScope.ReaderAction(glyph: String, label: String, tag: String, highlighted: Boolean = false, onClick: () -> Unit) {
    val color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Column(
        Modifier.weight(1f).heightIn(min = 60.dp).clickable(role = Role.Button, onClick = onClick).padding(vertical = 4.dp).testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Text(glyph, style = MaterialTheme.typography.titleLarge, color = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ChromeIcon(glyph: String, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.size(52.dp).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Text(glyph, style = MaterialTheme.typography.titleLarge)
    }
}
