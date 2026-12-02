package com.castrolabs.kbplaybook.engine.text

/**
 * Fragmento narrable de un párrafo.
 * [start] y [end] son índices en el párrafo de origen: `paragraph.substring(start, end) == text`.
 */
data class TextSegment(val text: String, val start: Int, val end: Int)

/**
 * Divide párrafos en oraciones aptas para síntesis, con reglas para español
 * (signos ¿¡, diálogos con raya, abreviaturas, iniciales) que también sirven
 * para inglés y otras lenguas latinas.
 *
 * Las oraciones más largas que [maxChars] se cortan en límites secundarios
 * (; : , —) o, en última instancia, en un espacio; nunca en medio de una palabra
 * salvo que la palabra sola supere el límite.
 */
class SentenceSegmenter(
    private val maxChars: Int = 400,
    extraAbbreviations: Set<String> = emptySet(),
) {
    init {
        require(maxChars >= 40) { "maxChars demasiado chico: $maxChars" }
    }

    private val abbreviations: Set<String> =
        (DEFAULT_ABBREVIATIONS + extraAbbreviations).map { it.lowercase() }.toSet()

    fun segment(paragraph: String): List<TextSegment> {
        val result = mutableListOf<TextSegment>()
        var sentenceStart = skipSpaces(paragraph, 0)
        var i = sentenceStart
        while (i < paragraph.length) {
            val c = paragraph[i]
            if (c in TERMINATORS) {
                var end = i + 1
                while (end < paragraph.length && (paragraph[end] in TERMINATORS || paragraph[end] in CLOSERS)) end++
                if (isSentenceBoundary(paragraph, i, end)) {
                    addSentence(paragraph, sentenceStart, end, result)
                    sentenceStart = skipSpaces(paragraph, end)
                    i = sentenceStart
                    continue
                }
                i = end
                continue
            }
            i++
        }
        if (sentenceStart < paragraph.length) addSentence(paragraph, sentenceStart, paragraph.length, result)
        return result
    }

    private fun isSentenceBoundary(p: String, terminatorIndex: Int, end: Int): Boolean {
        if (end >= p.length) return true
        if (!p[end].isWhitespace()) return false // "3.14", "EE.UU.", "www.x.com"
        if (p[terminatorIndex] == '.' && p.getOrNull(terminatorIndex - 1) != '.') {
            val word = wordBefore(p, terminatorIndex)
            if (word.length == 1 && word[0].isUpperCase()) return false // iniciales: "J. R. R."
            if (word.lowercase() in abbreviations) return false
        }
        // Mirar el primer carácter significativo siguiente, saltando aperturas y rayas.
        var j = end
        while (j < p.length && (p[j].isWhitespace() || p[j] in OPENERS)) j++
        if (j >= p.length) return true
        val next = p[j]
        // "—¿Vienes? —preguntó." o "¡Ay!, dijo": continúa la misma oración.
        if (next.isLowerCase()) return false
        if (next == ',' || next == ';' || next == ':') return false
        return true
    }

    private fun wordBefore(p: String, index: Int): String {
        var s = index
        while (s > 0 && (p[s - 1].isLetter() || p[s - 1] == '.')) s--
        // Para "p.ej." conservamos los puntos internos.
        return p.substring(s, index)
    }

    private fun addSentence(p: String, start: Int, endExclusive: Int, out: MutableList<TextSegment>) {
        var end = endExclusive
        while (end > start && p[end - 1].isWhitespace()) end--
        if (end <= start) return
        if (end - start <= maxChars) {
            out += TextSegment(p.substring(start, end), start, end)
        } else {
            splitLong(p, start, end, out)
        }
    }

    private fun splitLong(p: String, start: Int, end: Int, out: MutableList<TextSegment>) {
        var s = start
        while (end - s > maxChars) {
            val limit = s + maxChars
            var cut = lastIndexOfAny(p, SECONDARY_BREAKS, s + maxChars / 3, limit)?.plus(1)
            if (cut == null) cut = lastSpace(p, s + 1, limit)
            if (cut == null) cut = limit // una "palabra" más larga que el límite
            var segEnd = cut
            while (segEnd > s && p[segEnd - 1].isWhitespace()) segEnd--
            out += TextSegment(p.substring(s, segEnd), s, segEnd)
            s = skipSpaces(p, cut)
        }
        if (s < end) out += TextSegment(p.substring(s, end), s, end)
    }

    private fun lastIndexOfAny(p: String, chars: Set<Char>, from: Int, toExclusive: Int): Int? {
        var k = toExclusive - 1
        while (k >= from) {
            if (p[k] in chars && (k + 1 >= p.length || p[k + 1].isWhitespace())) return k
            k--
        }
        return null
    }

    private fun lastSpace(p: String, from: Int, toInclusive: Int): Int? {
        var k = minOf(toInclusive, p.length - 1)
        while (k >= from) {
            if (p[k].isWhitespace()) return k
            k--
        }
        return null
    }

    private fun skipSpaces(p: String, from: Int): Int {
        var k = from
        while (k < p.length && p[k].isWhitespace()) k++
        return k
    }

    companion object {
        private val TERMINATORS = setOf('.', '!', '?', '…')
        private val CLOSERS = setOf('"', '»', '”', '’', '\'', ')', ']')
        private val OPENERS = setOf('"', '«', '“', '‘', '\'', '(', '[', '¿', '¡', '—', '–', '-')
        private val SECONDARY_BREAKS = setOf(';', ':', ',', '—')

        /**
         * Abreviaturas frecuentes (sin el punto final). "etc." no se incluye a propósito:
         * suele cerrar oraciones; si la sigue una minúscula, la regla general evita el corte.
         */
        val DEFAULT_ABBREVIATIONS = setOf(
            // español
            "sr", "sra", "srta", "sres", "dr", "dra", "lic", "ing", "arq", "prof", "profa", "gral", "cnel",
            "ud", "uds", "vd", "vds", "dña", "sto", "sta", "pág", "págs", "cap", "caps", "vol",
            "vols", "núm", "nro", "art", "aprox", "tel", "av", "avda", "fig", "ej", "p.ej", "cía",
            "s.a", "ee.uu", "a.c", "d.c", "a.m", "p.m", "vs", "op", "cit", "ed", "eds", "trad",
            // inglés
            "mr", "mrs", "ms", "jr", "st", "e.g", "i.e", "inc", "ltd", "co",
        )
    }
}
