package com.castrolabs.kbplaybook.engine.documents

import com.castrolabs.kbplaybook.engine.text.RawChapter

/**
 * Detecta encabezados de capítulo en texto plano ("Capítulo 3", "CAPÍTULO IV", "Chapter 1",
 * "Parte segunda", "Prólogo", "Epílogo"...). Si encuentra menos de dos, deja el texto en un solo capítulo.
 */
object ChapterDetector {
    private val NUMBER_WORDS = "uno|dos|tres|cuatro|cinco|seis|siete|ocho|nueve|diez|once|doce|trece|catorce|quince|" +
        "primero|segundo|tercero|cuarto|quinto|sexto|s[eé]ptimo|octavo|noveno|d[eé]cimo|primera|segunda|tercera|cuarta|" +
        "one|two|three|four|five|six|seven|eight|nine|ten|first|second|third"
    private val HEADING = Regex(
        "^(?:(?:cap[ií]tulo|chapter|parte|part|libro|book|canto|acto)\\s+(?:[0-9]{1,4}|[ivxlcdm]{1,8}|$NUMBER_WORDS)\\b.{0,80}" +
            // "Prólogo", "Epílogo"... solo como título: solos o seguidos de separador y un título breve sin punto final.
            "|(?:pr[oó]logo|ep[ií]logo|prologue|epilogue|introducci[oó]n|introduction|pref[aá]cio|prefacio|preface)" +
            "(?:\\s*[:\\-—–]\\s*[^.]{1,60})?\\.?)$",
        RegexOption.IGNORE_CASE,
    )

    fun isHeading(line: String): Boolean {
        val t = line.trim()
        return t.length in 3..100 && HEADING.matches(t) && !t.endsWith(",")
    }

    /** Divide [text] (párrafos separados por línea en blanco o por saltos simples) en capítulos. */
    fun split(text: String, defaultTitle: String): List<RawChapter> {
        val lines = text.lines()
        val headingIdx = lines.indices.filter { i ->
            isHeading(lines[i]) && (i == 0 || lines[i - 1].isBlank() || lines.getOrNull(i + 1)?.isBlank() == true)
        }
        if (headingIdx.size < 2) return listOf(RawChapter(defaultTitle, text.trim())).filter { it.text.isNotBlank() }
        val chapters = mutableListOf<RawChapter>()
        val preface = lines.subList(0, headingIdx.first()).joinToString("\n").trim()
        if (preface.isNotEmpty()) chapters += RawChapter(defaultTitle, preface)
        headingIdx.forEachIndexed { k, start ->
            val end = headingIdx.getOrNull(k + 1) ?: lines.size
            val body = lines.subList(start + 1, end).joinToString("\n").trim()
            val title = lines[start].trim()
            if (body.isNotEmpty()) chapters += RawChapter(title, body)
        }
        return chapters
    }
}
