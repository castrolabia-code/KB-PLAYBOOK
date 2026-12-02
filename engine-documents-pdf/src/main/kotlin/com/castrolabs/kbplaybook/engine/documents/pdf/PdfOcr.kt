package com.castrolabs.kbplaybook.engine.documents.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.castrolabs.kbplaybook.engine.documents.BookMetadata
import com.castrolabs.kbplaybook.engine.documents.DocumentError
import com.castrolabs.kbplaybook.engine.documents.DocumentException
import com.castrolabs.kbplaybook.engine.documents.DocumentFormat
import com.castrolabs.kbplaybook.engine.documents.DocumentImporter
import com.castrolabs.kbplaybook.engine.documents.ParsedBook
import com.castrolabs.kbplaybook.engine.documents.PdfTextCleaner
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * OCR local de PDF escaneados con ML Kit (modelo latino integrado, sin conexión).
 *
 * - Procesa página por página con progreso y cancelación.
 * - Reanudable: guarda el texto de cada página en [workDir]; al reintentar, solo procesa las que faltan.
 * - Orientación: si una página reconoce muy poco texto, prueba 90°, 180° y 270° y se queda con la mejor.
 * - Informa calidad baja cuando el reconocimiento medio por página es pobre.
 */
class PdfOcr(private val context: Context) {

    data class Progress(val page: Int, val total: Int)

    fun parse(
        file: File,
        workDir: File,
        displayName: String = file.name,
        onProgress: (Progress) -> Unit = {},
        isCancelled: () -> Boolean = { false },
    ): ParsedBook {
        workDir.mkdirs()
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use { renderer ->
                    val total = renderer.pageCount
                    if (total == 0) throw DocumentException(DocumentError.NO_TEXT, "El PDF no tiene páginas")
                    val pages = ArrayList<List<String>>(total)
                    var weakPages = 0
                    for (i in 0 until total) {
                        if (isCancelled()) throw DocumentException(DocumentError.UNSUPPORTED, "Reconocimiento cancelado; se reanudará desde la página ${i + 1}")
                        val cached = File(workDir, "page-%05d.txt".format(i))
                        val lines = if (cached.isFile) {
                            cached.readLines()
                        } else {
                            val recognized = renderer.openPage(i).use { page -> recognizePage(recognizer, page) }
                            cached.writeText(recognized.joinToString("\n"))
                            recognized
                        }
                        if (lines.sumOf { it.length } < WEAK_PAGE_CHARS) weakPages++
                        pages += lines
                        onProgress(Progress(i + 1, total))
                    }
                    val title = displayName.substringBeforeLast('.')
                    val cleaned = PdfTextCleaner(PdfTextCleaner.Options(minCharsPerPage = 15)).clean(pages, title)
                    val warnings = buildList {
                        add("Texto obtenido por reconocimiento óptico (OCR): puede contener errores.")
                        if (weakPages > total / 3) add("Calidad de reconocimiento baja en $weakPages de $total páginas: el escaneo puede ser poco legible.")
                    }
                    return DocumentImporter.withLanguage(
                        ParsedBook(
                            format = DocumentFormat.PDF,
                            metadata = BookMetadata(title = title),
                            chapters = cleaned.chapters,
                            warnings = warnings,
                            extractorVersion = "$VERSION+${PdfTextCleaner.VERSION}",
                        ),
                    )
                }
            }
        } finally {
            recognizer.close()
        }
    }

    private fun recognizePage(recognizer: com.google.mlkit.vision.text.TextRecognizer, page: PdfRenderer.Page): List<String> {
        // ~200 ppp para una página carta/A4: buen equilibrio entre precisión y memoria.
        val width = (page.width * RENDER_SCALE).toInt().coerceAtMost(MAX_WIDTH)
        val height = (width.toFloat() * page.height / page.width).toInt()
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            bmp.eraseColor(Color.WHITE)
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
            var best = run(recognizer, bmp, 0)
            if (best.sumOf { it.length } < WEAK_PAGE_CHARS) {
                for (rotation in listOf(90, 180, 270)) {
                    val candidate = run(recognizer, bmp, rotation)
                    if (candidate.sumOf { it.length } > best.sumOf { it.length } * 1.5) best = candidate
                }
            }
            return best
        } finally {
            bmp.recycle()
        }
    }

    private fun run(recognizer: com.google.mlkit.vision.text.TextRecognizer, bmp: Bitmap, rotation: Int): List<String> {
        val result: Text = Tasks.await(recognizer.process(InputImage.fromBitmap(bmp, rotation)), 60, TimeUnit.SECONDS)
        // Orden de lectura: bloques de arriba hacia abajo; en columnas, primero la izquierda.
        val blocks = result.textBlocks.sortedWith(compareBy({ columnOf(it, bmp.width) }, { it.boundingBox?.top ?: 0 }))
        return blocks.flatMap { b -> b.lines.map { it.text } + "" }
    }

    /** Columna aproximada: un bloque que empieza en la mitad derecha y es angosto pertenece a la segunda columna. */
    private fun columnOf(block: Text.TextBlock, width: Int): Int {
        val box = block.boundingBox ?: return 0
        val narrow = box.width() < width * 0.55
        return if (narrow && box.left > width * 0.45) 1 else 0
    }

    companion object {
        const val VERSION = "ocr-mlkit-1"
        private const val RENDER_SCALE = 2.8f
        private const val MAX_WIDTH = 2400
        private const val WEAK_PAGE_CHARS = 40
    }
}
