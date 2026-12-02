package com.castrolabs.kbplaybook

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.castrolabs.kbplaybook.engine.documents.DocumentError
import com.castrolabs.kbplaybook.engine.documents.DocumentException
import com.castrolabs.kbplaybook.engine.documents.DocumentFormat
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Importación real en el dispositivo: copia administrada, duplicados, capítulos, DRM y original intacto. */
@RunWith(AndroidJUnit4::class)
class BookImportTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val store get() = (ctx.applicationContext as KbApp).graph.books

    private fun epub(name: String, drm: Boolean = false): File {
        val f = File(ctx.cacheDir, name)
        fun x(body: String) = "<html xmlns=\"http://www.w3.org/1999/xhtml\"><body>$body</body></html>"
        ZipOutputStream(f.outputStream()).use { z ->
            fun put(n: String, s: String) { z.putNextEntry(ZipEntry(n)); z.write(s.toByteArray()); z.closeEntry() }
            put("mimetype", "application/epub+zip")
            put("META-INF/container.xml", "<container><rootfiles><rootfile full-path=\"c.opf\"/></rootfiles></container>")
            if (drm) put("META-INF/rights.xml", "<rights/>")
            put("c.opf", """<package><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>Libro importado</dc:title><dc:creator>Prueba</dc:creator></metadata>
<manifest><item id="a" href="a.xhtml" media-type="application/xhtml+xml"/><item id="b" href="b.xhtml" media-type="application/xhtml+xml"/></manifest>
<spine><itemref idref="a"/><itemref idref="b"/></spine></package>""")
            put("a.xhtml", x("<h1>Uno</h1><p>Primer capítulo sintético.</p>"))
            put("b.xhtml", x("<h1>Dos</h1><p>Segundo capítulo sintético.</p>"))
        }
        return f
    }

    @Test
    fun importaDetectaDuplicadoYNoTocaElOriginal() {
        val original = epub("original-${System.nanoTime()}.epub")
        val bytesBefore = original.readBytes()
        val book = store.import(Uri.fromFile(original))
        assertEquals(DocumentFormat.EPUB, book.format)
        assertEquals("Libro importado", book.title)
        assertEquals(listOf("Uno", "Dos"), store.chapters(book.id).map { it.title })
        val again = store.import(Uri.fromFile(original))
        assertEquals("el mismo contenido es un duplicado", book.id, again.id)
        assertEquals(1, store.list().count { it.id == book.id })
        store.delete(book.id)
        assertTrue("quitar de la app no borra el original", original.isFile)
        assertArrayEquals("el original queda intacto", bytesBefore, original.readBytes())
        Evidence.text("import_report.txt", "id=${book.id}\ntitle=${book.title}\nchapters=${book.chapterCount}\nduplicado=ok\noriginal_intacto=ok\n")
    }

    @Test
    fun epubConDrmSeRechaza() {
        val e = runCatching { store.import(Uri.fromFile(epub("drm.epub", drm = true))) }.exceptionOrNull()
        assertEquals(DocumentError.PROTECTED, (e as DocumentException).error)
    }
}
