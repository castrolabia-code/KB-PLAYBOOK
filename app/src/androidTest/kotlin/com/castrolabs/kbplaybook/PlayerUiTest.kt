package com.castrolabs.kbplaybook

import android.net.Uri
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.percentOffset
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.castrolabs.kbplaybook.narration.VoiceSource
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Flujo real: libro importado → Inicio → reproductor completo narrando con la voz del sistema → mini reproductor. */
@RunWith(AndroidJUnit4::class)
class PlayerUiTest {
    @get:org.junit.Rule
    val compose = createAndroidComposeRule<MainActivity>()
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val graph get() = (ctx.applicationContext as KbApp).graph
    private var bookId: String? = null

    private fun epub(): File {
        val f = File(ctx.cacheDir, "ui-${System.nanoTime()}.epub")
        ZipOutputStream(f.outputStream()).use { z ->
            fun put(n: String, s: String) { z.putNextEntry(ZipEntry(n)); z.write(s.toByteArray()); z.closeEntry() }
            put("mimetype", "application/epub+zip")
            put("META-INF/container.xml", "<container><rootfiles><rootfile full-path=\"c.opf\"/></rootfiles></container>")
            put("c.opf", """<package><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>La biblioteca que leía en voz alta</dc:title><dc:creator>Castro Labs Pruebas</dc:creator><dc:language>es</dc:language></metadata>
<manifest><item id="a" href="a.xhtml" media-type="application/xhtml+xml"/><item id="b" href="b.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="a"/><itemref idref="b"/></spine></package>""")
            put("a.xhtml", "<html><body><h1>Capítulo uno</h1><p>Había una vez una biblioteca que podía leer en voz alta cada uno de sus libros. Los lectores llegaban de todas partes para escucharla.</p><p>Una tarde, la bibliotecaria encendió las luces doradas y eligió un libro nuevo.</p></body></html>")
            put("b.xhtml", "<html><body><h1>Capítulo dos</h1><p>Al día siguiente, la ciudad entera conocía la historia.</p></body></html>")
        }
        return f
    }

    @After
    fun cleanup(): Unit = runBlocking {
        // El reproductor solo se usa desde el hilo principal.
        InstrumentationRegistry.getInstrumentation().runOnMainSync { graph.playback.stop() }
        bookId?.let { graph.library.remove(listOf(it)) }
        graph.voiceSettings.source = VoiceSource.NEURAL
    }

    @Test
    fun reproductorCompletoYMiniReproductor() {
        graph.voiceSettings.source = VoiceSource.SYSTEM
        val book = runBlocking { graph.library.import(Uri.fromFile(epub()), false, null) {} }
        bookId = book.id
        compose.runOnUiThread { graph.playback.play(book.id) }
        // Abrir el reproductor desde el mini reproductor.
        compose.waitUntil(15_000) { compose.onAllNodesWithText("La biblioteca que leía en voz alta").fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText("La biblioteca que leía en voz alta").onFirst().performClick()
        compose.waitForIdle()
        try {
            // El libro de prueba es corto: puede terminar entero antes de que se observe "reproduciendo".
            compose.waitUntil(30_000) { graph.playback.now.value.narration.let { it.playing || it.error != null || it.finished } }
        } catch (e: Throwable) {
            var diag = ""
            InstrumentationRegistry.getInstrumentation().runOnMainSync { diag = graph.playback.diagnostics() }
            Evidence.text("player_report.txt", "NO_ARRANCA $diag\n")
            throw AssertionError("la narración no arrancó en 30 s: $diag", e)
        }
        Thread.sleep(2_500) // deja que el visualizador reciba audio real
        Evidence.screenshot("05_reproductor")
        val n = graph.playback.now.value
        Evidence.text("player_report.txt", "playing=${n.narration.playing} error=${n.narration.error} capitulo=${n.currentChapter} titulos=${n.chapterTitles} pcm_reciente=${System.nanoTime() - graph.playback.pcm.lastWriteNanos < 2_000_000_000L}\n")
        assertTrue("reproduce, terminó o informa un error claro", n.narration.playing || n.narration.finished || n.narration.error != null)
        assertTrue(n.chapterTitles.size == 2)
    }

    @Test
    fun capituloVisibleTextoEnVivoYBarraDelLibro() {
        graph.voiceSettings.source = VoiceSource.SYSTEM
        val book = runBlocking { graph.library.import(Uri.fromFile(epub()), false, null) {} }
        bookId = book.id
        compose.runOnUiThread { graph.playback.play(book.id) }
        compose.waitUntil(15_000) { compose.onAllNodesWithText("La biblioteca que leía en voz alta").fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText("La biblioteca que leía en voz alta").onFirst().performClick()
        compose.waitUntil(15_000) { graph.playback.now.value.segments.isNotEmpty() }
        // Tarjeta de capítulo, barra del libro y texto con el párrafo actual resaltado.
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("chapter_card").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("book_seek").assertExists()
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("reading_now").fetchSemanticsNodes().isNotEmpty() }
        Evidence.screenshot("06_texto_en_vivo")
        // Tocar casi al final de la barra salta al capítulo dos (el segundo capítulo es el último ~20 % del texto).
        compose.waitUntil(15_000) { graph.playback.now.value.totalMs > 0 }
        compose.onNodeWithTag("book_seek").performTouchInput { click(percentOffset(0.97f, 0.5f)) }
        // El capítulo se deduce del fragmento actual (el contador de tiempos se refresca una vez por segundo).
        fun chapterNow() = graph.playback.now.value.let { it.segments.getOrNull(it.narration.currentIndex)?.position?.chapterIndex }
        compose.waitUntil(15_000) { chapterNow() == 1 }
        Evidence.screenshot("07_barra_capitulo_dos")
        val n = graph.playback.now.value
        Evidence.text("player_report.txt", "barra: capitulo=${chapterNow()} segmento=${n.narration.currentIndex}/${n.segments.size}\n")
        assertTrue("la barra llevó al capítulo dos", chapterNow() == 1)
    }
}
