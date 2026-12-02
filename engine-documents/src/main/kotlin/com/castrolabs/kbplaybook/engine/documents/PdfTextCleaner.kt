package com.castrolabs.kbplaybook.engine.documents

import com.castrolabs.kbplaybook.engine.text.RawChapter

/**
 * Reconstruye texto narrable a partir de las líneas de cada página de un PDF (la extracción la hace
 * engine-documents-pdf). Todos los filtros son configurables, porque pueden equivocarse en libros raros.
 */
class PdfTextCleaner(private val options: Options = Options()) {

    data class Options(
        val removeRepeatedHeadersFooters: Boolean = true,
        val removePageNumbers: Boolean = true,
        val joinHyphenation: Boolean = true,
        /** Una línea se considera encabezado/pie repetido si aparece en al menos esta fracción de páginas. */
        val repeatedFraction: Double = 0.4,
        /** Promedio de caracteres por página por debajo del cual el PDF se considera escaneado. */
        val minCharsPerPage: Int = 40,
    )

    data class Result(val chapters: List<RawChapter>, val removedHeaderFooterLines: Int, val removedPageNumbers: Int)

    fun clean(pages: List<List<String>>, title: String): Result {
        val trimmed = pages.map { p -> p.map { it.trim() } }
        val totalChars = trimmed.sumOf { p -> p.sumOf { it.length } }
        if (trimmed.isEmpty() || totalChars / trimmed.size < options.minCharsPerPage) {
            throw DocumentException(DocumentError.NO_TEXT, "El PDF no tiene texto extraíble (posiblemente escaneado): requiere OCR")
        }
        val repeated = if (options.removeRepeatedHeadersFooters) repeatedEdgeLines(trimmed) else emptySet()
        var removedHF = 0
        var removedNum = 0
        val lines = mutableListOf<String>()
        for (page in trimmed) {
            val nonEmpty = page.withIndex().filter { it.value.isNotEmpty() }
            val edge = (nonEmpty.take(EDGE) + nonEmpty.takeLast(EDGE)).map { it.index }.toSet()
            page.forEachIndexed { i, line ->
                when {
                    line.isEmpty() -> lines += ""
                    i in edge && normalize(line) in repeated -> removedHF++
                    options.removePageNumbers && i in edge && PAGE_NUMBER.matches(line) -> removedNum++
                    else -> lines += line
                }
            }
            lines += "" // fin de página: posible fin de párrafo, se decide al unir
        }
        val text = joinParagraphs(lines)
        return Result(ChapterDetector.split(text, title), removedHF, removedNum)
    }

    private fun repeatedEdgeLines(pages: List<List<String>>): Set<String> {
        if (pages.size < 3) return emptySet()
        val counts = HashMap<String, Int>()
        for (p in pages) {
            val nonEmpty = p.filter { it.isNotEmpty() }
            (nonEmpty.take(EDGE) + nonEmpty.takeLast(EDGE)).map(::normalize).toSet().forEach { counts.merge(it, 1, Int::plus) }
        }
        val threshold = maxOf(3, (pages.size * options.repeatedFraction).toInt())
        return counts.filter { it.value >= threshold && it.key.length >= 3 }.keys
    }

    /** Une líneas en párrafos: corta en líneas vacías o cuando una línea corta termina en puntuación final. */
    private fun joinParagraphs(lines: List<String>): String {
        val typical = lines.filter { it.length > 20 }.map { it.length }.sorted().let { if (it.isEmpty()) 60 else it[it.size / 2] }
        val paragraphs = mutableListOf<String>()
        val current = StringBuilder()
        fun flush() { if (current.isNotBlank()) paragraphs += current.toString().trim(); current.setLength(0) }
        var pendingBlank = false
        for (line in lines) {
            if (line.isEmpty()) { pendingBlank = true; continue }
            if (ChapterDetector.isHeading(line)) { flush(); paragraphs += line; pendingBlank = false; continue }
            val prev = current.toString()
            val prevEndsSentence = prev.isNotEmpty() && prev.trimEnd().last() in ".!?:»”\")…"
            val lastLineLen = prev.length - (prev.lastIndexOf('\n') + 1)
            val startsNew = line.first().isUpperCase() || line.first() in "¿¡—–«\"“"
            val breakHere = prev.isNotEmpty() && (
                (pendingBlank && prevEndsSentence) ||
                    (prevEndsSentence && startsNew && lastLineLen < typical * 0.8)
                )
            if (breakHere) flush()
            if (current.isEmpty()) {
                current.append(line)
            } else if (options.joinHyphenation && current.endsWith("-") && current.length > 1 && current[current.length - 2].isLetter() && line.first().isLowerCase()) {
                current.setLength(current.length - 1)
                current.append(line)
            } else {
                current.append('\n').append(line)
            }
            pendingBlank = false
        }
        flush()
        // Dentro de cada párrafo, los saltos de línea del PDF se convierten en espacios.
        return paragraphs.joinToString("\n\n") { p -> if (ChapterDetector.isHeading(p)) p else p.replace('\n', ' ') }
    }

    companion object {
        const val VERSION = "pdf-clean-1"
        private const val EDGE = 2
        private val PAGE_NUMBER = Regex(
            "^[-–—\\s]*(?:(?:p[aá]g(?:ina)?\\.?|page)\\s*)?(?:[0-9]{1,4}|[ivxlcdm]{1,7})(?:\\s*(?:de|of|/)\\s*[0-9]{1,4})?[-–—\\s]*$",
            RegexOption.IGNORE_CASE,
        )

        fun normalize(line: String) = line.lowercase().replace(Regex("[0-9]+"), "#").replace(Regex("\\s+"), " ").trim()
    }
}
