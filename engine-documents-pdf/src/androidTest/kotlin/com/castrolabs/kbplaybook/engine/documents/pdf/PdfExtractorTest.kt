package com.castrolabs.kbplaybook.engine.documents.pdf

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.castrolabs.kbplaybook.engine.documents.DocumentError
import com.castrolabs.kbplaybook.engine.documents.DocumentException
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** PDF sintéticos generados en la prueba: encabezados repetidos, números de página, capítulos, contraseña y escaneado. */
@RunWith(AndroidJUnit4::class)
class PdfExtractorTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var dir: File

    @Before
    fun setUp() {
        PDFBoxResourceLoader.init(ctx)
        dir = File(ctx.cacheDir, "pdftest").apply { deleteRecursively(); mkdirs() }
    }

    private fun makePdf(name: String, pages: List<List<String>>, protect: Boolean = false): File {
        val f = File(dir, name)
        PDDocument().use { doc ->
            doc.documentInformation.title = "Libro PDF sintético"
            doc.documentInformation.author = "Autor de Prueba"
            for (lines in pages) {
                val page = PDPage()
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, 11f)
                    cs.setLeading(14f)
                    cs.newLineAtOffset(60f, 740f)
                    lines.forEach { cs.showText(it); cs.newLine() }
                    cs.endText()
                }
            }
            if (protect) {
                doc.protect(StandardProtectionPolicy("dueño", "usuario", AccessPermission()).apply { encryptionKeyLength = 128 })
            }
            doc.save(f)
        }
        return f
    }

    private fun page(n: Int, vararg body: String) = listOf("ENCABEZADO DEL LIBRO", "") + body.toList() + listOf("", "$n")

    @Test
    fun extraeLimpiaYDetectaCapitulos() {
        val pdf = makePdf(
            "libro.pdf",
            listOf(
                page(1, "Capitulo 1", "", "La tarde caia lentamente sobre la ciudad y las luces", "de los cafes se encendian una a una mientras la gente vol-", "via a sus casas."),
                page(2, "Ana abrio la ventana para mirar la calle desierta y", "penso en su hermano que llegaria al dia siguiente."),
                page(3, "Capitulo 2", "", "Al dia siguiente salio el sol y el pueblo entero se", "reunio en la plaza para recibir al viajero."),
            ),
        )
        var progress = 0
        val book = PdfExtractor(ctx).parse(pdf, onProgress = { p, _ -> progress = p })
        assertEquals(3, progress)
        assertEquals(listOf("Capitulo 1", "Capitulo 2"), book.chapters.map { it.title })
        val c1 = book.chapters[0].text
        assertTrue(c1, c1.contains("la gente volvia a sus casas."))
        assertFalse(book.chapters.any { it.text.contains("ENCABEZADO DEL LIBRO") })
        assertEquals("Libro PDF sintético", book.metadata.title)
        assertEquals(listOf("Autor de Prueba"), book.metadata.authors)
        assertNotNull("se renderiza la primera página como posible portada", book.cover)
    }

    @Test
    fun pdfConContrasenaSeRechaza() {
        val pdf = makePdf("protegido.pdf", listOf(listOf("Texto secreto de la primera pagina con contenido.")), protect = true)
        val e = runCatching { PdfExtractor(ctx).parse(pdf) }.exceptionOrNull() as DocumentException
        assertEquals(DocumentError.PROTECTED, e.error)
    }

    @Test
    fun pdfSinTextoRequiereOcr() {
        val pdf = makePdf("escaneado.pdf", List(5) { emptyList() })
        val e = runCatching { PdfExtractor(ctx).parse(pdf) }.exceptionOrNull() as DocumentException
        assertEquals(DocumentError.NO_TEXT, e.error)
    }

    @Test
    fun archivoDanadoEsCorrupto() {
        val f = File(dir, "roto.pdf").apply { writeBytes("%PDF-1.4\nbasura sin estructura".toByteArray()) }
        val e = runCatching { PdfExtractor(ctx).parse(f) }.exceptionOrNull() as DocumentException
        assertTrue(e.error == DocumentError.CORRUPT || e.error == DocumentError.NO_TEXT)
    }
}
