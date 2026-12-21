package com.castrolabs.kbplaybook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Slider
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.testTag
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.castrolabs.kbplaybook.R
import com.castrolabs.kbplaybook.core.design.KbPalette
import com.castrolabs.kbplaybook.core.design.LocalReduceMotion
import com.castrolabs.kbplaybook.library.BookCover
import com.castrolabs.kbplaybook.library.authorsOf
import com.castrolabs.kbplaybook.narration.NowPlaying
import com.castrolabs.kbplaybook.narration.PlaybackManager
import com.castrolabs.kbplaybook.narration.SleepTimer
import com.castrolabs.kbplaybook.settings.ListeningMode

@Composable
fun PlayerScreen(vm: PlayerViewModel, onClose: () -> Unit, onOpenVoiceLab: () -> Unit) {
    val now by vm.now.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val toast by vm.toast.collectAsStateWithLifecycle()
    val book = now.book
    var sheet by remember { mutableStateOf<PlayerSheet?>(null) }
    var recapDismissed by remember(book?.id) { mutableStateOf(false) }
    // Mostrar el texto que se está leyendo (en lugar de la portada). Recordado mientras viva la pantalla.
    var showText by rememberSaveable { mutableStateOf(true) }
    val tint = rememberCoverTint(book?.coverPath, settings.dynamicCoverBackground, MaterialTheme.colorScheme.surfaceVariant)
    val context = LocalContext.current
    LaunchedEffect(toast) {
        if (toast != null) { android.widget.Toast.makeText(context, R.string.player_bookmark_added, android.widget.Toast.LENGTH_SHORT).show(); vm.consumeToast() }
    }

    val mode = settings.listeningMode
    if (book != null || now.segments.isNotEmpty()) {
        when (mode) {
            ListeningMode.DRIVE -> { DriveModeScreen(vm, now, settings) { vm.setMode(ListeningMode.NORMAL) }; return }
            ListeningMode.IMMERSIVE -> { ImmersiveScreen(vm, now, settings) { vm.setMode(ListeningMode.NORMAL) }; return }
            else -> Unit
        }
    }

    Box(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(tint, MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.background)))
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val landscape = maxWidth > maxHeight
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val closeLabel = stringResource(R.string.a11y_close_player)
                    TextButton(onClick = onClose, modifier = Modifier.semantics { contentDescription = closeLabel }) { Text("⌄", style = MaterialTheme.typography.headlineSmall) }
                    Text(stringResource(R.string.player_now_playing).uppercase(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                    TextButton(onClick = vm::toggleFavorite, enabled = book != null) { Text(if (book?.favorite == true) "★" else "☆", color = KbPalette.Gold, style = MaterialTheme.typography.headlineSmall) }
                }
                if (book == null && now.segments.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(stringResource(R.string.player_empty), style = MaterialTheme.typography.bodyLarge) }
                    return@Column
                }
                val controls: @Composable () -> Unit = {
                    LowPowerSuggestion(vm, now)
                    if (!recapDismissed) ResumeRecapBanner(now, onRecap = { recapDismissed = true; vm.buildRecap(com.castrolabs.kbplaybook.engine.summary.RecapScope.LISTENED) }) { recapDismissed = true }
                    Controls(vm, now, settings.rewindSeconds, settings.forwardSeconds, onOpenVoiceLab) { sheet = it }
                    when (mode) {
                        ListeningMode.WALK -> WalkBanner(settings) { v -> vm.updateSettings { it.copy(walkAutoResume = v) } }
                        ListeningMode.SLEEP -> SleepPanel(vm, now, settings)
                        else -> Unit
                    }
                }
                if (mode == ListeningMode.STUDY) {
                    if (landscape) {
                        Row(Modifier.fillMaxSize().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                            Column(Modifier.weight(0.4f).verticalScroll(rememberScrollState())) { Details(vm, now) { sheet = PlayerSheet.CHAPTERS }; controls() }
                            StudyPanel(vm, now, Modifier.weight(0.6f).fillMaxSize())
                        }
                    } else {
                        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                            Text(book?.title ?: "", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            ChapterCard(now) { sheet = PlayerSheet.CHAPTERS }
                            BookSeekBar(vm, now)
                            controls()
                            StudyPanel(vm, now, Modifier.fillMaxWidth().weight(1f))
                        }
                    }
                } else if (landscape) {
                    Row(Modifier.fillMaxSize().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        Column(Modifier.weight(0.42f)) {
                            CoverTextToggle(now, showText) { showText = it }
                            if (showText && !now.isAudioBook) LiveTextPanel(vm, now, Modifier.fillMaxWidth().weight(1f))
                            else CoverAndVisualizer(vm, now, settings, Modifier.fillMaxWidth())
                        }
                        Column(Modifier.weight(0.58f).verticalScroll(rememberScrollState())) { Details(vm, now) { sheet = PlayerSheet.CHAPTERS }; controls() }
                    }
                } else {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        CoverTextToggle(now, showText) { showText = it }
                        if (showText && !now.isAudioBook) LiveTextPanel(vm, now, Modifier.fillMaxWidth().height(340.dp))
                        else CoverAndVisualizer(vm, now, settings, Modifier.widthIn(max = 320.dp).fillMaxWidth())
                        Details(vm, now) { sheet = PlayerSheet.CHAPTERS }
                        controls()
                        Spacer(Modifier.height(24.dp))
                    }
                }
            }
        }
    }
    RecapSheet(vm)
    when (sheet) {
        PlayerSheet.CHAPTERS -> ChaptersSheet(now, onPick = { vm.goToChapter(it); sheet = null }) { sheet = null }
        PlayerSheet.BOOKMARKS -> BookmarksSheet(vm) { sheet = null }
        null -> Unit
    }
}

