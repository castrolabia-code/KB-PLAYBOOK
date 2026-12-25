package com.castrolabs.kbplaybook

import android.net.Uri
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.percentOffset
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.castrolabs.kbplaybook.core.database.ReaderMarkKind
import com.castrolabs.kbplaybook.narration.VoiceSource
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Lector tipo libro: pasar hojas, marcador, resaltado con nota, búsqueda, tamaño de letra, posición guardada, escuchar desde aquí y PDF con páginas originales. Datos sintéticos. */
@RunWith(AndroidJUnit4::class)
class ReaderUiTest {
    companion object {
        /** Capturas del lector en español latinoamericano (Android 13+, idioma por app), como las de SmokeTest. */
        @org.junit.BeforeClass @JvmStatic
        fun idiomaEspanol() = setLocales("es-419")

        @org.junit.AfterClass @JvmStatic
        fun restaurarIdioma() = setLocales("")

        private fun setLocales(tags: String) {
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                val ctx = InstrumentationRegistry.getInstrumentation().targetContext
                ctx.getSystemService(android.app.LocaleManager::class.java).applicationLocales = android.os.LocaleList.forLanguageTags(tags)
            }
        }
    }

    @get:org.junit.Rule
    val compose = createAndroidComposeRule<MainActivity>()
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val graph get() = (ctx.applicationContext as KbApp).graph
    private val ids = mutableListOf<String>()
    private val log = StringBuilder()
    private var name = "epub"

    /** Estado del lector para el informe si una espera falla. */
    private fun state(): String {
        var s = ""
        compose.runOnUiThread {
            val ui = androidx.lifecycle.ViewModelProvider(compose.activity)[com.castrolabs.kbplaybook.reader.ReaderViewModel::class.java].ui.value
            s = "loading=${ui.loading} error=${ui.error} pdf=${ui.pdf != null} pdfMode=${ui.pdfPagesMode} pages=${ui.pages.size} paginating=${ui.paginating} " +
                "key=${ui.pagesKey} chapters=${ui.doc?.chapters?.size} chars=${ui.doc?.totalChars} pos=${ui.position}"
        }
        return s
    }

    private fun <T> diag(step: String, block: () -> T): T = try { block() } catch (e: Throwable) {
        log.append("FALLA en $step: ${state()}\n")
        runCatching { Evidence.screenshot("lector_falla_$name") }
        throw e
    }

    private val parrafo = "Era una mañana tranquila en la ciudad de prueba y la lectora abrió el libro sintético por primera vez. " +
        "Cada oración de este texto existe solamente para llenar páginas y comprobar que el lector las pasa como un libro. " +
        "Nada de lo que aquí se cuenta ocurrió de verdad, porque es un texto inventado para las pruebas automáticas."

    private fun epub(): File {
        val f = File(ctx.cacheDir, "reader-${System.nanoTime()}.epub")
        ZipOutputStream(f.outputStream()).use { z ->
            fun put(n: String, s: String) { z.putNextEntry(ZipEntry(n)); z.write(s.toByteArray()); z.closeEntry() }
            put("mimetype", "application/epub+zip")
            put("META-INF/container.xml", "<container><rootfiles><rootfile full-path=\"c.opf\"/></rootfiles></container>")
            put("c.opf", """<package><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>Lector sintético de prueba</dc:title><dc:creator>Castro Labs Pruebas</dc:creator><dc:language>es</dc:language></metadata>
<manifest><item id="a" href="a.xhtml" media-type="application/xhtml+xml"/><item id="b" href="b.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="a"/><itemref idref="b"/></spine></package>""")
            val body = (1..14).joinToString("") { "<p>$parrafo</p>" }
            put("a.xhtml", "<html><body><h1>Capítulo uno</h1>$body</body></html>")
            put("b.xhtml", "<html><body><h1>Capítulo dos</h1>$body<p>La palabra faroluna aparece una sola vez en todo el libro.</p></body></html>")
        }
        return f
    }

    private fun pdf(): File {
        PDFBoxResourceLoader.init(ctx)
        val f = File(ctx.cacheDir, "reader-${System.nanoTime()}.pdf")
        PDDocument().use { doc ->
            doc.documentInformation.title = "PDF sintetico de prueba"
            doc.documentInformation.author = "Castro Labs Pruebas"
            for (n in 1..3) {
                val page = PDPage(); doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.beginText(); cs.setFont(PDType1Font.HELVETICA, 12f); cs.setLeading(16f); cs.newLineAtOffset(60f, 740f)
                    // Texto distinto en cada página: las líneas repetidas en todas se limpian como encabezados.
                    listOf(
                        listOf("La primera hoja presenta a una lectora inventada.", "Ella abre un archivo para probar el visor."),
                        listOf("En la segunda hoja la lectora marca una pagina.", "Luego cambia al texto adaptable."),
                        listOf("La tercera hoja cierra esta historia de prueba.", "Ningun hecho de este documento es real."),
                    )[n - 1]
                        .forEach { cs.showText(it); cs.newLine() }
                    cs.endText()
                }
            }
            doc.save(f)
        }
        return f
    }

    private fun text(es: String, en: String) =
        if (compose.onAllNodesWithText(es).fetchSemanticsNodes().isNotEmpty()) es else en

    private fun pageNumber(): Pair<Int, Int> {
        val node = compose.onNodeWithTag("reader_page_number").fetchSemanticsNode()
        val t = node.config[SemanticsProperties.Text].joinToString { it.text }
        val m = Regex("(\\d+)\\D+(\\d+)").find(t) ?: throw AssertionError("número de página ilegible: $t")
        return m.groupValues[1].toInt() to m.groupValues[2].toInt()
    }

    private fun waitTag(tag: String, ms: Long = 15_000) =
        compose.waitUntil(ms) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }

    private fun waitPages() = compose.waitUntil(20_000) {
        compose.onAllNodesWithTag("reader_page_number").fetchSemanticsNodes().isNotEmpty() &&
            compose.onAllNodesWithTag("reader_pager").fetchSemanticsNodes().isNotEmpty()
    }

    private fun openFromLibrary(title: String) {
        compose.onAllNodesWithText(text("Biblioteca", "Library")).onFirst().performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText(title).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText(title).onFirst().performTouchInput { longClick() }
        waitTag("menu_read", 5_000)
        compose.onNodeWithTag("menu_read").performClick()
    }

    /** Tecla atrás real: cierra la hoja inferior abierta (que vive en su propia ventana). */
    private fun back() {
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        compose.waitForIdle()
        // La hoja es otra ventana: hasta que el lector recupera el foco, los toques y teclas pueden perderse (API 35).
        compose.waitUntil(10_000) { var f = false; compose.runOnUiThread { f = compose.activity.hasWindowFocus() }; f }
    }

    /** Activa el control por su acción de accesibilidad (como TalkBack): no depende de que esté a la vista. */
    private fun androidx.compose.ui.test.SemanticsNodeInteraction.tapAction() {
        performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    private fun pagerTag() = if (compose.onAllNodesWithTag("reader_pdf_pager").fetchSemanticsNodes().isNotEmpty()) "reader_pdf_pager" else "reader_pager"

    private fun chromeVisible() = compose.onAllNodesWithTag("reader_top_bar").fetchSemanticsNodes().isNotEmpty()

    private fun showChrome() {
        // Si las páginas se están recalculando todavía no hay páginas que tocar.
        if (compose.onAllNodesWithTag("reader_pdf_pager").fetchSemanticsNodes().isEmpty()) waitPages()
        if (!chromeVisible()) {
            compose.onNodeWithTag(pagerTag()).performTouchInput { click(percentOffset(0.5f, 0.5f)) }
            waitTag("reader_settings", 5_000)
        }
    }

    private fun hideChrome() {
        if (chromeVisible()) {
            compose.onNodeWithTag(pagerTag()).performTouchInput { click(percentOffset(0.5f, 0.5f)) }
            compose.waitUntil(5_000) { !chromeVisible() }
        }
    }

    /** Elige una opción del menú ⋮ de la barra superior. */
    private fun menu(tag: String) {
        showChrome()
        compose.onNodeWithTag("reader_menu").performClick()
        waitTag(tag, 5_000)
        compose.onNodeWithTag(tag).performClick()
        compose.waitForIdle()
    }

    /** Barras del sistema visibles según la ventana (pantalla completa = ocultas). */
    @Suppress("DEPRECATION")
    private fun systemBarsVisible(): Boolean {
        var visible = true
        compose.runOnUiThread {
            val decor = compose.activity.window.decorView
            visible = if (android.os.Build.VERSION.SDK_INT >= 30) {
                decor.rootWindowInsets?.isVisible(android.view.WindowInsets.Type.statusBars()) ?: true
            } else {
                // Antes de Android 11 los márgenes "estables" no cambian al ocultar las barras: se leen las banderas.
                decor.systemUiVisibility and android.view.View.SYSTEM_UI_FLAG_FULLSCREEN == 0
            }
        }
        return visible
    }

    @After
    fun cleanup(): Unit = runBlocking {
        InstrumentationRegistry.getInstrumentation().runOnMainSync { graph.playback.stop() }
        if (ids.isNotEmpty()) graph.library.remove(ids)
        graph.voiceSettings.source = VoiceSource.NEURAL
        graph.readerPrefs.update { com.castrolabs.kbplaybook.reader.ReaderPrefs() }
        Evidence.text("lector_${name}.txt", log.toString())
    }

    @Test
    fun lectorEpubComoLibro() {
        graph.voiceSettings.source = VoiceSource.SYSTEM
        val book = runBlocking { graph.library.import(Uri.fromFile(epub()), false, null) {} }
        ids += book.id
        val dao = graph.database.reader()
        openFromLibrary("Lector sintético de prueba")
        waitTag("reader")
        waitPages()
        val (first, total) = pageNumber()
        assertEquals(1, first)
        assertTrue("el libro de prueba ocupa varias páginas ($total)", total > 2)
        log.append("paginas=$total\n")
        Evidence.screenshot("lector_pagina1")

        // Al abrir el libro los controles están a la vista; se ocultan para leer.
        assertTrue("controles visibles al abrir", chromeVisible())
        hideChrome()

        // Pasar la hoja tocando el borde derecho y volver con el izquierdo.
        compose.onNodeWithTag("reader_pager").performTouchInput { click(percentOffset(0.92f, 0.5f)) }
        compose.waitUntil(5_000) { pageNumber().first == 2 }
        compose.onNodeWithTag("reader_pager").performTouchInput { click(percentOffset(0.92f, 0.5f)) }
        compose.waitUntil(5_000) { pageNumber().first == 3 }
        compose.onNodeWithTag("reader_pager").performTouchInput { click(percentOffset(0.06f, 0.5f)) }
        compose.waitUntil(5_000) { pageNumber().first == 2 }
        log.append("pasar_hojas=ok\n")

        // Marcador en la página actual.
        showChrome()
        Evidence.screenshot("lector_menu")
        menu("reader_bookmark")
        compose.waitUntil(5_000) { runBlocking { dao.allMarks().any { it.bookId == book.id && it.kind == ReaderMarkKind.BOOKMARK } } }
        waitTag("reader_ribbon", 5_000)
        log.append("marcador=ok\n")

        // Resaltar una oración (mantener apretado) y agregarle una nota.
        compose.onNodeWithTag("reader_pager").performTouchInput { click(percentOffset(0.5f, 0.5f)) }
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("reader_settings").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithTag("reader_pager").performTouchInput { longClick(percentOffset(0.5f, 0.35f)) }
        waitTag("reader_selection", 5_000)
        Evidence.screenshot("lector_seleccion")
        compose.onNodeWithTag("reader_note").performClick()
        waitTag("reader_note_field", 5_000)
        compose.onNodeWithTag("reader_note_field").performTextInput("Nota sintética de prueba")
        compose.onNodeWithTag("reader_note_save").performClick()
        compose.waitUntil(5_000) {
            runBlocking { dao.allMarks().any { it.bookId == book.id && it.kind == ReaderMarkKind.HIGHLIGHT && it.note == "Nota sintética de prueba" && !it.excerpt.isNullOrBlank() } }
        }
        Evidence.screenshot("lector_resaltado")
        log.append("resaltado_con_nota=ok\n")

        // Marcadores, directo desde la barra inferior.
        showChrome()
        compose.onNodeWithTag("reader_marks").performClick()
        waitTag("reader_tab_marks", 5_000)
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Nota sintética de prueba", substring = true).fetchSemanticsNodes().isNotEmpty() }
        Evidence.screenshot("lector_marcadores")
        back()
        compose.waitForIdle()

        // Buscar una palabra que solo está en el capítulo dos.
        showChrome()
        compose.onNodeWithTag("reader_search").performClick()
        waitTag("reader_search_field", 5_000)
        compose.onNodeWithTag("reader_search_field").performTextInput("faroluna")
        waitTag("reader_hit", 5_000)
        Evidence.screenshot("lector_busqueda")
        compose.onAllNodesWithTag("reader_hit").onFirst().performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("reader_search_field").fetchSemanticsNodes().isEmpty() && pageNumber().first > total / 2 }
        val afterSearch = pageNumber().first
        log.append("busqueda=pagina_$afterSearch\n")

        // Letra más grande: hay más páginas.
        showChrome()
        compose.onNodeWithTag("reader_settings").performClick()
        waitTag("reader_bigger", 5_000)
        repeat(6) { compose.onNodeWithTag("reader_bigger").performClick() }
        compose.onNodeWithTag("reader_theme_SEPIA").performClick()
        Evidence.screenshot("lector_ajustes")
        back()
        waitPages()
        compose.waitUntil(20_000) { pageNumber().second > total }
        val bigger = pageNumber()
        log.append("paginas_letra_grande=${bigger.second}\n")
        Evidence.screenshot("lector_sepia_grande")

        // La posición se guarda: al cerrar y volver a abrir sigue en la misma zona del libro.
        Thread.sleep(800)
        val saved = runBlocking { dao.position(book.id) }
        assertTrue("posición guardada", saved != null && saved.chapter == 1)
        showChrome()
        compose.onNodeWithTag("reader_close").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("reader").fetchSemanticsNodes().isEmpty() }
        openFromLibrary("Lector sintético de prueba")
        waitPages()
        compose.waitUntil(10_000) { pageNumber().first > 1 }
        log.append("reabrir=pagina_${pageNumber().first}_de_${pageNumber().second}\n")

        // Escuchar desde aquí: el narrador arranca en este libro y capítulo.
        showChrome()
        compose.onNodeWithTag("reader_listen").performClick()
        // El capítulo actual lo informa la narración al arrancar, un instante después de elegir el libro.
        diag("escuchar desde aquí (capítulo ${graph.playback.now.value.currentChapter})") {
            compose.waitUntil(20_000) { graph.playback.now.value.let { it.book?.id == book.id && it.currentChapter == 1 } }
        }
        log.append("escuchar_desde_aqui=capitulo_2\n")
    }

    @Test
    fun lectorPdfConPaginasOriginales() {
        name = "pdf"
        val book = runBlocking { graph.library.import(Uri.fromFile(pdf()), false, null) {} }
        ids += book.id
        openFromLibrary(book.title)
        waitTag("reader_pdf_pager", 20_000)
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("reader_page_number").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(1 to 3, pageNumber())
        // La página original ya dibujada (imagen), no el indicador de carga.
        diag("dibujar página PDF") {
            compose.waitUntil(15_000) {
                compose.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.expectValue(SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Image))
                    .fetchSemanticsNodes().isNotEmpty()
            }
        }
        Evidence.screenshot("lector_pdf_pagina1")
        assertTrue("controles visibles al abrir", chromeVisible())
        hideChrome()
        compose.onNodeWithTag("reader_pdf_pager").performTouchInput { click(percentOffset(0.92f, 0.5f)) }
        compose.waitUntil(5_000) { pageNumber().first == 2 }

        menu("reader_bookmark")
        compose.waitUntil(5_000) {
            runBlocking { graph.database.reader().allMarks().any { it.bookId == book.id && it.kind == ReaderMarkKind.BOOKMARK && it.pdfPage == 1 } }
        }
        log.append("pdf_paginas=3 marcador_pagina=2\n")

        // Las páginas originales tienen su propio panel: luz, fondo y gestos, sin los ajustes de letra.
        showChrome()
        compose.onNodeWithTag("reader_quick_settings").performClick()
        waitTag("reader_settings_sheet", 5_000)
        assertTrue("sin ajustes de letra en páginas PDF", compose.onAllNodesWithTag("reader_bigger").fetchSemanticsNodes().isEmpty())
        compose.onNodeWithTag("reader_invert_pdf").performScrollTo()
        Evidence.screenshot("lector_pdf_ajustes")
        back()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("reader_settings_sheet").fetchSemanticsNodes().isEmpty() }
        log.append("pdf_panel_propio=ok\n")

        // Pasar a texto adaptable y volver.
        menu("reader_pdf_text")
        diag("texto adaptable") { waitTag("reader_pager", 20_000); waitPages() }
        Evidence.screenshot("lector_pdf_texto")
        menu("reader_pdf_pages")
        waitTag("reader_pdf_pager", 10_000)
        log.append("pdf_texto_adaptable=ok\n")
    }

    @Test
    fun ajustesDeLectura() {
        name = "ajustes"
        val book = runBlocking { graph.library.import(Uri.fromFile(epub()), false, null) {} }
        ids += book.id
        openFromLibrary("Lector sintético de prueba")
        waitPages()
        val (_, total) = pageNumber()

        // Fondo, letra, espacios y luz desde el panel de ajustes (se desplaza para llegar a cada opción).
        showChrome()
        compose.onNodeWithTag("reader_settings").performClick()
        waitTag("reader_settings_sheet", 5_000)
        compose.onNodeWithTag("reader_theme_NIGHT_WARM").performScrollTo().tapAction()
        compose.onNodeWithTag("reader_bold").performScrollTo().tapAction()
        compose.onNodeWithTag("reader_font_4").performScrollTo().tapAction()
        compose.onNodeWithTag("reader_margin_3").performScrollTo().tapAction()
        compose.onNodeWithTag("reader_brightness_system").performScrollTo().tapAction()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("reader_brightness").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("reader_warmth").performScrollTo().performTouchInput { click(percentOffset(0.5f, 0.5f)) }
        compose.onNodeWithTag("reader_tap_1").performScrollTo().tapAction()
        compose.onNodeWithTag("reader_volume_keys").performScrollTo().tapAction()
        compose.onNodeWithTag("reader_show_clock").performScrollTo().tapAction()
        val p = graph.readerPrefs.state.value
        assertEquals(com.castrolabs.kbplaybook.reader.ReaderTheme.NIGHT_WARM, p.theme)
        assertTrue("negrita", p.bold)
        assertEquals(com.castrolabs.kbplaybook.reader.ReaderFont.MONO, p.font)
        assertEquals(40, p.marginDp)
        assertTrue("brillo propio", p.brightness in 0.02f..1f)
        assertTrue("luz cálida", p.warmth > 0.1f)
        assertEquals(com.castrolabs.kbplaybook.reader.TapMode.FORWARD_BOTH, p.tapMode)
        assertTrue("teclas de volumen", p.volumeKeys)
        assertTrue("sin hora", !p.showClock)
        // El brillo elegido se aplica a la ventana mientras el lector está abierto.
        var windowBrightness = -1f
        compose.runOnUiThread { windowBrightness = compose.activity.window.attributes.screenBrightness }
        assertEquals(p.brightness, windowBrightness, 0.01f)
        Evidence.screenshot("lector_ajustes_nuevos")
        back()
        waitPages()
        Evidence.screenshot("lector_noche_calida")
        log.append("ajustes: tema=${p.theme} letra=${p.font} negrita=${p.bold} margen=${p.marginDp} brillo=${p.brightness} calida=${p.warmth}\n")

        // Con letra de máquina de escribir, negrita y márgenes anchos hay más páginas.
        compose.waitUntil(20_000) { pageNumber().second > total }
        assertEquals(1, pageNumber().first)

        // Teclas de volumen: bajar avanza, subir vuelve. El panel es otra ventana: las teclas llegan al lector recién
        // cuando su ventana recupera el foco (en API 35 la animación de cierre puede retenerlo un instante).
        compose.waitUntil(5_000) { var f = false; compose.runOnUiThread { f = compose.activity.hasWindowFocus() }; f }
        val inst = InstrumentationRegistry.getInstrumentation()
        inst.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_VOLUME_DOWN)
        compose.waitUntil(5_000) { pageNumber().first == 2 }
        inst.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_VOLUME_DOWN)
        compose.waitUntil(5_000) { pageNumber().first == 3 }
        inst.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_VOLUME_UP)
        compose.waitUntil(5_000) { pageNumber().first == 2 }
        log.append("teclas_volumen=ok\n")

        // Modo una mano: el borde izquierdo también avanza.
        compose.onNodeWithTag("reader_pager").performTouchInput { click(percentOffset(0.06f, 0.5f)) }
        compose.waitUntil(5_000) { pageNumber().first == 3 }
        log.append("toque_una_mano=ok\n")

        // Restablecer: vuelve todo a los valores de fábrica.
        showChrome()
        compose.onNodeWithTag("reader_settings").performClick()
        waitTag("reader_settings_sheet", 5_000)
        compose.onNodeWithTag("reader_reset").performScrollTo().tapAction()
        assertEquals(com.castrolabs.kbplaybook.reader.ReaderPrefs(), graph.readerPrefs.state.value)
        back()
        // Al cerrar el lector, la ventana vuelve al brillo del sistema.
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("reader_settings_sheet").fetchSemanticsNodes().isEmpty() }
        showChrome()
        compose.onNodeWithTag("reader_close").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("reader").fetchSemanticsNodes().isEmpty() }
        compose.runOnUiThread { windowBrightness = compose.activity.window.attributes.screenBrightness }
        assertTrue("brillo restaurado ($windowBrightness)", windowBrightness < 0f)
        log.append("restablecer=ok brillo_restaurado=ok\n")
    }

    @Test
    fun controlesInmersivos() {
        name = "controles"
        val book = runBlocking { graph.library.import(Uri.fromFile(epub()), false, null) {} }
        ids += book.id
        openFromLibrary("Lector sintético de prueba")
        waitPages()

        // Al abrir: barra superior (título y capítulo) y barra inferior (acciones y progreso).
        assertTrue("controles visibles al abrir", chromeVisible())
        listOf("reader_close", "reader_menu", "reader_settings", "reader_chapter_title", "reader_contents", "reader_marks", "reader_search",
            "reader_listen", "reader_quick_settings", "reader_progress").forEach { tag ->
            assertTrue("falta $tag", compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty())
        }
        Evidence.screenshot("lector_controles_abiertos")

        // Avanzar dos hojas con los controles visibles: los bordes siguen pasando páginas.
        compose.onNodeWithTag("reader_pager").performTouchInput { click(percentOffset(0.92f, 0.5f)) }
        compose.waitUntil(5_000) { pageNumber().first == 2 }
        assertTrue("los controles no se ocultan al pasar la hoja", chromeVisible())

        // Tocar el centro oculta los controles y las barras del sistema, sin mover la página ni repaginar.
        val (page, total) = pageNumber()
        hideChrome()
        compose.waitUntil(5_000) { !systemBarsVisible() }
        Evidence.screenshot("lector_pantalla_completa")
        assertEquals(page to total, pageNumber())
        assertTrue("no se recalculan las páginas", compose.onAllNodesWithTag("reader_pager").fetchSemanticsNodes().isNotEmpty())

        // Otro toque los muestra de nuevo; la página sigue siendo la misma.
        showChrome()
        compose.waitUntil(5_000) { systemBarsVisible() }
        assertEquals(page to total, pageNumber())
        log.append("mostrar_ocultar=ok pagina=$page/$total barras_sistema=ok\n")

        // Fijar controles: tocar el centro ya no los oculta.
        menu("reader_pin")
        assertTrue(graph.readerPrefs.state.value.pinControls)
        compose.onNodeWithTag("reader_pager").performTouchInput { click(percentOffset(0.5f, 0.5f)) }
        compose.waitForIdle()
        Thread.sleep(400)
        assertTrue("controles fijados", chromeVisible())
        menu("reader_pin")
        assertTrue(!graph.readerPrefs.state.value.pinControls)
        log.append("fijar_controles=ok\n")

        // Panel rápido: los cambios se aplican en vivo (letra más grande = más páginas), sin cerrar el panel.
        compose.onNodeWithTag("reader_quick_settings").performClick()
        waitTag("reader_settings_sheet", 5_000)
        repeat(5) { compose.onNodeWithTag("reader_bigger").performClick() }
        compose.onNodeWithTag("reader_align_1").performScrollTo().tapAction()
        compose.onNodeWithTag("reader_orientation_1").performScrollTo().tapAction()
        compose.onNodeWithTag("reader_immersive").performScrollTo()
        Evidence.screenshot("lector_panel_rapido")
        val p = graph.readerPrefs.state.value
        assertEquals(com.castrolabs.kbplaybook.reader.ReaderPrefs().fontSizeSp + 5, p.fontSizeSp)
        assertTrue("alineación a la izquierda", !p.justify)
        var orientation = -1
        compose.runOnUiThread { orientation = compose.activity.requestedOrientation }
        assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT, orientation)
        back()
        compose.waitUntil(20_000) { compose.onAllNodesWithTag("reader_page_number").fetchSemanticsNodes().isNotEmpty() && pageNumber().second > total }
        log.append("panel_rapido=ok paginas_${total}_a_${pageNumber().second} orientacion=vertical\n")

        // Sin pantalla completa: al ocultar los controles las barras del sistema quedan.
        graph.readerPrefs.update { it.copy(immersive = false) }
        waitPages()
        hideChrome()
        Thread.sleep(500)
        assertTrue("barras del sistema visibles sin pantalla completa", systemBarsVisible())

        // Al cerrar el lector se restauran las barras y la orientación.
        graph.readerPrefs.update { it.copy(immersive = true) }
        compose.waitUntil(5_000) { !systemBarsVisible() }
        showChrome()
        compose.onNodeWithTag("reader_close").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("reader").fetchSemanticsNodes().isEmpty() }
        compose.waitUntil(5_000) { systemBarsVisible() }
        compose.runOnUiThread { orientation = compose.activity.requestedOrientation }
        assertTrue("orientación restaurada ($orientation)", orientation != android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT)
        log.append("restaurar_al_cerrar=ok\n")
    }
}
