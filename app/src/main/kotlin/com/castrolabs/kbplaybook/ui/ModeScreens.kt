package com.castrolabs.kbplaybook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.castrolabs.kbplaybook.R
import com.castrolabs.kbplaybook.core.design.KbPalette
import com.castrolabs.kbplaybook.core.design.LocalReduceMotion
import com.castrolabs.kbplaybook.library.BookCover
import com.castrolabs.kbplaybook.narration.NowPlaying
import com.castrolabs.kbplaybook.narration.SleepTimer
import com.castrolabs.kbplaybook.settings.ListeningMode
import com.castrolabs.kbplaybook.settings.Settings
import java.text.Normalizer

/** Nombre visible de cada modo. */
@Composable
fun modeLabel(m: ListeningMode): String = stringResource(
    when (m) {
        ListeningMode.NORMAL -> R.string.mode_normal
        ListeningMode.DRIVE -> R.string.mode_drive
        ListeningMode.WALK -> R.string.mode_walk
        ListeningMode.SLEEP -> R.string.mode_sleep
        ListeningMode.STUDY -> R.string.mode_study
        ListeningMode.IMMERSIVE -> R.string.mode_immersive
    },
)

/** Selector de modo, usado en el reproductor. */
@Composable
fun ModeChip(current: ListeningMode, onPick: (ListeningMode) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        AssistChip(onClick = { open = true }, label = { Text(stringResource(R.string.mode_chip, modeLabel(current))) })
        DropdownMenu(open, onDismissRequest = { open = false }) {
            ListeningMode.entries.forEach { m ->
                DropdownMenuItem(
                    text = { Text((if (m == current) "✓ " else "") + modeLabel(m)) },
                    onClick = { onPick(m); open = false },
                )
            }
        }
    }
}

/** Mantiene la pantalla encendida mientras el composable está visible (modo Auto con el teléfono en el soporte). */
@Composable
fun KeepScreenOn(enabled: Boolean) {
    val view = LocalView.current
    DisposableEffect(enabled) {
        view.keepScreenOn = enabled
        onDispose { view.keepScreenOn = false }
    }
}

/** Baja el brillo de la ventana (modo Descanso) y lo restablece al salir. */
@Composable
fun DimWindow(level: Float) {
    val activity = androidx.activity.compose.LocalActivity.current ?: return
    DisposableEffect(level) {
        val w = activity.window
        val previous = w.attributes.screenBrightness
        w.attributes = w.attributes.apply { screenBrightness = (1f - level).coerceIn(0.02f, 1f) * 0.3f }
        onDispose { w.attributes = w.attributes.apply { screenBrightness = previous } }
    }
}

// ---------------------------------------------------------------- KB DRIVE

/**
 * Modo Auto (§14): botones enormes, alto contraste fijo (negro y blanco con dorado), sin visualizador
 * ni animaciones, solo lo esencial. Pensado para usar de un vistazo; la interacción principal va por el volante o Android Auto.
 */
@Composable
fun DriveModeScreen(vm: PlayerViewModel, now: NowPlaying, settings: Settings, onExit: () -> Unit) {
    KeepScreenOn(settings.driveKeepScreenOn)
    val fg = Color.White
    Column(
        Modifier.fillMaxSize().background(Color.Black).windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.mode_drive).uppercase(), color = KbPalette.Gold, fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = onExit) { Text(stringResource(R.string.mode_exit), color = fg, fontSize = 20.sp) }
        }
        Text(now.book?.title ?: "", color = fg, fontSize = 30.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
        Text(now.chapterTitles.getOrNull(now.currentChapter) ?: "", color = KbPalette.Gold, fontSize = 22.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            "−" + formatTime(now.chapterTotalMs - now.chapterElapsedMs) + if (now.estimated) " ≈" else "",
            color = fg, fontSize = 22.sp, modifier = Modifier.padding(top = 4.dp),
        )
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val landscape = maxWidth > maxHeight
            val big = if (landscape) maxHeight * 0.75f else (maxWidth * 0.55f)
            val side = if (landscape) maxHeight * 0.45f else (maxWidth * 0.3f)
            if (landscape) {
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
                    DriveButton("↺${settings.rewindSeconds}", stringResource(R.string.player_rewind, settings.rewindSeconds), side, vm::skipBack)
                    DriveButton(if (now.narration.playing) "❚❚" else "▶", stringResource(if (now.narration.playing) R.string.lab_pause else R.string.lab_play), big, vm::toggle, primary = true)
                    DriveButton("⏭", stringResource(R.string.player_next_chapter), side, vm::nextChapter)
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    DriveButton(if (now.narration.playing) "❚❚" else "▶", stringResource(if (now.narration.playing) R.string.lab_pause else R.string.lab_play), big, vm::toggle, primary = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        DriveButton("↺${settings.rewindSeconds}", stringResource(R.string.player_rewind, settings.rewindSeconds), side, vm::skipBack)
                        DriveButton("⏭", stringResource(R.string.player_next_chapter), side, vm::nextChapter)
                    }
                }
            }
        }
    }
}