private enum class PlayerSheet { CHAPTERS, BOOKMARKS }

@Composable
private fun CoverAndVisualizer(vm: PlayerViewModel, now: NowPlaying, settings: com.castrolabs.kbplaybook.settings.Settings, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        now.book?.let { b ->
            Box(Modifier.fillMaxWidth(0.82f).aspectRatio(2f / 3f).shadow(24.dp, RoundedCornerShape(12.dp))) { BookCover(b, Modifier.fillMaxSize()) }
        }
        Spacer(Modifier.height(12.dp))
        val vizColor = if (settings.visualizerColor != 0L) Color(settings.visualizerColor) else MaterialTheme.colorScheme.primary
        AudioVisualizer(
            pcm = vm.playback.pcm,
            style = if (settings.listeningMode == ListeningMode.WALK || settings.listeningMode == ListeningMode.SLEEP) com.castrolabs.kbplaybook.settings.VisualizerStyle.OFF else settings.visualizer,
            active = now.narration.playing, color = vizColor,
            intensity = settings.visualizerIntensity, sensitivity = settings.visualizerSensitivity, smoothing = settings.visualizerSmoothing,
            onActiveChange = vm::setVisualizerActive,
            modifier = Modifier.fillMaxWidth().height(if (settings.visualizer in setOf(com.castrolabs.kbplaybook.settings.VisualizerStyle.CIRCULAR, com.castrolabs.kbplaybook.settings.VisualizerStyle.RING)) 120.dp else 56.dp),
        )
    }
}

