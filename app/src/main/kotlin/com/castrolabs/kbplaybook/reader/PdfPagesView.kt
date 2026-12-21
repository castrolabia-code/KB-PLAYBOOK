package com.castrolabs.kbplaybook.reader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.castrolabs.kbplaybook.R
import com.castrolabs.kbplaybook.core.database.ReaderMarkKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Cantidad de páginas del último PDF abierto (para pasar del texto a la página proporcional). */
object PdfPageCount {
    private val counts = HashMap<PdfSource, Int>()
    fun cached(source: PdfSource?): Int = source?.let { synchronized(counts) { counts[it] } } ?: 0
    internal fun put(source: PdfSource, count: Int) = synchronized(counts) { counts[source] = count }
}

/**
 * Páginas originales de un PDF con el `PdfRenderer` de Android (sin bibliotecas extra). Cada página se dibuja al ancho
 * de la pantalla; se guardan las últimas en memoria. Un solo hilo usa el renderizador (no admite páginas en paralelo).
 */
class PdfPages private constructor(private val fd: ParcelFileDescriptor, private val renderer: PdfRenderer) : AutoCloseable {
    val count: Int = renderer.pageCount
    private val lock = Mutex()
    private val cache = object : LruCache<String, Bitmap>(6) {}

    suspend fun render(index: Int, widthPx: Int): Bitmap? = withContext(Dispatchers.IO) {
        val key = "$index@$widthPx"
        cache.get(key)?.let { return@withContext it }
        lock.withLock {
            runCatching {
                renderer.openPage(index).use { page ->
                    val w = widthPx.coerceIn(200, 2400)
                    val h = (w.toFloat() * page.height / page.width).roundToInt().coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(android.graphics.Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                }
            }.getOrNull()?.also { cache.put(key, it) }
        }
    }

    override fun close() { runCatching { renderer.close() }; runCatching { fd.close() } }

    companion object {
        fun open(ctx: Context, source: PdfSource): PdfPages {
            val fd = when (source) {
                is PdfSource.InFile -> ParcelFileDescriptor.open(source.file, ParcelFileDescriptor.MODE_READ_ONLY)
                is PdfSource.InUri -> ctx.contentResolver.openFileDescriptor(Uri.parse(source.uri), "r") ?: error("no se pudo abrir")
            }
            return try { PdfPages(fd, PdfRenderer(fd)).also { PdfPageCount.put(source, it.count) } } catch (e: Exception) { fd.close(); throw e }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfPagesView(vm: ReaderViewModel, ui: ReaderUi, colors: ReaderColors, onClose: () -> Unit, onListen: () -> Unit) {
    val ctx = LocalContext.current
    val source = ui.pdf ?: return
    val marks by vm.marks.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val pdf by produceState<Result<PdfPages>?>(null, source) {
        value = withContext(Dispatchers.IO) { runCatching { PdfPages.open(ctx, source) } }
    }
    // Se captura el valor: el delegado `pdf` leería el renderizador nuevo y lo cerraría apenas abierto.
    val opened = pdf
    DisposableEffect(opened) { onDispose { opened?.getOrNull()?.close() } }
    val doc = ui.doc
    val scope = rememberCoroutineScope()
    var chrome by rememberSaveable { mutableStateOf(true) }
    var marksSheet by remember { mutableStateOf(false) }
    var settingsSheet by remember { mutableStateOf(false) }
    val showChrome = chrome || prefs.pinControls
    ImmersiveEffect(hide = prefs.immersive && !showChrome && !marksSheet && !settingsSheet)

    val pages = pdf?.getOrNull()
    when {
        pdf == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = colors.accent) }
        pages == null -> Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            // Sin acceso al original (p. ej. se movió el archivo de un libro en modo referencia): queda el texto.
            Text(stringResource(R.string.reader_pdf_unavailable), color = colors.text)
            TextButton(onClick = { vm.setPdfPagesMode(false) }) { Text(stringResource(R.string.reader_pdf_text), color = colors.accent) }
        }
        else -> {
            val pager = rememberPagerState(initialPage = ui.pdfPage.coerceIn(0, (pages.count - 1).coerceAtLeast(0))) { pages.count }
            var zoom by remember { mutableFloatStateOf(1f) }
            var pan by remember { mutableStateOf(Offset.Zero) }
            LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.collect { vm.onPdfPage(it); zoom = 1f; pan = Offset.Zero } }
            val turn: (Int) -> Boolean = remember(pager, prefs.animatePages) {
                { delta ->
                    val target = pager.currentPage + delta
                    if (target in 0 until pages.count) scope.launch { if (prefs.animatePages) pager.animateScrollToPage(target) else pager.scrollToPage(target) }
                    true
                }
            }
            VolumeKeysEffect(prefs.volumeKeys && !marksSheet, turn)
            // Fondo oscuro: la hoja blanca del PDF se ve invertida (texto claro sobre negro) si así se eligió.
            val invert = colors.dark && prefs.invertPdf
            val inverted = remember { androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(floatArrayOf(
                -1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f,
            ))) }
            Column(Modifier.fillMaxSize().windowInsetsPadding(readerInsets())) {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val widthPx = constraints.maxWidth
                    HorizontalPager(pager, Modifier.fillMaxSize().testTag("reader_pdf_pager"), userScrollEnabled = zoom <= 1.01f, beyondViewportPageCount = 1) { index ->
                        var failed by remember(index, widthPx) { mutableStateOf(false) }
                        val bmp by produceState<Bitmap?>(null, index, widthPx) {
                            value = pages.render(index, (widthPx * 1.5f).roundToInt())
                            if (value == null) failed = true
                        }
                        Box(
                            Modifier.fillMaxSize()
                                .pointerInput(index, prefs.tapMode, turn, pages.count) {
                                    detectTapGestures(
                                        onDoubleTap = { zoom = if (zoom > 1.01f) 1f else 2.5f; pan = Offset.Zero },
                                        onTap = { o ->
                                            when {
                                                zoom > 1.01f || prefs.tapMode == TapMode.OFF -> if (!prefs.pinControls) chrome = !chrome
                                                o.x < size.width * 0.28f -> turn(if (prefs.tapMode == TapMode.BOOK) -1 else 1)
                                                o.x > size.width * 0.72f -> turn(1)
                                                else -> if (!prefs.pinControls) chrome = !chrome
                                            }
                                        },
                                    )
                                }
                                .then(if (zoom > 1.01f) Modifier.pointerInput(Unit) {
                                    detectTransformGestures { _, p, z, _ ->
                                        zoom = (zoom * z).coerceIn(1f, 5f)
                                        pan = if (zoom <= 1.01f) Offset.Zero else pan + p
                                    }
                                } else Modifier.pointerInput(Unit) {
                                    // Pellizcar para acercar; con zoom 1 el deslizamiento lo maneja el pager.
                                    detectTransformGestures(panZoomLock = true) { _, _, z, _ -> if (z > 1.02f) zoom = (zoom * z).coerceIn(1f, 5f) }
                                }),
                            contentAlignment = Alignment.Center,
                        ) {
                            val b = bmp
                            if (b == null && failed) Text(stringResource(R.string.reader_pdf_unavailable), color = colors.muted, modifier = Modifier.padding(24.dp))
                            else if (b == null) CircularProgressIndicator(color = colors.accent)
                            else Image(
                                b.asImageBitmap(), contentDescription = stringResource(R.string.reader_pdf_page, index + 1, pages.count),
                                contentScale = ContentScale.Fit,
                                colorFilter = if (invert) inverted else null,
                                modifier = Modifier.fillMaxSize().graphicsLayer {
                                    val active = index == pager.currentPage
                                    scaleX = if (active) zoom else 1f; scaleY = scaleX
                                    translationX = if (active) pan.x else 0f; translationY = if (active) pan.y else 0f
                                },
                            )
                        }
                    }
                    if (marks.any { it.kind == ReaderMarkKind.BOOKMARK && it.pdfPage == pager.currentPage }) {
                        Text("🔖", Modifier.align(Alignment.TopEnd).padding(end = 12.dp), color = colors.accent)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)) {
                    Spacer(Modifier.weight(1f))
                    Text(stringResource(R.string.reader_pdf_page, pager.currentPage + 1, pages.count), color = colors.muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.testTag("reader_page_number"))
                }
            }

