package com.castrolabs.kbplaybook

import android.content.ComponentName
import android.net.Uri
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.castrolabs.kbplaybook.narration.VoiceSource
import com.castrolabs.kbplaybook.service.PlaybackService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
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
 * Un controlador externo (como la notificación, un auricular o el auto) se conecta al servicio multimedia,
 * ve los metadatos del libro y controla la narración: pausa, reanudación y capítulo siguiente.
 */
@RunWith(AndroidJUnit4::class)
class MediaSessionTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val graph get() = (ctx.applicationContext as KbApp).graph
    private var bookId: String? = null

    private fun epub(): File {
        val f = File(ctx.cacheDir, "session-${System.nanoTime()}.epub")
        ZipOutputStream(f.outputStream()).use { z ->
            fun put(n: String, s: String) { z.putNextEntry(ZipEntry(n)); z.write(s.toByteArray()); z.closeEntry() }
            put("mimetype", "application/epub+zip")
            put("META-INF/container.xml", "<container><rootfiles><rootfile full-path=\"c.opf\"/></rootfiles></container>")
            put("c.opf", """<package><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>Libro de la sesión</dc:title><dc:creator>Autora de Prueba</dc:creator></metadata>
<manifest><item id="a" href="a.xhtml" media-type="application/xhtml+xml"/><item id="b" href="b.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="a"/><itemref idref="b"/></spine></package>""")
            put("a.xhtml", "<html><body><h1>Primero</h1><p>" + "Una frase larga para que la narración dure varios segundos en el emulador de pruebas. ".repeat(6) + "</p></body></html>")
            put("b.xhtml", "<html><body><h1>Segundo</h1><p>El segundo capítulo empieza aquí y sigue un rato más.</p></body></html>")
        }
        return f
    }

    @After
    fun cleanup(): Unit = runBlocking {
        withContext(Dispatchers.Main) { graph.playback.stop() }
        bookId?.let { graph.library.remove(listOf(it)) }
        graph.voiceSettings.source = VoiceSource.NEURAL
    }

    @Test
    fun controladorExternoVeMetadatosYControla(): Unit = runBlocking {
        graph.voiceSettings.source = VoiceSource.SYSTEM
        val book = graph.library.import(Uri.fromFile(epub()), false, null) {}
        bookId = book.id
        val token = SessionToken(ctx, ComponentName(ctx, PlaybackService::class.java))
        val controller = withContext(Dispatchers.Main) { MediaController.Builder(ctx, token).buildAsync() }.get(15, TimeUnit.SECONDS)
        try {
            withContext(Dispatchers.Main) { graph.playback.play(book.id) }
            val started = withTimeoutOrNull(40_000) { while (!withContext(Dispatchers.Main) { controller.isPlaying }) delay(250); true }
            if (started == null) {
                val diag = withContext(Dispatchers.Main) { graph.playback.diagnostics() + " controlador.isPlaying=${controller.isPlaying}" }
                Evidence.text("session_report.txt", "NO_ARRANCA $diag\n")
                throw AssertionError("la narración no arrancó en 40 s: $diag")
            }
            val meta = withContext(Dispatchers.Main) { controller.mediaMetadata }
            assertEquals("Libro de la sesión", meta.albumTitle?.toString())
            assertEquals("Primero", meta.title?.toString())
            assertTrue("capítulo siguiente disponible para el controlador", withContext(Dispatchers.Main) { controller.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT) })

            withContext(Dispatchers.Main) { controller.pause() }
            withTimeout(10_000) { while (withContext(Dispatchers.Main) { controller.isPlaying }) delay(200) }
            withContext(Dispatchers.Main) { controller.play() }
            withTimeout(10_000) { while (!withContext(Dispatchers.Main) { controller.isPlaying }) delay(200) }

            // "Siguiente" de un auricular o de la notificación = capítulo siguiente.
            withContext(Dispatchers.Main) { controller.seekToNext() }
            withTimeout(30_000) { while (graph.playback.now.value.currentChapter != 1) delay(250) }
            Evidence.text("session_report.txt", "metadatos=${meta.albumTitle}/${meta.title}/${meta.artist} pausa_reanudar=ok siguiente_capitulo=${graph.playback.now.value.currentChapter}\n")
        } finally {
            withContext(Dispatchers.Main) { controller.release() }
        }
    }
}
