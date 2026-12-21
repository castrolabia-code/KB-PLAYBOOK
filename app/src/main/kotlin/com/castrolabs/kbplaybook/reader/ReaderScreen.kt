package com.castrolabs.kbplaybook.reader

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.castrolabs.kbplaybook.R
import com.castrolabs.kbplaybook.core.database.ReaderMarkEntity
import com.castrolabs.kbplaybook.core.database.ReaderMarkKind
import com.castrolabs.kbplaybook.engine.text.ReaderDocument
import com.castrolabs.kbplaybook.engine.text.ReaderPage
import com.castrolabs.kbplaybook.engine.text.ReaderPaginator
import com.castrolabs.kbplaybook.engine.text.ReaderPosition
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Texto elegido en la página (siempre dentro de un párrafo). */
private data class Selection(val chapter: Int, val paragraph: Int, val start: Int, val end: Int)

/** Cómo se dibujó cada tramo de la página, para saber qué letra se tocó. */
private class SliceHit(val paragraph: Int, val start: Int, var bounds: Rect = Rect.Zero, var layout: TextLayoutResult? = null)

/**
 * Lector a pantalla completa. Tocar los bordes pasa de página (también deslizar), tocar el centro muestra u oculta los
 * controles, mantener apretado el texto elige la oración para resaltar, anotar, copiar o escuchar desde ahí.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(vm: ReaderViewModel, bookId: String, onClose: () -> Unit, onListen: () -> Unit) {
    LaunchedEffect(bookId) { vm.open(bookId) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val colors = readerColors(prefs.effectiveTheme(androidx.compose.foundation.isSystemInDarkTheme()))
    val view = LocalView.current
    ReaderWindowEffects(prefs)
    DisposableEffect(prefs.keepScreenOn) {
        view.keepScreenOn = prefs.keepScreenOn
        onDispose { view.keepScreenOn = false }
    }
    BackHandler(onBack = onClose)

    Box(Modifier.fillMaxSize().background(colors.background).testTag("reader")) {
        val doc = ui.doc
        when {
            ui.error != null -> Message(stringResource(R.string.reader_error, ui.error.orEmpty()), colors, onClose)
            ui.loading || doc == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = colors.accent) }
            ui.pdf != null && ui.pdfPagesMode -> PdfPagesView(vm, ui, colors, onClose, onListen)
            else -> TextReader(vm, ui, doc, prefs, colors, onClose, onListen)
        }
        // Filtro de luz cálida por encima de todo (no recibe toques).
        if (prefs.warmth > 0f) Box(Modifier.fillMaxSize().background(Color(0xFFFF8F00).copy(alpha = prefs.warmth * 0.45f)))
    }
}

@Composable
private fun Message(text: String, colors: ReaderColors, onClose: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text, color = colors.text, style = MaterialTheme.typography.bodyLarge)
        TextButton(onClick = onClose) { Text(stringResource(R.string.reader_close), color = colors.accent) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TextReader(vm: ReaderViewModel, ui: ReaderUi, doc: ReaderDocument, prefs: ReaderPrefs, colors: ReaderColors, onClose: () -> Unit, onListen: () -> Unit) {
    val marks by vm.marks.collectAsStateWithLifecycle()
    val density = LocalDensity.current
    val resolver = LocalFontFamilyResolver.current
    val direction = LocalLayoutDirection.current
    val styles = remember(prefs, colors) { ReaderStyles(prefs, colors) }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current

    // Los controles se ven al abrir el libro; tocar el centro los oculta (salvo que estén fijados).
    var chrome by rememberSaveable { mutableStateOf(true) }
    var sheet by remember { mutableStateOf<ReaderSheet?>(null) }
    var selection by remember { mutableStateOf<Selection?>(null) }
    var editing by remember { mutableStateOf<ReaderMarkEntity?>(null) }
    var noteFor by remember { mutableStateOf<Selection?>(null) }
    // Pager visible (lo usan los controles que están fuera del contenido de la página).
    var pagerRef by remember { mutableStateOf<PagerState?>(null) }
    // Medidor propio para paginar en segundo plano.
    val measurer = remember(resolver, density, direction) { TextMeasurer(resolver, density, direction, 0) }

    val showChrome = (chrome || prefs.pinControls) && selection == null
    ImmersiveEffect(hide = prefs.immersive && !showChrome && sheet == null)

    Column(Modifier.fillMaxSize().windowInsetsPadding(readerInsets())) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val marginPx = with(density) { prefs.marginDp.dp.roundToPx() }
            val topPx = with(density) { 20.dp.roundToPx() }
            val widthPx = constraints.maxWidth - 2 * marginPx
            val heightPx = (constraints.maxHeight - 2 * topPx).toFloat()
            val gapPx = with(density) { styles.paragraphGapDp.dp.toPx() }
            val key = "$widthPx|$heightPx|${prefs.fontSizeSp}|${prefs.lineSpacing}|${prefs.font}|${prefs.bold}|${prefs.letterSpacing}|" +
                "${prefs.paragraphSpacing}|${prefs.indent}|${density.density}|${density.fontScale}"
            LaunchedEffect(key, doc) {
                if (widthPx > 0 && heightPx > 0) {
                    vm.paginate(key, ComposeTextLayouter(measurer, styles, widthPx, with(density) { 28.dp.toPx() }), heightPx, gapPx)
                }
            }
            val pages = ui.pages
            if (pages.isEmpty() && !ui.paginating && ui.pagesKey == key) {
                // Ya se paginó y no hay nada (libro sin texto): un aviso en lugar de esperar para siempre.
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { Text(stringResource(R.string.reader_no_text), color = colors.muted) }
            } else
            // Mientras se recalculan (otra letra o tamaño de pantalla) no se muestran páginas viejas con el estilo nuevo.
            if (pages.isEmpty() || ui.paginating) {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = colors.accent)
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.reader_preparing), color = colors.muted)
                }
            } else {
                key(pages) {
                    val pager = rememberPagerState(initialPage = ReaderPaginator.pageOf(pages, ui.position).coerceIn(0, pages.lastIndex)) { pages.size }
                    LaunchedEffect(pager) { pagerRef = pager }
                    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.collect { vm.onPage(it) } }
                    val turn: (Int) -> Boolean = remember(pager, prefs.animatePages) {
                        { delta ->
                            val target = pager.currentPage + delta
                            if (selection == null && target in pages.indices) {
                                scope.launch { if (prefs.animatePages) pager.animateScrollToPage(target) else pager.scrollToPage(target) }
                                true
                            } else selection == null
                        }
                    }
                    VolumeKeysEffect(prefs.volumeKeys && sheet == null, turn)
                    HorizontalPager(pager, Modifier.fillMaxSize().testTag("reader_pager"), beyondViewportPageCount = 1) { index ->
                        PageView(
                            page = pages[index], doc = doc, styles = styles, colors = colors, marks = marks, selection = selection,
                            marginPx = marginPx, topPx = topPx,
                            onTapZone = { zone ->
                                when {
                                    selection != null -> selection = null
                                    zone == 0 || prefs.tapMode == TapMode.OFF -> if (!prefs.pinControls) chrome = !chrome
                                    zone < 0 && prefs.tapMode == TapMode.BOOK -> turn(-1)
                                    else -> turn(1)
                                }
                            },
                            onTapMark = { editing = it },
                            onLongPress = { para, char ->
                                val p = doc.chapters[pages[index].chapter].paragraphs[para]
                                val r = p.sentenceAt(char)
                                selection = Selection(pages[index].chapter, para, r.first, r.last + 1)
                            },
                        )
                    }
                }
            }
            // Marcador de la página (cinta arriba a la derecha).
            val current = pages.getOrNull(pagerRef?.currentPage ?: -1)
            if (current != null && marks.isNotEmpty() && vm.bookmarkOn(current) != null) {
                Text("🔖", Modifier.align(Alignment.TopEnd).padding(end = 12.dp).testTag("reader_ribbon"), color = colors.accent)
            }
        }
        // Pie de página: capítulo y número de página, como en un libro.
        val pages = ui.pages
        val pageIndex = pagerRef?.currentPage ?: ReaderPaginator.pageOf(pages, ui.position)
        val chapter = doc.chapters.getOrNull(ui.position.chapter)
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(chapter?.title.orEmpty(), color = colors.muted, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (prefs.showClock) Text(clockText(), color = colors.muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 10.dp))
            if (pages.isNotEmpty()) {
                Text(
                    stringResource(R.string.reader_page, pageIndex + 1, pages.size) +
                        (if (prefs.showProgress) " · " + stringResource(R.string.reader_percent, (doc.fraction(ui.position) * 100).roundToInt()) else ""),
                    color = colors.muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.testTag("reader_page_number"),
                )
            }
        }
    }

    // Aviso: lo escuchado va más adelante (o en otro lugar) que lo leído.
    ui.listenedAt?.let { pos ->
        Box(Modifier.fillMaxSize().windowInsetsPadding(readerInsets()).padding(top = if (showChrome) 64.dp else 0.dp), contentAlignment = Alignment.TopCenter) {
            Row(
                Modifier.padding(12.dp).background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.reader_listened_at, doc.chapters.getOrNull(pos.chapter)?.title.orEmpty()), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f, fill = false))
                TextButton(onClick = { goTo(vm, ui, pos, scope, pagerRef) }, modifier = Modifier.testTag("reader_go_listened")) { Text(stringResource(R.string.reader_go)) }
                TextButton(onClick = vm::dismissListened) { Text(stringResource(R.string.reader_not_now)) }
            }
        }
    }

    // Controles superpuestos (arriba y abajo): se muestran al abrir y al tocar el centro.
    run {
        val current = ui.pages.getOrNull(pagerRef?.currentPage ?: -1)
        val marked = marks.isNotEmpty() && vm.bookmarkOn(current) != null
        val chapterTitle = doc.chapters.getOrNull(current?.chapter ?: ui.position.chapter)?.title.orEmpty()
        val menu = buildList {
            add(ReaderMenuItem(stringResource(if (marked) R.string.reader_bookmark_remove else R.string.reader_bookmark_add), "reader_bookmark") {
                vm.toggleBookmark(current, excerptOf(doc, current))
            })
            if (ui.pdf != null) add(ReaderMenuItem(stringResource(R.string.reader_pdf_pages), "reader_pdf_pages") { switchToPdfPages(vm, ui, doc) })
            add(ReaderMenuItem(stringResource(if (prefs.pinControls) R.string.reader_unpin_controls else R.string.reader_pin_controls), "reader_pin") {
                vm.updatePrefs { it.copy(pinControls = !it.pinControls) }
            })
        }
        ReaderChromeOverlay(
            visible = showChrome, title = ui.book?.title.orEmpty(), subtitle = chapterTitle,
            onBack = onClose, onSettings = { sheet = ReaderSheet.SETTINGS }, menu = menu,
        ) {
            var drag by remember { mutableFloatStateOf(-1f) }
            val progressLabel = stringResource(R.string.reader_progress)
            val fraction = if (drag >= 0f) drag else doc.fraction(ui.position)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.reader_percent, (fraction * 100).roundToInt()),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(end = 8.dp),
                )
                Slider(
                    value = fraction, onValueChange = { drag = it },
                    onValueChangeFinished = { if (drag >= 0f) goTo(vm, ui, doc.positionAt(drag), scope, pagerRef); drag = -1f },
                    modifier = Modifier.weight(1f).semantics { contentDescription = progressLabel }.testTag("reader_progress"),
                )
                Text(
                    minutesLeft(doc, ui.position)?.let { stringResource(R.string.reader_minutes_left, it) }.orEmpty(),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp),
                )
            }
            ReaderActionRow {
                ReaderAction("☰", stringResource(R.string.reader_contents_short), "reader_contents") { sheet = ReaderSheet.CONTENTS }
                ReaderAction("🔖", stringResource(R.string.reader_marks_short), "reader_marks", highlighted = marked) { sheet = ReaderSheet.BOOKMARKS }
                ReaderAction("⌕", stringResource(R.string.reader_search_short), "reader_search") { sheet = ReaderSheet.SEARCH }
                ReaderAction("▶", stringResource(R.string.reader_listen_here), "reader_listen", highlighted = true) { vm.listenFrom(current?.start ?: ui.position); onListen() }
                ReaderAction("Aa", stringResource(R.string.reader_settings_short), "reader_quick_settings") { sheet = ReaderSheet.SETTINGS }
            }
        }
    }

    // Barra de la selección: resaltar, nota, copiar, compartir, escuchar, ampliar.
    selection?.let { sel ->
        val para = doc.chapters[sel.chapter].paragraphs[sel.paragraph]
        val overlapping = marks.firstOrNull { it.kind == ReaderMarkKind.HIGHLIGHT && it.chapter == sel.chapter && it.paragraph == sel.paragraph && it.startChar < sel.end && it.endChar > sel.start }
        Box(Modifier.fillMaxSize().windowInsetsPadding(readerInsets()), contentAlignment = Alignment.BottomCenter) {
            Column(
                Modifier.padding(10.dp).background(MaterialTheme.colorScheme.surface, RoundedCornerShape(18.dp)).padding(10.dp).testTag("reader_selection"),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    colors.highlights.forEachIndexed { i, c ->
                        val name = stringResource(HIGHLIGHT_NAMES[i])
                        Box(
                            Modifier.size(48.dp).clickable(role = Role.Button) {
                                vm.highlight(sel.chapter, sel.paragraph, sel.start, sel.end, i, null); selection = null
                            }.semantics { contentDescription = name }.testTag("reader_color_$i"),
                            contentAlignment = Alignment.Center,
                        ) { Box(Modifier.size(30.dp).background(c.copy(alpha = 1f), CircleShape)) }
                    }
                    Spacer(Modifier.weight(1f))
                    ChromeButton("✕", stringResource(R.string.reader_close_selection), { selection = null })
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    TextButton(onClick = { selection = sel.copy(start = para.previousSentenceStart(sel.start)) }) { Text("‹ " + stringResource(R.string.reader_extend_back)) }
                    TextButton(onClick = { selection = sel.copy(end = para.nextSentenceEnd(sel.end)) }, modifier = Modifier.testTag("reader_extend")) { Text(stringResource(R.string.reader_extend) + " ›") }
                    TextButton(onClick = { noteFor = sel }, modifier = Modifier.testTag("reader_note")) { Text(stringResource(R.string.reader_note)) }
                    TextButton(onClick = { copy(ctx, para.text.substring(sel.start, sel.end)); selection = null }) { Text(stringResource(R.string.reader_copy)) }
                    TextButton(onClick = { share(ctx, para.text.substring(sel.start, sel.end), ui.book?.title.orEmpty()); selection = null }) { Text(stringResource(R.string.reader_share)) }
                    TextButton(onClick = { vm.listenFrom(ReaderPosition(sel.chapter, sel.paragraph, sel.start)); selection = null; onListen() }) { Text("▶ " + stringResource(R.string.reader_listen)) }
                    if (overlapping != null) TextButton(onClick = { vm.deleteMark(overlapping.id); selection = null }) { Text(stringResource(R.string.reader_remove_highlight)) }
                }
            }
        }
    }

    noteFor?.let { sel ->
        NoteDialog(initial = "", onDismiss = { noteFor = null }, onSave = { text -> vm.highlight(sel.chapter, sel.paragraph, sel.start, sel.end, 0, text); noteFor = null; selection = null })
    }
    editing?.let { m ->
        MarkDialog(m, colors, onDismiss = { editing = null }, onSave = { note, color -> vm.updateMark(m, note, color); editing = null }, onDelete = { vm.deleteMark(m.id); editing = null })
    }

    when (sheet) {
        ReaderSheet.CONTENTS -> ModalBottomSheet(onDismissRequest = { sheet = null }) {
            ContentsSheet(doc, ui, marks, 0, onGo = { pos -> sheet = null; chrome = false; goTo(vm, ui, pos, scope, pagerRef) }, onDelete = { vm.deleteMark(it.id) })
        }
        ReaderSheet.BOOKMARKS -> ModalBottomSheet(onDismissRequest = { sheet = null }) {
            ContentsSheet(doc, ui, marks, 1, onGo = { pos -> sheet = null; chrome = false; goTo(vm, ui, pos, scope, pagerRef) }, onDelete = { vm.deleteMark(it.id) })
        }
        ReaderSheet.SEARCH -> ModalBottomSheet(onDismissRequest = { sheet = null }) {
            SearchSheet(vm, onGo = { pos -> sheet = null; chrome = false; goTo(vm, ui, pos, scope, pagerRef) })
        }
        ReaderSheet.SETTINGS -> ModalBottomSheet(onDismissRequest = { sheet = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) { ReaderSettingsSheet(prefs, ReaderSettingsMode.TEXT, vm::updatePrefs) }
        null -> Unit
    }
}

private enum class ReaderSheet { CONTENTS, BOOKMARKS, SEARCH, SETTINGS }

private val HIGHLIGHT_NAMES = listOf(R.string.reader_color_yellow, R.string.reader_color_green, R.string.reader_color_blue, R.string.reader_color_pink)

private fun goTo(vm: ReaderViewModel, ui: ReaderUi, pos: ReaderPosition, scope: kotlinx.coroutines.CoroutineScope, pager: PagerState?) {
    vm.jumpTo(pos)
    if (pager == null) return
    scope.launch { pager.scrollToPage(ReaderPaginator.pageOf(ui.pages, pos).coerceIn(0, (ui.pages.size - 1).coerceAtLeast(0))) }
}

private fun switchToPdfPages(vm: ReaderViewModel, ui: ReaderUi, doc: ReaderDocument) {
    // Sin correspondencia exacta entre el texto extraído y las páginas: se va a la página proporcional.
    val count = PdfPageCount.cached(ui.pdf)
    if (count > 0) vm.onPdfPage((doc.fraction(ui.position) * (count - 1)).roundToInt())
    vm.setPdfPagesMode(true)
}

private fun excerptOf(doc: ReaderDocument, page: ReaderPage?): String {
    val s = page?.slices?.firstOrNull() ?: return ""
    val text = doc.chapters.getOrNull(page.chapter)?.paragraphs?.getOrNull(s.paragraph)?.text ?: return ""
    return text.substring(s.start, s.end)
}

/** Minutos para terminar el capítulo, a 230 palabras por minuto (lectura en voz baja promedio). */
private fun minutesLeft(doc: ReaderDocument, pos: ReaderPosition): Int? {
    val ch = doc.chapters.getOrNull(pos.chapter) ?: return null
    val left = (ch.chars - ch.offsetOf(pos)).coerceAtLeast(0)
    val words = left / 6.0
    return (words / 230.0).roundToInt().coerceAtLeast(1)
}

