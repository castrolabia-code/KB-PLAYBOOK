package com.castrolabs.kbplaybook.engine.documents

import java.io.File

/** Punto de entrada: detecta el formato y delega en el parser correspondiente. PDF y audio se resuelven aparte. */
object DocumentImporter {
    fun parseText(file: File, displayName: String = file.name): ParsedBook {
        val format = FormatDetector.detect(file, displayName)
            ?: throw DocumentException(DocumentError.UNSUPPORTED, "Formato no reconocido")
        val book = when (format) {
            DocumentFormat.EPUB -> EpubParser().parse(file)
            DocumentFormat.TXT -> TxtParser.parse(file, displayName)
            DocumentFormat.HTML -> HtmlParser.parse(file, displayName)
            DocumentFormat.DOCX -> DocxParser.parse(file, displayName)
            DocumentFormat.FB2 -> Fb2Parser.parse(file, displayName)
            DocumentFormat.PDF -> throw DocumentException(DocumentError.UNSUPPORTED, "PDF se procesa con engine-documents-pdf")
            DocumentFormat.MP3, DocumentFormat.M4B -> throw DocumentException(DocumentError.UNSUPPORTED, "El audio se reproduce sin procesar texto")
        }
        return withLanguage(book)
    }

    fun withLanguage(book: ParsedBook): ParsedBook =
        if (book.metadata.language != null) book
        else book.copy(metadata = book.metadata.copy(language = LanguageGuess.guess(book.chapters.joinToString(" ") { it.text })))
}
