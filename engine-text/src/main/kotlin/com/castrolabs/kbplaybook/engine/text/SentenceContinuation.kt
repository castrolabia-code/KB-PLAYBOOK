package com.castrolabs.kbplaybook.engine.text

/**
 * Fragmentos que no terminan una oración (Fase 9.2, pausas donde no hay signos).
 *
 * El plan corta en fragmentos las oraciones de más de 400 caracteres, y algunos libros parten una oración en dos
 * párrafos (EPUB mal convertidos, saltos de página). Cada fragmento se sintetiza por separado y Supertonic agrega un
 * punto a todo texto que no termina en puntuación (sherpa-onnx, `PreprocessText`): el corte sonaba como fin de oración,
 * con pausa de punto. A esos fragmentos se les agrega una coma, que el modelo entona como continuación, y no se les
 * suma la pausa de párrafo. El texto mostrado no cambia.
 */
object SentenceContinuation {
    private const val PUNCTUATION = ".!?…;:,"
    private const val CLOSERS = "\"'»”’)]"

    /** true si [text] termina en puntuación (ignorando comillas y paréntesis de cierre). */
    fun endsWithPunctuation(text: String): Boolean {
        val t = text.trimEnd().trimEnd { it in CLOSERS }.trimEnd()
        return t.isEmpty() || t.last() in PUNCTUATION
    }

    /**
     * true si el segmento [i] deja la oración abierta y la sigue el segmento [i]+1: es un corte de una oración larga
     * dentro del mismo párrafo, o el párrafo siguiente empieza en minúscula (oración partida entre párrafos).
     */
    fun continues(plan: List<PreparedSegment>, i: Int): Boolean {
        if (i >= plan.lastIndex) return false
        val seg = plan[i]
        val next = plan[i + 1]
        if (next.position.chapterIndex != seg.position.chapterIndex) return false
        if (endsWithPunctuation(seg.text)) return false
        if (next.paragraphIndex == seg.paragraphIndex) return true
        return next.text.firstOrNull { it.isLetterOrDigit() }?.isLowerCase() == true
    }

    /** Texto para sintetizar un fragmento que continúa: con coma final si no termina en puntuación. */
    fun mark(text: String): String {
        if (endsWithPunctuation(text)) return text
        val t = text.trimEnd()
        // Una raya o un guion final (inciso abierto) pasa a coma.
        return t.trimEnd('—', '–', '-').trimEnd() + ","
    }
}
