package com.castrolabs.kbplaybook.engine.text

/** Tramo de un segmento: lo dice el narrador o es diálogo de un personaje. */
data class SpeechSpan(val text: String, val dialogue: Boolean)

/**
 * Separa diálogo y narración dentro de un segmento, solo con reglas fiables:
 * - **Raya** (convención del español): si el párrafo empieza con raya, cada raya alterna diálogo e inciso del narrador
 *   ("—¿Vienes? —preguntó Ana—. Ya es tarde."). Una raya dentro de un párrafo narrativo es un inciso, no diálogo.
 * - **Comillas** « » y “ ”: solo si en el párrafo están balanceadas; las comillas rectas (") se ignoran por ambiguas.
 *
 * El estado se arrastra entre los segmentos del mismo párrafo. Si no hay diálogo, devuelve el texto original intacto.
 */
object DialogueSplitter {
    private val DASHES = setOf('—', '–', '―')
    private val OPEN = setOf('«', '“')
    private val CLOSE = setOf('»', '”')

    /** Tramos del segmento [i] del plan, teniendo en cuenta los segmentos anteriores de su párrafo. */
    fun spansFor(plan: List<PreparedSegment>, i: Int): List<SpeechSpan> {
        val seg = plan[i]
        fun same(s: PreparedSegment) = s.paragraphIndex == seg.paragraphIndex && s.position.chapterIndex == seg.position.chapterIndex
        var start = i
        while (start > 0 && same(plan[start - 1])) start--
        var end = i
        while (end < plan.lastIndex && same(plan[end + 1])) end++
        return spans(plan.subList(start, end + 1).map { it.text }, i - start)
    }

    fun spans(paragraph: List<String>, index: Int): List<SpeechSpan> {
        val text = paragraph[index]
        val first = paragraph.firstOrNull()?.trimStart()?.firstOrNull()
        val dashMode = first != null && first in DASHES
        val all = paragraph.joinToString(" ")
        val quoteMode = !dashMode && all.count { it == '«' } == all.count { it == '»' } && all.count { it == '“' } == all.count { it == '”' } &&
            all.any { it in OPEN }
        if (!dashMode && !quoteMode) return listOf(SpeechSpan(text, false))

        var inDialogue = false
        // Estado al empezar este segmento.
        for (k in 0 until index) for (c in paragraph[k]) inDialogue = step(c, inDialogue, dashMode) ?: inDialogue

        val out = mutableListOf<SpeechSpan>()
        val sb = StringBuilder()
        var current = inDialogue
        for (c in text) {
            val next = step(c, current, dashMode)
            if (next != null) {
                if (sb.isNotEmpty()) { out += SpeechSpan(sb.toString(), current); sb.clear() }
                current = next
            } else sb.append(c)
        }
        if (sb.isNotEmpty()) out += SpeechSpan(sb.toString(), current)
        return normalize(out).ifEmpty { listOf(SpeechSpan(text, false)) }.let { spans ->
            if (spans.none { it.dialogue }) listOf(SpeechSpan(text, false)) else spans
        }
    }

    /** Nuevo estado si [c] es un marcador; null si es texto. */
    private fun step(c: Char, inDialogue: Boolean, dashMode: Boolean): Boolean? = when {
        dashMode && c in DASHES -> !inDialogue
        !dashMode && c in OPEN -> true
        !dashMode && c in CLOSE -> false
        else -> null
    }

    /** Une tramos sin letras ni números (puntuación suelta) al anterior y fusiona tramos contiguos del mismo tipo. */
    private fun normalize(spans: List<SpeechSpan>): List<SpeechSpan> {
        val out = mutableListOf<SpeechSpan>()
        for (s in spans) {
            val speakable = s.text.any { it.isLetterOrDigit() }
            val last = out.lastOrNull()
            when {
                !speakable && last != null -> out[out.lastIndex] = last.copy(text = last.text + s.text)
                !speakable -> continue
                last != null && last.dialogue == s.dialogue -> out[out.lastIndex] = last.copy(text = last.text + s.text)
                else -> out += s
            }
        }
        return out.map { it.copy(text = it.text.trim()) }.filter { it.text.isNotEmpty() }
    }
}