private fun copy(ctx: Context, text: String) {
    (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("KB Playbook", text))
    Toast.makeText(ctx, ctx.getString(R.string.reader_copied), Toast.LENGTH_SHORT).show()
}

private fun share(ctx: Context, text: String, title: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "«$text»\n— $title")
    ctx.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Composable
private fun ChromeButton(glyph: String, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.size(48.dp).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Text(glyph, style = MaterialTheme.typography.titleMedium) }
}

/** Una página: título del capítulo (si empieza ahí) y los tramos de párrafo, con resaltados y selección. */
@Composable
private fun PageView(
    page: ReaderPage, doc: ReaderDocument, styles: ReaderStyles, colors: ReaderColors, marks: List<ReaderMarkEntity>, selection: Selection?,
    marginPx: Int, topPx: Int, onTapZone: (Int) -> Unit, onTapMark: (ReaderMarkEntity) -> Unit, onLongPress: (paragraph: Int, char: Int) -> Unit,
) {
    val density = LocalDensity.current
    val onTap by rememberUpdatedState(onTapZone)
    val onMark by rememberUpdatedState(onTapMark)
    val onLong by rememberUpdatedState(onLongPress)
    val chapter = doc.chapters[page.chapter]
    val hits = remember(page) { page.slices.map { SliceHit(it.paragraph, it.start) } }
    var origin by remember { mutableStateOf(Offset.Zero) }
    var widthPx by remember { mutableIntStateOf(1) }
    val highlights = marks.filter { it.kind == ReaderMarkKind.HIGHLIGHT && it.chapter == page.chapter && it.pdfPage < 0 }

    fun hitTest(local: Offset): Pair<SliceHit, Int>? {
        val root = local + origin
        for (h in hits) {
            val l = h.layout ?: continue
            if (h.bounds.contains(root)) return h to (h.start + l.getOffsetForPosition(root - h.bounds.topLeft))
        }
        return null
    }

    Box(
        Modifier.fillMaxSize()
            .onGloballyPositioned { origin = it.positionInRoot(); widthPx = it.size.width }
            .pointerInput(page, highlights) {
                detectTapGestures(
                    onTap = { o ->
                        val hit = hitTest(o)
                        val mark = hit?.let { (h, c) -> highlights.firstOrNull { it.paragraph == h.paragraph && c >= it.startChar && c < it.endChar } }
                        when {
                            mark != null -> onMark(mark)
                            o.x < widthPx * 0.28f -> onTap(-1)
                            o.x > widthPx * 0.72f -> onTap(1)
                            else -> onTap(0)
                        }
                    },
                    onLongPress = { o -> hitTest(o)?.let { (h, c) -> onLong(h.paragraph, c) } },
                )
            }
            .padding(horizontal = with(density) { marginPx.toDp() }, vertical = with(density) { topPx.toDp() }),
    ) {
        Column {
            if (page.showsTitle) {
                Text(chapter.title, style = styles.title, modifier = Modifier.fillMaxWidth().padding(bottom = 28.dp))
            }
            page.slices.forEachIndexed { i, s ->
                if (i > 0) Spacer(Modifier.height(styles.paragraphGapDp.dp))
                val text = chapter.paragraphs[s.paragraph].text
                val annotated = remember(text, s, highlights, selection, colors) {
                    buildAnnotatedString {
                        append(text.substring(s.start))
                        highlights.filter { it.paragraph == s.paragraph }.forEach { m ->
                            val a = (m.startChar - s.start).coerceAtLeast(0); val b = (m.endChar - s.start).coerceAtMost(length)
                            if (a < b) addStyle(SpanStyle(background = colors.highlights.getOrElse(m.color) { colors.highlights[0] }, textDecoration = if (m.note != null) TextDecoration.Underline else null), a, b)
                        }
                        if (selection != null && selection.chapter == page.chapter && selection.paragraph == s.paragraph) {
                            val a = (selection.start - s.start).coerceAtLeast(0); val b = (selection.end - s.start).coerceAtMost(length)
                            if (a < b) addStyle(SpanStyle(background = colors.accent.copy(alpha = 0.30f)), a, b)
                        }
                    }
                }
                Text(
                    annotated,
                    style = if (s.start == 0) styles.paragraph else styles.continuation,
                    maxLines = s.lines, overflow = TextOverflow.Clip,
                    onTextLayout = { hits[i].layout = it },
                    modifier = Modifier.fillMaxWidth().onGloballyPositioned { hits[i].bounds = it.boundsInRoot() },
                )
            }
        }
    }
}