@Composable
private fun DriveButton(glyph: String, label: String, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit, primary: Boolean = false) {
    Box(
        Modifier.size(size)
            .background(if (primary) KbPalette.Gold else Color(0xFF1C1C1C), RoundedCornerShape(size / 2))
            .border(2.dp, if (primary) Color.Transparent else Color.White, RoundedCornerShape(size / 2))
            .clickable(onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(glyph, color = if (primary) Color.Black else Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value * if (primary) 0.32f else 0.26f).sp)
    }
}

// ---------------------------------------------------------------- Caminata

@Composable
fun WalkBanner(settings: Settings, onToggleResume: (Boolean) -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 8.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f), RoundedCornerShape(12.dp)).padding(12.dp),
    ) {
        Text(stringResource(R.string.mode_walk_hint), style = MaterialTheme.typography.bodyMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.mode_walk_resume), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            androidx.compose.material3.Switch(settings.walkAutoResume, onToggleResume)
        }
    }
}

// ---------------------------------------------------------------- Descanso

/** Panel del modo Descanso: temporizador a mano y pantalla atenuada. */
@Composable
fun SleepPanel(vm: PlayerViewModel, now: NowPlaying, settings: Settings) {
    DimWindow(settings.sleepDim)
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            when (val t = now.sleep) {
                SleepTimer.Off -> stringResource(R.string.mode_sleep_hint)
                SleepTimer.EndOfChapter -> stringResource(R.string.player_sleep_chapter_on)
                is SleepTimer.Minutes -> stringResource(R.string.player_sleep_in, formatTime(now.sleepRemainingMs))
            },
            style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center,
        )
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(15, 30, 60).forEach { m ->
                FilterChip(selected = (now.sleep as? SleepTimer.Minutes)?.totalMin == m, onClick = { vm.sleepMinutes(m) }, label = { Text(stringResource(R.string.player_sleep_min, m)) })
            }
            FilterChip(selected = now.sleep == SleepTimer.EndOfChapter, onClick = vm::sleepEndOfChapter, label = { Text(stringResource(R.string.mode_sleep_chapter_short)) })
        }
        Row(Modifier.padding(top = 8.dp)) { AmbientChip(settings, vm::updateSettings) }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            Text(stringResource(R.string.mode_sleep_dim), style = MaterialTheme.typography.bodyMedium)
            androidx.compose.material3.Slider(
                value = settings.sleepDim, onValueChange = { v -> vm.updateSettings { it.copy(sleepDim = v) } },
                valueRange = 0f..0.9f, modifier = Modifier.widthIn(max = 220.dp).padding(start = 8.dp),
            )
        }
    }
}

// ---------------------------------------------------------------- Estudio

/** Quita acentos y pasa a minúsculas para buscar "accion" y encontrar "acción". */
internal fun foldForSearch(s: String): String =
    Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()

/**
 * Modo Estudio: texto sincronizado del capítulo con el fragmento actual resaltado; tocar un fragmento salta ahí.
 * Repetir fragmento, notas (marcadores con texto) y búsqueda en todo el libro.
 */
@Composable
fun StudyPanel(vm: PlayerViewModel, now: NowPlaying, modifier: Modifier) {
    if (now.isAudioBook || now.segments.isEmpty()) {
        Text(stringResource(R.string.mode_study_audiobook), style = MaterialTheme.typography.bodyMedium, modifier = modifier.padding(16.dp))
        return
    }
    val repeat by vm.repeatSegment.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var noteOpen by remember { mutableStateOf(false) }
    val current = now.narration.currentIndex
    val chapter = now.segments.getOrNull(current)?.position?.chapterIndex ?: now.currentChapter
    val folded = foldForSearch(query.trim())
    val rows = remember(now.segments, chapter, folded) {
        if (folded.length >= 2) now.segments.withIndex().filter { foldForSearch(it.value.text).contains(folded) }.take(200)
        else now.segments.withIndex().filter { it.value.position.chapterIndex == chapter }
    }
    val list = rememberLazyListState()
    val reduce = LocalReduceMotion.current
    LaunchedEffect(current, folded.isEmpty()) {
        val i = rows.indexOfFirst { it.index == current }
        if (folded.isEmpty() && i >= 0) { if (reduce) list.scrollToItem(i) else list.animateScrollToItem(i) }
    }
    Column(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(selected = repeat, onClick = { vm.setRepeat(!repeat) }, label = { Text(stringResource(R.string.mode_study_repeat)) })
            AssistChip(onClick = { noteOpen = true }, label = { Text(stringResource(R.string.mode_study_note)) })
        }
        OutlinedTextField(
            query, { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            placeholder = { Text(stringResource(R.string.mode_study_search)) },
        )
        if (folded.length >= 2 && rows.isEmpty()) Text(stringResource(R.string.mode_study_no_results), style = MaterialTheme.typography.bodyMedium)
        LazyColumn(Modifier.fillMaxWidth().weight(1f), state = list) {
            items(rows, key = { it.index }) { (i, seg) ->
                val on = i == current
                Text(
                    (if (folded.length >= 2) "${(now.chapterTitles.getOrNull(seg.position.chapterIndex) ?: "")} · " else "") + seg.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth()
                        .background(if (on) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(6.dp))
                        .clickable { vm.goToSegment(i); query = "" }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }
        }
    }
    if (noteOpen) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { noteOpen = false },
            title = { Text(stringResource(R.string.mode_study_note)) },
            text = { OutlinedTextField(text, { text = it }, minLines = 3, placeholder = { Text(stringResource(R.string.mode_study_note_hint)) }) },
            confirmButton = { TextButton(onClick = { vm.addNote(text); noteOpen = false }) { Text(stringResource(R.string.mode_study_save)) } },
            dismissButton = { TextButton(onClick = { noteOpen = false }) { Text(stringResource(R.string.lib_cancel)) } },
        )
    }
}

