package com.castrolabs.kbplaybook.engine.text

import java.text.Normalizer

/**
 * Prepara texto extraído de un documento para narración.
 *
 * Nunca modifica el archivo original: opera sobre una copia en memoria y solo
 * aplica transformaciones tipográficas reversibles en significado (no resume,
 * no reescribe y no completa contenido). Cada filtro puede desactivarse.
 */
class TextNormalizer(private val options: Options = Options()) {

    data class Options(
        /** Une "pala-\nbra" en "palabra" cuando ambos lados son letras y sigue minúscula. */
        val joinHyphenatedLineBreaks: Boolean = true,
        /** Un salto de línea simple dentro de un párrafo se convierte en espacio. */
        val unwrapSingleLineBreaks: Boolean = true,
        /** Elimina el guion blando U+00AD. */
        val removeSoftHyphens: Boolean = true,
    )

    /** Devuelve los párrafos normalizados, sin párrafos vacíos. */
    fun paragraphs(raw: String): List<String> {
        var text = Normalizer.normalize(raw, Normalizer.Form.NFC)
        text = text.replace("\r\n", "\n").replace('\r', '\n')
        text = text.replace('\u000C', '\n') // salto de página de PDF
        if (options.removeSoftHyphens) text = text.replace("­", "")
        text = text.replace(' ', ' ').replace(' ', ' ').replace(' ', ' ')
        text = text.replace('\t', ' ')
        if (options.joinHyphenatedLineBreaks) {
            text = HYPHEN_BREAK.replace(text) { m -> m.groupValues[1] + m.groupValues[2] }
        }
        return PARAGRAPH_BREAK.split(text)
            .map { para ->
                val unwrapped = if (options.unwrapSingleLineBreaks) para.replace('\n', ' ') else para
                MULTI_SPACE.replace(unwrapped, " ").trim()
            }
            .filter { it.isNotEmpty() }
    }

    private companion object {
        // letra + guion (o guion de división U+2010) + salto + minúscula
        val HYPHEN_BREAK = Regex("(\\p{L})[-‐][ ]*\\n[ ]*(\\p{Ll})")
        val PARAGRAPH_BREAK = Regex("\\n[ ]*\\n+")
        val MULTI_SPACE = Regex("[ ]{2,}")
    }
}
