package com.castrolabs.kbplaybook.engine.documents.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** PDF "escaneado" sintético: páginas que son solo imágenes de texto. */
@RunWith(AndroidJUnit4::class)
class PdfOcrTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext

    private fun scannedPdf(pages: List<List<String>>): File {
        PDFBoxResourceLoader.init(ctx)
        val f = File(ctx.cacheDir, "escaneado-${System.nanoTime()}.pdf")
        PDDocument().use { doc ->
            for (lines in pages) {
                val bmp = Bitmap.createBitmap(1240, 1754, Bitmap.Config.ARGB_8888)
                Canvas(bmp).apply {
                    drawColor(Color.WHITE)
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 40f }
                    lines.forEachIndexed { i, l -> drawText(l, 100f, 160f + i * 60f, paint) }
                }
                val page = PDPage()
                doc.addPage(page)
                val img = JPEGFactory.createFromImage(doc, bmp, 0.9f)
                PDPageContentStream(doc, page).use { it.drawImage(img, 0f, 0f, page.mediaBox.width, page.mediaBox.height) }
                bmp.recycle()
            }
            doc.save(f)
        }
        return f
    }

    @Test
    fun reconoceTextoDePaginasEscaneadasYReanuda() {
        val pdf = scannedPdf(
            listOf(
                listOf("Capitulo 1", "", "La tarde caia sobre la ciudad y", "las luces se encendian una a una."),
                listOf("Capitulo 2", "", "Al dia siguiente salio el sol."),
            ),
        )
        val work = File(ctx.cacheDir, "ocr-work-${System.nanoTime()}")
        // Cancelar después de la primera página: la segunda queda pendiente y se reanuda luego.
        var calls = 0
        runCatching { PdfOcr(ctx).parse(pdf, work, onProgress = { calls++ }, isCancelled = { calls >= 1 }) }
        assertEquals(1, work.listFiles()!!.size)
        val book = PdfOcr(ctx).parse(pdf, work)
        val all = book.chapters.joinToString("\n") { it.title + "\n" + it.text }.lowercase()
        assertTrue(all, all.contains("tarde") && all.contains("ciudad") && all.contains("sol"))
        assertTrue(book.warnings.any { it.contains("OCR") })
        assertEquals(2, work.listFiles()!!.size)
    }
}
