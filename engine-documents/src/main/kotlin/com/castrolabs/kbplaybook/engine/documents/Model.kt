package com.castrolabs.kbplaybook.engine.documents

import com.castrolabs.kbplaybook.engine.text.RawChapter

/** Formatos reconocidos. Los de audio se reproducen directamente, sin síntesis. */
enum class DocumentFormat(val extensions: Set<String>, val isAudio: Boolean = false) {
    EPUB(setOf("epub")),
    PDF(setOf("pdf")),
    TXT(setOf("txt", "text")),
    DOCX(setOf("docx")),
    HTML(setOf("html", "htm", "xhtml")),
    FB2(setOf("fb2")),
    MP3(setOf("mp3"), isAudio = true),
    M4B(setOf("m4b", "m4a"), isAudio = true),
}

data class BookMetadata(
    val title: String? = null,
    val subtitle: String? = null,
    val authors: List<String> = emptyList(),
    val language: String? = null,
    val publisher: String? = null,
    val year: Int? = null,
    val isbn: String? = null,
    val description: String? = null,
    val genres: List<String> = emptyList(),
)

data class CoverImage(val bytes: ByteArray, val mediaType: String) {
    override fun equals(other: Any?) = other is CoverImage && mediaType == other.mediaType && bytes.contentEquals(other.bytes)
    override fun hashCode() = 31 * bytes.contentHashCode() + mediaType.hashCode()
}

/** Resultado de procesar un documento: representación interna lista para narrar. El original no se toca. */
data class ParsedBook(
    val format: DocumentFormat,
    val metadata: BookMetadata,
    val chapters: List<RawChapter>,
    val cover: CoverImage? = null,
    /** Avisos para el usuario (p. ej. "se omitieron notas al pie"). */
    val warnings: List<String> = emptyList(),
    /** Versión del extractor: forma parte de la versión del texto (claves de caché y posición). */
    val extractorVersion: String,
) {
    val totalChars: Int get() = chapters.sumOf { it.text.length }
}

enum class DocumentError {
    /** Archivo dañado o mal formado. */
    CORRUPT,
    /** Protegido con DRM o contraseña: no se intenta eludir. */
    PROTECTED,
    /** Supera los límites de seguridad (tamaño, cantidad de entradas, compresión). */
    TOO_LARGE,
    /** No tiene texto extraíble (p. ej. PDF escaneado sin OCR). */
    NO_TEXT,
    UNSUPPORTED,
}

class DocumentException(val error: DocumentError, message: String, cause: Throwable? = null) : Exception(message, cause)