@Composable
private fun Details(vm: PlayerViewModel, now: NowPlaying, onChapters: () -> Unit) {
    val book = now.book
    Column(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(book?.title ?: stringResource(R.string.player_sample), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        book?.let { Text(authorsOf(it), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center) }
        Text(
            if (now.isAudioBook) stringResource(R.string.player_audiobook) else if (now.narrator.isNotBlank()) stringResource(R.string.player_narrated_by, now.narrator) else "",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline,
        )
        ChapterCard(now, onChapters)
        BookSeekBar(vm, now)
        when {
            now.narration.error == PlaybackManager.NO_VOICE -> Text(stringResource(R.string.player_no_voice), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            now.narration.error != null -> Text(stringResource(R.string.lab_status_error, now.narration.error!!), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            now.narration.buffering -> Text(stringResource(R.string.lab_status_buffering), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (now.sleep != SleepTimer.Off) {
            Text(
                if (now.sleep == SleepTimer.EndOfChapter) stringResource(R.string.player_sleep_chapter_on) else stringResource(R.string.player_sleep_in, formatTime(now.sleepRemainingMs)),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/** Dónde va la lectura: «Capítulo X de N», título grande, párrafo y progreso del capítulo. Tocar abre la lista de capítulos. */
@Composable
private fun ChapterCard(now: NowPlaying, onChapters: () -> Unit) {
    val title = now.chapterTitles.getOrNull(now.currentChapter) ?: return
    val total = now.chapterTitles.size
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier.fillMaxWidth().padding(top = 12.dp)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), shape)
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), shape)
            .clickable(onClickLabel = stringResource(R.string.player_chapters), onClick = onChapters)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("chapter_card"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.player_chapter_of, now.currentChapter + 1, total).uppercase(),
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            if (!now.isAudioBook && now.segments.isNotEmpty()) {
                // Primer fragmento y cantidad de fragmentos de cada capítulo (se calcula una vez por libro).
                val spans = remember(now.segments) {
                    val m = HashMap<Int, IntArray>()
                    now.segments.forEachIndexed { i, sg -> m.getOrPut(sg.position.chapterIndex) { intArrayOf(i, 0) }[1]++ }
                    m
                }
                val cur = now.segments.getOrNull(now.narration.currentIndex)
                val span = cur?.let { spans[it.position.chapterIndex] }
                if (span != null) {
                    Text(stringResource(R.string.player_paragraph_of, now.narration.currentIndex - span[0] + 1, span[1]), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        val chapterP = if (now.chapterTotalMs > 0) (now.chapterElapsedMs.toFloat() / now.chapterTotalMs).coerceIn(0f, 1f) else 0f
        LinearProgressIndicator(progress = { chapterP }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(4.dp))
        Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
            Text(formatTime(now.chapterElapsedMs), style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.weight(1f))
            Text("−" + formatTime((now.chapterTotalMs - now.chapterElapsedMs).coerceAtLeast(0)) + if (now.estimated) " ≈" else "", style = MaterialTheme.typography.labelSmall)
        }
    }
}

/**
 * Barra de desplazamiento del libro completo: se arrastra a cualquier punto; mientras se arrastra muestra
 * el capítulo y el tiempo de destino, y al soltar salta ahí.
 */
@Composable
private fun BookSeekBar(vm: PlayerViewModel, now: NowPlaying) {
    val seekLabel = stringResource(R.string.player_book_bar)
    val current = if (now.totalMs > 0) (now.elapsedMs.toFloat() / now.totalMs).coerceIn(0f, 1f) else 0f
    var drag by remember { mutableStateOf<Float?>(null) }
    val shown = drag ?: current
    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Text(
            stringResource(R.string.player_book_bar), style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Slider(
            value = shown,
            onValueChange = { drag = it },
            onValueChangeFinished = { drag?.let(vm::seekToFraction); drag = null },
            enabled = now.totalMs > 0,
            modifier = Modifier.fillMaxWidth().testTag("book_seek").semantics { contentDescription = seekLabel },
        )
        val d = drag
        if (d != null) {
            val ch = vm.chapterAtFraction(d)
            Text(
                stringResource(R.string.player_seek_preview, ch + 1, now.chapterTitles.getOrNull(ch).orEmpty(), formatTime((d * now.totalMs).toLong())),
                style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        } else {
            Row(Modifier.fillMaxWidth()) {
                Text(formatTime(now.elapsedMs), style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.weight(1f))
                Text(
                    stringResource(if (now.estimated) R.string.player_book_progress_est else R.string.player_book_progress, (current * 100).toInt(), formatTime((now.totalMs - now.elapsedMs).coerceAtLeast(0))),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Alterna entre la portada y el texto que se está leyendo (solo libros narrados). */
@Composable
private fun CoverTextToggle(now: NowPlaying, showText: Boolean, onChange: (Boolean) -> Unit) {
    if (now.isAudioBook || now.segments.isEmpty()) return
    Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = !showText, onClick = { onChange(false) }, label = { Text(stringResource(R.string.player_show_cover)) })
        FilterChip(selected = showText, onClick = { onChange(true) }, label = { Text(stringResource(R.string.player_show_text)) }, modifier = Modifier.testTag("show_text"))
    }
}

/**
 * Texto del capítulo con el párrafo que se está leyendo resaltado y centrado; sigue la lectura sola.
 * Tocar un párrafo salta ahí. Si se desplaza a mano, deja de seguir hasta tocar «Volver a la lectura».
 */
@Composable
private fun LiveTextPanel(vm: PlayerViewModel, now: NowPlaying, modifier: Modifier) {
    val current = now.narration.currentIndex
    val chapter = now.segments.getOrNull(current)?.position?.chapterIndex ?: now.currentChapter
    val rows = remember(now.segments, chapter) { now.segments.withIndex().filter { it.value.position.chapterIndex == chapter } }
    val list = rememberLazyListState()
    val reduce = LocalReduceMotion.current
    var follow by remember { mutableStateOf(true) }
    val dragging by list.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(dragging) { if (dragging) follow = false }
    LaunchedEffect(current, follow, rows) {
        val i = rows.indexOfFirst { it.index == current }
        if (follow && i >= 0) {
            val offset = -list.layoutInfo.viewportSize.height / 4
            if (reduce) list.scrollToItem(i, offset) else list.animateScrollToItem(i, offset)
        }
    }
    val shape = RoundedCornerShape(14.dp)
    Box(modifier.background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), shape).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)) {
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 10.dp).testTag("live_text"), state = list) {
            item { Spacer(Modifier.height(8.dp)) }
            items(rows, key = { it.index }) { (i, seg) ->
                val on = i == current
                val done = i < current
                Text(
                    seg.text,
                    style = if (on) MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold) else MaterialTheme.typography.bodyLarge,
                    color = when {
                        on -> MaterialTheme.colorScheme.onPrimary
                        done -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.fillMaxWidth()
                        .padding(vertical = 2.dp)
                        .background(if (on) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(8.dp))
                        .clickable { vm.goToSegment(i); follow = true }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .then(if (on) Modifier.testTag("reading_now") else Modifier),
                )
            }
            item { Spacer(Modifier.height(120.dp)) }
        }
        if (!follow) {
            AssistChip(
                onClick = { follow = true },
                label = { Text(stringResource(R.string.player_back_to_reading)) },
                modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp),
            )
        }
    }
}

@Composable
private fun Controls(vm: PlayerViewModel, now: NowPlaying, rewind: Int, forward: Int, onOpenVoiceLab: () -> Unit, onSheet: (PlayerSheet) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        RoundControl("⏮", stringResource(R.string.player_prev_chapter), vm::previousChapter)
        RoundControl("↺$rewind", stringResource(R.string.player_rewind, rewind), vm::skipBack)
        PlayPauseButton(now.narration.playing, 76.dp, onClick = vm::toggle)
        RoundControl("$forward↻", stringResource(R.string.player_forward, forward), vm::skipForward)
        RoundControl("⏭", stringResource(R.string.player_next_chapter), vm::nextChapter)
    }
    var speedMenu by remember { mutableStateOf(false) }
    var sleepMenu by remember { mutableStateOf(false) }
    val settings by vm.settings.collectAsStateWithLifecycle()
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        Box {
            AssistChip(onClick = { speedMenu = true }, label = { Text("%.2f×".format(settings.playbackSpeed)) })
            DropdownMenu(speedMenu, onDismissRequest = { speedMenu = false }) {
                listOf(0.75f, 0.9f, 1f, 1.1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f).forEach { s ->
                    DropdownMenuItem(text = { Text("%.2f×".format(s)) }, onClick = { vm.setSpeed(s); speedMenu = false })
                }
            }
        }
        Box {
            AssistChip(onClick = { sleepMenu = true }, label = { Text(stringResource(R.string.player_sleep)) })
            DropdownMenu(sleepMenu, onDismissRequest = { sleepMenu = false }) {
                listOf(10, 15, 30, 45, 60, 90).forEach { m -> DropdownMenuItem(text = { Text(stringResource(R.string.player_sleep_min, m)) }, onClick = { vm.sleepMinutes(m); sleepMenu = false }) }
                DropdownMenuItem(text = { Text(stringResource(R.string.player_sleep_chapter)) }, onClick = { vm.sleepEndOfChapter(); sleepMenu = false })
                DropdownMenuItem(text = { Text(stringResource(R.string.player_sleep_off)) }, onClick = { vm.cancelSleep(); sleepMenu = false })
            }
        }
        AssistChip(onClick = vm::addBookmark, enabled = now.book != null, label = { Text(stringResource(R.string.player_add_bookmark)) })
        AssistChip(onClick = { onSheet(PlayerSheet.BOOKMARKS) }, enabled = now.book != null, label = { Text(stringResource(R.string.player_bookmarks)) })
        AssistChip(onClick = { onSheet(PlayerSheet.CHAPTERS) }, enabled = now.chapterTitles.isNotEmpty(), label = { Text(stringResource(R.string.player_chapters)) })
        if (!now.isAudioBook && now.book != null) AssistChip(onClick = { vm.buildRecap(com.castrolabs.kbplaybook.engine.summary.RecapScope.LISTENED) }, label = { Text(stringResource(R.string.recap_short)) })
        ModeChip(settings.listeningMode, vm::setMode)
        AmbientChip(settings, vm::updateSettings)
        VoiceCommandChip(vm, settings)
        if (!now.isAudioBook) AssistChip(onClick = onOpenVoiceLab, label = { Text(stringResource(R.string.player_voice)) })
    }
}

@Composable
private fun RoundControl(glyph: String, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(52.dp).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f), RoundedCornerShape(26.dp))
            .clickable(onClickLabel = label, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Text(glyph, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChaptersSheet(now: NowPlaying, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            itemsIndexed(now.chapterTitles) { i, t ->
                Text(
                    "${i + 1}. $t", style = MaterialTheme.typography.bodyLarge,
                    color = if (i == now.currentChapter) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth().clickable { onPick(i) }.padding(horizontal = 20.dp, vertical = 12.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BookmarksSheet(vm: PlayerViewModel, onDismiss: () -> Unit) {
    val marks by vm.bookmarks.collectAsStateWithLifecycle()
    ModalBottomSheet(onDismissRequest = onDismiss) {
        if (marks.isEmpty()) Text(stringResource(R.string.player_no_bookmarks), Modifier.padding(20.dp))
        LazyColumn(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            itemsIndexed(marks) { _, m ->
                Row(Modifier.fillMaxWidth().clickable { vm.openBookmark(m); onDismiss() }.padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(m.label ?: stringResource(R.string.player_bookmark_chapter, m.chapter + 1), style = MaterialTheme.typography.titleMedium)
                        m.excerpt?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                    }
                    OutlinedButton(onClick = { vm.deleteBookmark(m) }) { Text("✕") }
                }
            }
        }
    }
}

/**
 * Fase 9.1: con el teléfono caliente, si el usuario eligió una voz de bajo consumo distinta de la actual, se la
 * sugiere. El cambio solo ocurre si el usuario toca "Cambiar"; "Ahora no" la oculta hasta que se enfríe.
 */
@Composable
private fun LowPowerSuggestion(vm: PlayerViewModel, now: NowPlaying) {
    val level by vm.thermal.collectAsStateWithLifecycle()
    var dismissed by rememberSaveable { mutableStateOf(false) }
    if (level < com.castrolabs.kbplaybook.narration.ThermalLevel.MODERATE) { dismissed = false; return }
    val low = vm.lowPowerVoiceId() ?: return
    val book = now.book ?: return
    if (dismissed || now.isAudioBook || !now.narration.playing || (book.voiceId ?: vm.mainVoiceId()) == low) return
    val voice = com.castrolabs.kbplaybook.engine.voicepack.VoiceCatalog.voice(low) ?: return
    androidx.compose.material3.Surface(
        color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).testTag("low_power_suggestion"),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(stringResource(R.string.low_power_suggest, thermalLabel(level), voice.displayName), style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { dismissed = true; vm.switchToLowPower() }) { Text(stringResource(R.string.low_power_switch)) }
                TextButton(onClick = { dismissed = true }) { Text(stringResource(R.string.low_power_dismiss)) }
            }
        }
    }
}
