package com.castrolabs.kbplaybook.engine.documents.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.castrolabs.kbplaybook.engine.documents.BookMetadata
import com.castrolabs.kbplaybook.engine.documents.CoverImage
import com.castrolabs.kbplaybook.engine.documents.DocumentError
import com.castrolabs.kbplaybook.engine.documents.DocumentException
import com.castrolabs.kbplaybook.engine.documents.DocumentFormat
import com.castrolabs.kbplaybook.engine.documents.DocumentImporter
import com.castrolabs.kbplaybook.engine.documents.Isbn
import com.castrolabs.kbplaybook.engine.documents.ParsedBook
import com.castrolabs.kbplaybook.engine.documents.PdfTextCleaner
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Extracción de texto de PDF con PdfBox-Android (Apache-2.0), página por página, con progreso y
 * cancelación. La limpieza (encabezados, pies, números de página, guiones, párrafos y capítulos) la hace
 * [PdfTextCleaner] en Kotlin puro. Los PDF con contraseña de apertura se rechazan (no se eluden).
 */
class PdfExtractor(context: Context, private val options: PdfTextCleaner.Options = PdfTextCleaner.Options()) {

    init {
        PDFBoxResourceLoader.init(context.applicationContext)
    }

    fun parse(
        file: File,
        displayName: String = file.name,
        onProgress: (page: Int, total: Int) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false },
    ): ParsedBook {
        val doc = try {
            // Archivo temporal en disco en lugar de memoria: libros grandes en equipos de 3 GB de RAM.
            PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly())
        } catch (e: InvalidPasswordException) {
            throw DocumentException(DocumentError.PROTECTED, "PDF protegido con contraseña", e)
        } catch (e: Exception) {
            throw DocumentException(DocumentError.CORRUPT, "PDF dañado: ${e.message}", e)
        }
        doc.use { d ->
            if (d.isEncrypted && !d.currentAccessPermission.canExtractContent()) {
                throw DocumentException(DocumentError.PROTECTED, "El PDF no permite extraer su contenido")
            }
            val total = d.numberOfPages
            val stripper = PDFTextStripper().apply {
                sortByPosition = false // respeta el orden del flujo de contenido (mejor con columnas)
                lineSeparator = "\n"
            }
            val pages = ArrayList<List<String>>(total)
            for (p in 1..total) {
                if (isCancelled()) throw DocumentException(DocumentError.UNSUPPORTED, "Importación cancelada")
                stripper.startPage = p
                stripper.endPage = p
                val text = runCatching { stripper.getText(d) }.getOrDefault("")
                pages += text.split('\n')
                onProgress(p, total)
            }
            val info = d.documentInformation
            val title = info?.title?.takeIf { it.isNotBlank() } ?: displayName.substringBeforeLast('.')
            val cleaned = PdfTextCleaner(options).clean(pages, title)
            val firstPagesText = pages.take(4).flatten().joinToString(" ")
            val book = ParsedBook(
                format = DocumentFormat.PDF,
                metadata = BookMetadata(
                    title = title,
                    authors = listOfNotNull(info?.author?.takeIf { it.isNotBlank() }),
                    description = info?.subject?.takeIf { it.isNotBlank() },
                    isbn = Regex("(?:ISBN[-: ]*)?(97[89][- 0-9]{10,16}|[0-9][- 0-9]{8,11}[0-9X])").findAll(firstPagesText)
                        .firstNotNullOfOrNull { Isbn.extract(it.value) },
                ),
                chapters = cleaned.chapters,
                cover = renderFirstPage(file),
                warnings = buildList {
                    if (cleaned.removedHeaderFooterLines > 0) add("Se quitaron ${cleaned.removedHeaderFooterLines} líneas de encabezado o pie de página repetidas.")
                    if (cleaned.removedPageNumbers > 0) add("Se quitaron ${cleaned.removedPageNumbers} números de página.")
                },
                extractorVersion = "${VERSION}+${PdfTextCleaner.VERSION}",
            )
            return DocumentImporter.withLanguage(book)
        }
    }

    /** Posible portada: render de la primera página con el renderizador del sistema. */
    private fun renderFirstPage(file: File): CoverImage? = runCatching {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { r ->
                if (r.pageCount == 0) return null
                r.openPage(0).use { page ->
                    val width = 600
                    val height = (width.toFloat() * page.height / page.width).toInt().coerceIn(1, 1200)
                    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    val out = ByteArrayOutputStream()
                    bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
                    bmp.recycle()
                    CoverImage(out.toByteArray(), "image/jpeg")
                }
            }
        }
    }.getOrNull()

    companion object {
        const val VERSION = "pdfbox-1"
    }
}