            val marked = marks.any { it.kind == ReaderMarkKind.BOOKMARK && it.pdfPage == pager.currentPage }
            val menu = listOf(
                ReaderMenuItem(stringResource(if (marked) R.string.reader_bookmark_remove else R.string.reader_bookmark_add), "reader_bookmark") { vm.togglePdfBookmark(pager.currentPage) },
                ReaderMenuItem(stringResource(R.string.reader_pdf_text), "reader_pdf_text") {
                    // Del número de página a la parte proporcional del texto (no hay correspondencia exacta).
                    if (doc != null && pages.count > 1) vm.jumpTo(doc.positionAt(pager.currentPage.toFloat() / (pages.count - 1)))
                    vm.setPdfPagesMode(false)
                },
                ReaderMenuItem(stringResource(if (prefs.pinControls) R.string.reader_unpin_controls else R.string.reader_pin_controls), "reader_pin") {
                    vm.updatePrefs { it.copy(pinControls = !it.pinControls) }
                },
            )
            ReaderChromeOverlay(
                visible = showChrome, title = ui.book?.title.orEmpty(), subtitle = stringResource(R.string.reader_pdf_page, pager.currentPage + 1, pages.count),
                onBack = onClose, onSettings = { settingsSheet = true }, menu = menu,
            ) {
                var drag by remember { mutableFloatStateOf(-1f) }
                val label = stringResource(R.string.reader_progress)
                Slider(
                    value = if (drag >= 0f) drag else pager.currentPage.toFloat(), onValueChange = { drag = it },
                    valueRange = 0f..(pages.count - 1).coerceAtLeast(1).toFloat(),
                    onValueChangeFinished = { val t = drag.roundToInt(); drag = -1f; scope.launch { pager.scrollToPage(t) } },
                    modifier = Modifier.semantics { contentDescription = label }.testTag("reader_progress"),
                )
                ReaderActionRow {
                    ReaderAction("🔖", stringResource(R.string.reader_marks_short), "reader_marks", highlighted = marked) { marksSheet = true }
                    if (doc != null) ReaderAction("▶", stringResource(R.string.reader_listen_here), "reader_listen", highlighted = true) {
                        vm.listenFrom(doc.positionAt(pager.currentPage.toFloat() / (pages.count - 1).coerceAtLeast(1))); onListen()
                    }
                    ReaderAction("Aa", stringResource(R.string.reader_settings_short), "reader_quick_settings") { settingsSheet = true }
                }
            }
            if (settingsSheet) ModalBottomSheet(onDismissRequest = { settingsSheet = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
                ReaderSettingsSheet(prefs, ReaderSettingsMode.PDF_PAGES, vm::updatePrefs)
            }
            if (marksSheet) ModalBottomSheet(onDismissRequest = { marksSheet = false }) {
                val list = marks.filter { it.pdfPage >= 0 }.sortedBy { it.pdfPage }
                if (list.isEmpty()) Text(stringResource(R.string.reader_empty_marks_pdf), Modifier.padding(20.dp))
                LazyColumn(Modifier.heightIn(max = 480.dp)) {
                    items(list, key = { it.id }) { m ->
                        Row(Modifier.fillMaxWidth().clickable { marksSheet = false; chrome = false; scope.launch { pager.scrollToPage(m.pdfPage) } }.padding(start = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("🔖 " + stringResource(R.string.reader_pdf_page, m.pdfPage + 1, pages.count), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            PdfButton("✕", stringResource(R.string.reader_delete_mark), { vm.deleteMark(m.id) })
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfButton(glyph: String, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.size(48.dp).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Text(glyph, style = MaterialTheme.typography.titleMedium)
    }
}
