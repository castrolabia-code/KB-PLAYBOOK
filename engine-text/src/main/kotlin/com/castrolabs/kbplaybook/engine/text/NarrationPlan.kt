package com.castrolabs.kbplaybook.engine.text

import com.castrolabs.kbplaybook.core.model.TextPosition

/** Capítulo ya preparado para narrar: lista ordenada de segmentos. */
data class PreparedChapter(
    val index: Int,
    val title: String,
    val segments: List<PreparedSegment>,
)

/** Segmento narrable con su posición estable y el párrafo de origen. */
data class PreparedSegment(
    val position: TextPosition,
    val paragraphIndex: Int,
    val text: String,
)

/** Texto de entrada de un capítulo (título y contenido crudo extraído). */
data class RawChapter(val title: String, val text: String)

/**
 * Convierte capítulos crudos en un plan de narración segmentado y direccionable
 * mediante [TextPosition]. Determinista: la misma entrada produce el mismo plan,
 * condición necesaria para que las claves de la caché de audio sean estables.
 */
class NarrationPlanner(
    private val normalizer: TextNormalizer = TextNormalizer(),
    private val segmenter: SentenceSegmenter = SentenceSegmenter(),
) {
    fun prepare(chapters: List<RawChapter>): List<PreparedChapter> =
        chapters.mapIndexed { chapterIndex, raw ->
            val segments = mutableListOf<PreparedSegment>()
            normalizer.paragraphs(raw.text).forEachIndexed { paragraphIndex, paragraph ->
                segmenter.segment(paragraph).forEach { seg ->
                    segments += PreparedSegment(
                        position = TextPosition(chapterIndex, segments.size),
                        paragraphIndex = paragraphIndex,
                        text = seg.text,
                    )
                }
            }
            PreparedChapter(chapterIndex, raw.title, segments)
        }
}
