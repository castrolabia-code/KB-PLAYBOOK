package com.castrolabs.kbplaybook

import android.content.ComponentName
import android.net.Uri
import android.os.Bundle
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.media3.session.MediaBrowser
import androidx.media3.session.SessionToken
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.castrolabs.kbplaybook.narration.VoiceSource
import com.castrolabs.kbplaybook.service.AutoLibrary
import com.castrolabs.kbplaybook.service.PlaybackService
import com.castrolabs.kbplaybook.settings.ListeningMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Fase 6: navegación de la biblioteca como la hace Android Auto (MediaBrowser real contra el servicio),
 * reproducción de un libro elegido desde el navegador, y capturas de los modos Auto, Estudio e Inmersivo.
 * Datos sintéticos.
 */
@RunWith(AndroidJUnit4::class)
class ModesAndAutoTest {
    @get:org.junit.Rule
    val compose = createAndroidComposeRule<MainActivity>()
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val graph get() = (ctx.applicationContext as KbApp).graph
    private var bookId: String? = null
    private val title = "Cuaderno sintético de modos"

    private fun epub(): File {
        val f = File(ctx.cacheDir, "modes-${System.nanoTime()}.epub")
        ZipOutputStream(f.outputStream()).use { z ->
            fun put(n: String, s: String) { z.putNextEntry(ZipEntry(n)); z.write(s.toByteArray()); z.closeEntry() }
            put("mimetype", "application/epub+zip")
            put("META-INF/container.xml", "<container><rootfiles><rootfile full-path=\"c.opf\"/></rootfiles></container>")
            put("c.opf", """<package><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>$title</dc:title><dc:creator>Castro Labs Pruebas</dc:creator><dc:language>es</dc:language></metadata>
<manifest><item id="a" href="a.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="a"/></spine></package>""")
            put("a.xhtml", "<html><body><h1>Primera lección</h1><p>La fotosíntesis convierte la luz en energía química. Las hojas capturan la luz del sol.</p><p>El agua sube desde las raíces. El oxígeno sale por los estomas.</p></body></html>")
        }
        return f
    }

    @After
    fun cleanup() = runBlocking {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            graph.playback.stop()
            graph.settings.update { it.copy(listeningMode = ListeningMode.NORMAL) }
        }
        bookId?.let { graph.library.remove(listOf(it)) }
        graph.voiceSettings.source = VoiceSource.NEURAL
    }

    @Test
    fun androidAutoNavegaYReproduce(): Unit = runBlocking {
        graph.voiceSettings.source = VoiceSource.SYSTEM
        val book = graph.library.import(Uri.fromFile(epub()), false, null) {}
        bookId = book.id
        val token = SessionToken(ctx, ComponentName(ctx, PlaybackService::class.java))
        val browser = withContext(Dispatchers.Main) { MediaBrowser.Builder(ctx, token).buildAsync() }.get(15, TimeUnit.SECONDS)
        val report = StringBuilder()
        // Las llamadas al navegador se hacen en el hilo principal, pero se espera el resultado fuera de él
        // (si se espera en el principal, la respuesta nunca llega).
        fun <T> main(block: () -> com.google.common.util.concurrent.ListenableFuture<T>): T = runBlocking { withContext(Dispatchers.Main) { block() } }.get(15, TimeUnit.SECONDS)
        try {
            val root = main { browser.getLibraryRoot(null) }.value!!
            val sections = main { browser.getChildren(root.mediaId, 0, 50, null) }.value!!
            report.append("raiz=").append(sections.map { it.mediaMetadata.title }).append('\n')
            assertEquals(listOf(AutoLibrary.CONTINUE, AutoLibrary.ALL, AutoLibrary.FAVORITES, AutoLibrary.RECENT, AutoLibrary.COLLECTIONS), sections.map { it.mediaId })
            val all = main { browser.getChildren(AutoLibrary.ALL, 0, 100, null) }.value!!
            report.append("biblioteca=").append(all.map { it.mediaMetadata.title }).append('\n')
            val item = all.first { it.mediaId == AutoLibrary.BOOK_PREFIX + book.id }
            assertTrue(item.mediaMetadata.isPlayable == true)
            main { browser.search("cuaderno", null) }
            val found = main { browser.getSearchResult("cuaderno", 0, 20, null) }.value!!
            report.append("busqueda=").append(found.map { it.mediaMetadata.title }).append('\n')
            assertTrue(found.any { it.mediaId == item.mediaId })
            // Elegir el libro como lo haría el auto.
            withContext(Dispatchers.Main) { browser.setMediaItem(item); browser.prepare(); browser.play() }
            val deadline = System.currentTimeMillis() + 30_000
            while (System.currentTimeMillis() < deadline) {
                if (graph.playback.now.value.book?.id == book.id) break
                Thread.sleep(250)
            }
            val diag = withContext(Dispatchers.Main) { graph.playback.diagnostics() }
            report.append("tras_elegir: ").append(diag).append('\n')
            Evidence.text("auto_report.txt", report.toString())
            // Lo que se verifica es que el libro elegido en el auto quedó cargado en el reproductor de la app.
            assertEquals(book.id, graph.playback.now.value.book?.id)
        } finally {
            withContext(Dispatchers.Main) { browser.release() }
        }
    }

    @Test
    fun modosAutoEstudioEInmersivo() {
        graph.voiceSettings.source = VoiceSource.SYSTEM
        val book = runBlocking { graph.library.import(Uri.fromFile(epub()), false, null) {} }
        bookId = book.id
        compose.runOnUiThread { graph.playback.play(book.id) }
        compose.waitUntil(15_000) { compose.onAllNodesWithText(title).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText(title).onFirst().performClick() // mini reproductor → reproductor completo
        compose.waitUntil(30_000) { graph.playback.now.value.narration.playing || graph.playback.now.value.narration.error != null }
        val report = StringBuilder()
        for ((mode, name) in listOf(ListeningMode.DRIVE to "06_modo_auto", ListeningMode.STUDY to "07_modo_estudio", ListeningMode.IMMERSIVE to "08_modo_inmersivo")) {
            compose.runOnUiThread { graph.settings.update { it.copy(listeningMode = mode) } }
            compose.waitForIdle()
            Thread.sleep(1_500)
            Evidence.screenshot(name)
            report.append(mode).append(": titulo_visible=").append(compose.onAllNodesWithText(title).fetchSemanticsNodes().isNotEmpty()).append('\n')
        }
        // En Estudio el texto del capítulo se ve y se puede tocar para saltar.
        compose.runOnUiThread { graph.settings.update { it.copy(listeningMode = ListeningMode.STUDY) } }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("El agua sube desde las raíces.", substring = true).fetchSemanticsNodes().isNotEmpty() }
        Evidence.text("modes_report.txt", report.toString())
    }
}
