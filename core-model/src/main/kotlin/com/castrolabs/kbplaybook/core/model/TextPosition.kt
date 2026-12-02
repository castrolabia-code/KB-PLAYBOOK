package com.castrolabs.kbplaybook.core.model

/**
 * Posición estable dentro de la representación narrable de un libro.
 *
 * No depende de segundos de audio: identifica capítulo, segmento y desplazamiento
 * de caracteres dentro del segmento, de modo que sobrevive a cambios de narrador,
 * velocidad o versión del modelo de voz.
 */
data class TextPosition(
    val chapterIndex: Int,
    val segmentIndex: Int,
    val charOffset: Int = 0,
) : Comparable<TextPosition> {
    init {
        require(chapterIndex >= 0) { "chapterIndex negativo: $chapterIndex" }
        require(segmentIndex >= 0) { "segmentIndex negativo: $segmentIndex" }
        require(charOffset >= 0) { "charOffset negativo: $charOffset" }
    }

    override fun compareTo(other: TextPosition): Int =
        compareValuesBy(this, other, { it.chapterIndex }, { it.segmentIndex }, { it.charOffset })

    companion object {
        val START = TextPosition(0, 0, 0)
    }
}