// ---------------------------------------------------------------- Inmersivo

/**
 * Modo Inmersivo: la portada ocupa el fondo (desenfocada en Android 12+, oscurecida en versiones anteriores),
 * visualizador grande y controles mínimos; tocar la pantalla muestra u oculta los controles.
 */
@Composable
fun ImmersiveScreen(vm: PlayerViewModel, now: NowPlaying, settings: Settings, onExit: () -> Unit) {
    var controls by remember { mutableStateOf(true) }
    Box(Modifier.fillMaxSize().background(Color.Black).clickable(onClickLabel = stringResource(R.string.mode_immersive_toggle)) { controls = !controls }) {
        now.book?.let { b -> BookCover(b, Modifier.fillMaxSize().blur(28.dp)) }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Black.copy(alpha = 0.85f)))))
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            now.book?.let { b -> Box(Modifier.fillMaxWidth(0.5f).widthIn(max = 260.dp).aspectRatio(2f / 3f)) { BookCover(b, Modifier.fillMaxSize()) } }
            Spacer(Modifier.height(16.dp))
            val vizColor = if (settings.visualizerColor != 0L) Color(settings.visualizerColor) else KbPalette.Gold
            AudioVisualizer(
                pcm = vm.playback.pcm,
                style = if (settings.visualizer == com.castrolabs.kbplaybook.settings.VisualizerStyle.OFF) com.castrolabs.kbplaybook.settings.VisualizerStyle.RING else settings.visualizer,
                active = now.narration.playing, color = vizColor,
                intensity = settings.visualizerIntensity, sensitivity = settings.visualizerSensitivity, smoothing = settings.visualizerSmoothing,
                onActiveChange = vm::setVisualizerActive, modifier = Modifier.fillMaxWidth().height(140.dp),
            )
            Text(now.book?.title ?: "", color = Color.White, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(now.chapterTitles.getOrNull(now.currentChapter) ?: "", color = KbPalette.Gold, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (controls) {
                Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = vm::skipBack) { Text("↺${settings.rewindSeconds}", color = Color.White) }
                    PlayPauseButton(now.narration.playing, 72.dp, onClick = vm::toggle)
                    TextButton(onClick = vm::skipForward) { Text("${settings.forwardSeconds}↻", color = Color.White) }
                }
                AmbientChip(settings, vm::updateSettings)
                TextButton(onClick = onExit) { Text(stringResource(R.string.mode_exit), color = Color.White) }
            }
        }
    }
}

// ---------------------------------------------------------------- Sonidos ambientales

@Composable
fun ambientLabel(name: String): String = stringResource(
    when (name) {
        "RAIN" -> R.string.amb_rain; "FOREST" -> R.string.amb_forest; "OCEAN" -> R.string.amb_ocean; "WIND" -> R.string.amb_wind
        "FIREPLACE" -> R.string.amb_fireplace; "RIVER" -> R.string.amb_river; "NIGHT" -> R.string.amb_night
        "WHITE_NOISE" -> R.string.amb_white; "PINK_NOISE" -> R.string.amb_pink; else -> R.string.amb_off
    },
)

/** Chip "Ambiente": elegir sonido de fondo y su volumen (independiente de la narración). */
@Composable
fun AmbientChip(settings: Settings, onChange: ((Settings) -> Settings) -> Unit) {
    var open by remember { mutableStateOf(false) }
    FilterChip(
        selected = settings.ambient.isNotEmpty(), onClick = { open = true },
        label = { Text(if (settings.ambient.isEmpty()) stringResource(R.string.amb_chip) else "♪ " + ambientLabel(settings.ambient)) },
    )
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(stringResource(R.string.amb_title)) },
        text = {
            Column {
                LazyColumn(Modifier.height(260.dp)) {
                    items(listOf("") + com.castrolabs.kbplaybook.core.audio.AmbientKind.entries.map { it.name }) { n ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onChange { it.copy(ambient = n) } }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            androidx.compose.material3.RadioButton(selected = settings.ambient == n, onClick = { onChange { it.copy(ambient = n) } })
                            Text(ambientLabel(n), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
                Text(stringResource(R.string.amb_volume), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                androidx.compose.material3.Slider(
                    value = settings.ambientVolume, onValueChange = { v -> onChange { it.copy(ambientVolume = v) } },
                    enabled = settings.ambient.isNotEmpty(),
                )
                Text(stringResource(R.string.amb_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.amb_done)) } },
    )
}