@Composable
private fun ContentsSheet(doc: ReaderDocument, ui: ReaderUi, marks: List<ReaderMarkEntity>, initialTab: Int, onGo: (ReaderPosition) -> Unit, onDelete: (ReaderMarkEntity) -> Unit) {
    var tab by remember { mutableIntStateOf(initialTab) }
    Column(Modifier.fillMaxWidth().heightIn(max = 560.dp)) {
        TabRow(selectedTabIndex = tab) {
            Tab(tab == 0, { tab = 0 }, text = { Text(stringResource(R.string.reader_contents)) })
            Tab(tab == 1, { tab = 1 }, text = { Text(stringResource(R.string.reader_marks)) }, modifier = Modifier.testTag("reader_tab_marks"))
        }
        if (tab == 0) {
            val state = rememberLazyListState(initialFirstVisibleItemIndex = ui.position.chapter.coerceAtLeast(0))
            LazyColumn(state = state) {
                itemsIndexed(doc.chapters) { i, ch ->
                    val current = i == ui.position.chapter
                    Text(
                        ch.title.ifBlank { stringResource(R.string.player_bookmark_chapter, i + 1) },
                        color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { onGo(ReaderPosition(i, 0, 0)) }.padding(horizontal = 20.dp, vertical = 12.dp),
                    )
                }
            }
        } else {
            val list = marks.filter { it.pdfPage < 0 }.sortedWith(compareBy({ it.chapter }, { it.paragraph }, { it.startChar }))
            if (list.isEmpty()) Text(stringResource(R.string.reader_empty_marks), Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            LazyColumn {
                items(list, key = { it.id }) { m ->
                    Row(Modifier.fillMaxWidth().clickable { onGo(ReaderPosition(m.chapter, m.paragraph, m.startChar)) }.padding(start = 20.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            val chTitle = doc.chapters.getOrNull(m.chapter)?.title.orEmpty()
                            Text(
                                (if (m.kind == ReaderMarkKind.BOOKMARK) "🔖 " else "▍") + chTitle + " · " + stringResource(R.string.reader_percent, (doc.fraction(ReaderPosition(m.chapter, m.paragraph, m.startChar)) * 100).roundToInt()),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            m.excerpt?.let { Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis) }
                            m.note?.let { Text("✎ $it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary) }
                        }
                        ChromeButton("✕", stringResource(R.string.reader_delete_mark), { onDelete(m) })
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun SearchSheet(vm: ReaderViewModel, onGo: (ReaderPosition) -> Unit) {
    var q by remember { mutableStateOf("") }
    val hits by vm.search.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxWidth().heightIn(max = 560.dp).padding(horizontal = 16.dp)) {
        OutlinedTextField(
            q, { q = it; vm.search(it) }, singleLine = true, label = { Text(stringResource(R.string.reader_search_hint)) },
            modifier = Modifier.fillMaxWidth().testTag("reader_search_field"),
        )
        if (q.trim().length >= 2) {
            Text(
                if (hits.isEmpty()) stringResource(R.string.reader_search_none) else stringResource(R.string.reader_search_count, hits.size),
                style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(vertical = 8.dp),
            )
        }
        LazyColumn {
            items(hits) { h ->
                val text = remember(h) {
                    buildAnnotatedString {
                        append(h.snippet)
                        val a = h.matchInSnippet.coerceIn(0, length); val b = (a + (h.end - h.position.char)).coerceAtMost(length)
                        addStyle(SpanStyle(background = Color(0x66FFD54F)), a, b)
                    }
                }
                Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { onGo(h.position) }.padding(vertical = 10.dp).testTag("reader_hit"))
                HorizontalDivider()
            }
        }
    }
}

/** Qué ajustes corresponden: el texto que se reacomoda (EPUB, TXT, texto de un PDF) o las páginas originales del PDF. */
enum class ReaderSettingsMode { TEXT, PDF_PAGES }

/**
 * Panel de ajustes del lector. Los cambios se aplican en vivo. Con [ReaderSettingsMode.PDF_PAGES] no se muestran los
 * ajustes de letra y página, que no afectan a las páginas originales del PDF.
 */
@Composable
fun ReaderSettingsSheet(prefs: ReaderPrefs, mode: ReaderSettingsMode, update: ((ReaderPrefs) -> ReaderPrefs) -> Unit) {
    val isPdf = mode == ReaderSettingsMode.PDF_PAGES
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    val colors = readerColors(prefs.effectiveTheme(systemDark))
    val styles = remember(prefs, colors) { ReaderStyles(prefs, colors) }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp).testTag("reader_settings_sheet"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (!isPdf) {
        // Vista previa con los ajustes actuales.
        Box(Modifier.fillMaxWidth().background(colors.background, RoundedCornerShape(14.dp)).border(1.dp, Color.Gray.copy(alpha = 0.4f), RoundedCornerShape(14.dp)).padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(stringResource(R.string.reader_preview_text), style = styles.paragraph, maxLines = 4, overflow = TextOverflow.Ellipsis)
        }

        Section(R.string.reader_section_text)
        Text(stringResource(R.string.reader_font_size) + " · ${prefs.fontSizeSp}", style = MaterialTheme.typography.titleSmall)
        val sizeLabel = stringResource(R.string.reader_font_size)
        Row(verticalAlignment = Alignment.CenterVertically) {
            ChromeButton("A−", stringResource(R.string.reader_smaller), { update { it.copy(fontSizeSp = it.fontSizeSp - 1) } }, Modifier.testTag("reader_smaller"))
            Slider(
                prefs.fontSizeSp.toFloat(), { v -> update { it.copy(fontSizeSp = v.roundToInt()) } },
                valueRange = ReaderPrefs.MIN_SIZE.toFloat()..ReaderPrefs.MAX_SIZE.toFloat(), steps = ReaderPrefs.MAX_SIZE - ReaderPrefs.MIN_SIZE - 1,
                modifier = Modifier.weight(1f).semantics { contentDescription = sizeLabel; stateDescription = "${prefs.fontSizeSp}" },
            )
            ChromeButton("A+", stringResource(R.string.reader_bigger), { update { it.copy(fontSizeSp = it.fontSizeSp + 1) } }, Modifier.testTag("reader_bigger"))
        }
        Text(stringResource(R.string.reader_font), style = MaterialTheme.typography.titleSmall)
        ChipRow(
            listOf(R.string.reader_font_serif, R.string.reader_font_sans, R.string.reader_font_classic, R.string.reader_font_system, R.string.reader_font_mono),
            ReaderFont.entries.indexOf(prefs.font), tag = "reader_font",
        ) { i -> update { it.copy(font = ReaderFont.entries[i]) } }
        ToggleLine(stringResource(R.string.reader_bold), prefs.bold, "reader_bold") { v -> update { it.copy(bold = v) } }
        Text(stringResource(R.string.reader_letter_spacing), style = MaterialTheme.typography.titleSmall)
        ChipRow(listOf(R.string.reader_ls_1, R.string.reader_ls_2, R.string.reader_ls_3, R.string.reader_ls_4), ReaderPrefs.LETTER_SPACINGS.indexOf(prefs.letterSpacing)) { i ->
            update { it.copy(letterSpacing = ReaderPrefs.LETTER_SPACINGS[i]) }
        }

        Section(R.string.reader_section_page)
        Text(stringResource(R.string.reader_spacing), style = MaterialTheme.typography.titleSmall)
        ChipRow(listOf(R.string.reader_spacing_1, R.string.reader_spacing_2, R.string.reader_spacing_3, R.string.reader_spacing_4), ReaderPrefs.SPACINGS.indexOf(prefs.lineSpacing), tag = "reader_spacing") { i ->
            update { it.copy(lineSpacing = ReaderPrefs.SPACINGS[i]) }
        }
        Text(stringResource(R.string.reader_paragraph_spacing), style = MaterialTheme.typography.titleSmall)
        ChipRow(listOf(R.string.reader_ps_1, R.string.reader_ps_2, R.string.reader_ps_3, R.string.reader_ps_4), ReaderPrefs.PARAGRAPH_SPACINGS.indexOf(prefs.paragraphSpacing)) { i ->
            update { it.copy(paragraphSpacing = ReaderPrefs.PARAGRAPH_SPACINGS[i]) }
        }
        Text(stringResource(R.string.reader_margins), style = MaterialTheme.typography.titleSmall)
        ChipRow(listOf(R.string.reader_margin_1, R.string.reader_margin_2, R.string.reader_margin_3, R.string.reader_margin_4), ReaderPrefs.MARGINS.indexOf(prefs.marginDp), tag = "reader_margin") { i ->
            update { it.copy(marginDp = ReaderPrefs.MARGINS[i]) }
        }
        Text(stringResource(R.string.reader_alignment), style = MaterialTheme.typography.titleSmall)
        ChipRow(listOf(R.string.reader_align_justify, R.string.reader_align_left), if (prefs.justify) 0 else 1, tag = "reader_align") { i ->
            update { it.copy(justify = i == 0) }
        }
        ToggleLine(stringResource(R.string.reader_indent), prefs.indent, "reader_indent") { v -> update { it.copy(indent = v) } }
        }

        Section(R.string.reader_section_light)
        Text(stringResource(R.string.reader_theme), style = MaterialTheme.typography.titleSmall)
        ThemeRow(prefs.theme, "reader_theme_") { t -> update { it.copy(theme = t) } }
        ToggleLine(stringResource(R.string.reader_auto_night), prefs.autoNight, "reader_auto_night") { v -> update { it.copy(autoNight = v) } }
        if (prefs.autoNight) {
            Text(stringResource(R.string.reader_night_theme), style = MaterialTheme.typography.titleSmall)
            ThemeRow(prefs.nightTheme, "reader_night_theme_", ReaderTheme.entries.filter { it.dark }) { t -> update { it.copy(nightTheme = t) } }
        }
        val systemBrightness = prefs.brightness < 0f
        ToggleLine(stringResource(R.string.reader_brightness_system), systemBrightness, "reader_brightness_system") { v ->
            update { it.copy(brightness = if (v) -1f else 0.5f) }
        }
        if (!systemBrightness) {
            val label = stringResource(R.string.reader_brightness)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("☼", Modifier.padding(end = 8.dp))
                Slider(
                    prefs.brightness, { v -> update { it.copy(brightness = v) } }, valueRange = 0.02f..1f,
                    modifier = Modifier.weight(1f).semantics { contentDescription = label; stateDescription = "${(prefs.brightness * 100).roundToInt()} %" }.testTag("reader_brightness"),
                )
            }
        }
        val warmLabel = stringResource(R.string.reader_warmth)
        Text(warmLabel + if (prefs.warmth > 0f) " · ${(prefs.warmth / 0.6f * 100).roundToInt()} %" else "", style = MaterialTheme.typography.titleSmall)
        Slider(
            prefs.warmth, { v -> update { it.copy(warmth = if (v < 0.02f) 0f else v) } }, valueRange = 0f..0.6f,
            modifier = Modifier.semantics { contentDescription = warmLabel }.testTag("reader_warmth"),
        )
        if (isPdf) ToggleLine(stringResource(R.string.reader_invert_pdf), prefs.invertPdf, "reader_invert_pdf") { v -> update { it.copy(invertPdf = v) } }

        Section(R.string.reader_section_turning)
        Text(stringResource(R.string.reader_tap_mode), style = MaterialTheme.typography.titleSmall)
        ChipRow(listOf(R.string.reader_tap_book, R.string.reader_tap_forward, R.string.reader_tap_off), TapMode.entries.indexOf(prefs.tapMode), tag = "reader_tap") { i ->
            update { it.copy(tapMode = TapMode.entries[i]) }
        }
        ToggleLine(stringResource(R.string.reader_volume_keys), prefs.volumeKeys, "reader_volume_keys") { v -> update { it.copy(volumeKeys = v) } }
        ToggleLine(stringResource(R.string.reader_animate), prefs.animatePages, "reader_animate") { v -> update { it.copy(animatePages = v) } }

        Section(R.string.reader_section_screen)
        Text(stringResource(R.string.reader_orientation), style = MaterialTheme.typography.titleSmall)
        ChipRow(listOf(R.string.reader_orientation_auto, R.string.reader_orientation_portrait, R.string.reader_orientation_landscape), ReaderOrientation.entries.indexOf(prefs.orientation), tag = "reader_orientation") { i ->
            update { it.copy(orientation = ReaderOrientation.entries[i]) }
        }
        ToggleLine(stringResource(R.string.reader_screen_on), prefs.keepScreenOn, "reader_screen_on") { v -> update { it.copy(keepScreenOn = v) } }
        ToggleLine(stringResource(R.string.reader_show_clock), prefs.showClock, "reader_show_clock") { v -> update { it.copy(showClock = v) } }
        ToggleLine(stringResource(R.string.reader_show_progress), prefs.showProgress, "reader_show_progress") { v -> update { it.copy(showProgress = v) } }

        Section(R.string.reader_section_controls)
        ToggleLine(stringResource(R.string.reader_pin_controls_option), prefs.pinControls, "reader_pin_option") { v -> update { it.copy(pinControls = v) } }
        ToggleLine(stringResource(R.string.reader_immersive), prefs.immersive, "reader_immersive") { v -> update { it.copy(immersive = v) } }

        OutlinedButton(onClick = { update { ReaderPrefs() } }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("reader_reset")) {
            Text(stringResource(R.string.reader_reset))
        }
    }
}

@Composable
private fun Section(title: Int) {
    Text(
        stringResource(title).uppercase(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 10.dp).semantics { heading() },
    )
}

private val THEME_NAMES = mapOf(
    ReaderTheme.DAY to R.string.reader_theme_day, ReaderTheme.CREAM to R.string.reader_theme_cream,
    ReaderTheme.SEPIA to R.string.reader_theme_sepia, ReaderTheme.GREEN to R.string.reader_theme_green,
    ReaderTheme.GRAY to R.string.reader_theme_gray, ReaderTheme.NIGHT to R.string.reader_theme_night,
    ReaderTheme.NIGHT_WARM to R.string.reader_theme_night_warm, ReaderTheme.BLACK to R.string.reader_theme_black,
)

@Composable
private fun ThemeRow(selected: ReaderTheme, tag: String, themes: List<ReaderTheme> = ReaderTheme.entries, onSelect: (ReaderTheme) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        themes.forEach { t ->
            val c = readerColors(t)
            val label = stringResource(THEME_NAMES.getValue(t))
            Column(
                Modifier.width(64.dp).clickable(role = Role.RadioButton) { onSelect(t) }
                    .semantics { contentDescription = label; stateDescription = if (selected == t) "✓" else "" }.testTag("$tag$t"),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(52.dp).background(c.background, CircleShape)
                        .border(if (selected == t) 3.dp else 1.dp, if (selected == t) MaterialTheme.colorScheme.primary else Color.Gray, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Text("Aa", color = c.text) }
                Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ChipRow(labels: List<Int>, selected: Int, tag: String? = null, onSelect: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEachIndexed { i, l ->
            FilterChip(i == selected, { onSelect(i) }, label = { Text(stringResource(l)) }, modifier = if (tag != null) Modifier.testTag("${tag}_$i") else Modifier)
        }
    }
}

@Composable
private fun ToggleLine(label: String, value: Boolean, tag: String? = null, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value, role = Role.Switch, onValueChange = onChange).then(if (tag != null) Modifier.testTag(tag) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(value, onCheckedChange = null)
    }
}

@Composable
private fun NoteDialog(initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.reader_note_title)) },
        text = { OutlinedTextField(text, { text = it }, placeholder = { Text(stringResource(R.string.reader_note_hint)) }, modifier = Modifier.fillMaxWidth().testTag("reader_note_field")) },
        confirmButton = { TextButton(onClick = { onSave(text) }, modifier = Modifier.testTag("reader_note_save")) { Text(stringResource(R.string.reader_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.lib_cancel)) } },
    )
}

@Composable
private fun MarkDialog(mark: ReaderMarkEntity, colors: ReaderColors, onDismiss: () -> Unit, onSave: (String?, Int) -> Unit, onDelete: () -> Unit) {
    var text by remember { mutableStateOf(mark.note.orEmpty()) }
    var color by remember { mutableIntStateOf(mark.color) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.reader_note_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                mark.excerpt?.let { Text("«$it»", style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis) }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    colors.highlights.forEachIndexed { i, c ->
                        val name = stringResource(HIGHLIGHT_NAMES[i])
                        Box(
                            Modifier.size(48.dp).clickable(role = Role.RadioButton) { color = i }.semantics { contentDescription = name; stateDescription = if (color == i) "✓" else "" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(Modifier.size(30.dp).background(c.copy(alpha = 1f), CircleShape).border(if (color == i) 3.dp else 0.dp, MaterialTheme.colorScheme.primary, CircleShape))
                        }
                    }
                }
                OutlinedTextField(text, { text = it }, placeholder = { Text(stringResource(R.string.reader_note_hint)) }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(onClick = { onSave(text, color) }) { Text(stringResource(R.string.reader_save)) } },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) { Text(stringResource(R.string.reader_remove_highlight), color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.lib_cancel)) }
            }
        },
    )
}
