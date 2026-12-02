package com.castrolabs.kbplaybook.engine.metadata

import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Datos locales del libro usados para buscar (solo lo necesario: nunca el contenido). */
data class LocalBookInfo(
    val title: String,
    val authors: List<String> = emptyList(),
    val isbn: String? = null,
    val language: String? = null,
    val year: Int? = null,
    val publisher: String? = null,
    val fileName: String? = null,
)

/** Resultado de un catálogo bibliográfico. */
data class CatalogCandidate(
    val source: String,
    val sourceId: String,
    val title: String,
    val subtitle: String? = null,
    val authors: List<String> = emptyList(),
    val year: Int? = null,
    val publisher: String? = null,
    val isbns: List<String> = emptyList(),
    val languages: List<String> = emptyList(),
    val pageCount: Int? = null,
    val subjects: List<String> = emptyList(),
    val description: String? = null,
    val coverUrl: String? = null,
    /** Atribución que debe mostrarse junto al resultado. */
    val attribution: String,
    /** Si la licencia de la fuente permite guardar la imagen localmente para verla sin conexión. */
    val coverStorable: Boolean,
)

enum class Confidence { HIGH, MEDIUM, LOW }

data class ScoredCandidate(val candidate: CatalogCandidate, val score: Double) {
    val confidence: Confidence
        get() = when {
            score >= MatchScorer.HIGH -> Confidence.HIGH
            score >= MatchScorer.MEDIUM -> Confidence.MEDIUM
            else -> Confidence.LOW
        }
}

/**
 * Puntúa coincidencias entre un libro local y candidatos de catálogos. Determinista y sin red.
 * - ISBN idéntico (normalizado a 13 dígitos): coincidencia casi segura.
 * - Título: similitud de tokens y de edición de caracteres, sin acentos ni artículos.
 * - Autor: apellidos en común. Idioma y año suman poco; una discrepancia de idioma resta.
 */
object MatchScorer {
    const val HIGH = 0.85
    const val MEDIUM = 0.6

    fun rank(local: LocalBookInfo, candidates: List<CatalogCandidate>): List<ScoredCandidate> =
        candidates.map { ScoredCandidate(it, score(local, it)) }.sortedByDescending { it.score }

    fun score(local: LocalBookInfo, c: CatalogCandidate): Double {
        val localIsbn = local.isbn?.let(::toIsbn13)
        if (localIsbn != null && c.isbns.mapNotNull(::toIsbn13).contains(localIsbn)) return 0.99
        val title = titleSimilarity(local.title, c.title, c.subtitle)
        val author = if (local.authors.isEmpty() || c.authors.isEmpty()) 0.5 else authorSimilarity(local.authors, c.authors)
        var s = 0.62 * title + 0.33 * author
        if (local.language != null && c.languages.isNotEmpty()) {
            s += if (c.languages.any { languageMatches(local.language, it) }) 0.05 else -0.08
        }
        if (local.year != null && c.year != null && abs(local.year - c.year) <= 1) s += 0.03
        if (c.coverUrl == null) s -= 0.02
        return s.coerceIn(0.0, 0.98)
    }

    fun titleSimilarity(a: String, b: String, bSubtitle: String? = null): Double {
        val na = normalizeTitle(a)
        val best = listOfNotNull(b, bSubtitle?.let { "$b $it" }).maxOf { candidate ->
            val nb = normalizeTitle(candidate)
            if (na.isEmpty() || nb.isEmpty()) 0.0 else max(tokenSimilarity(na, nb), editSimilarity(na, nb))
        }
        return best
    }

    fun authorSimilarity(a: List<String>, b: List<String>): Double {
        val surnamesA = a.flatMap(::nameTokens).toSet()
        val surnamesB = b.flatMap(::nameTokens).toSet()
        if (surnamesA.isEmpty() || surnamesB.isEmpty()) return 0.0
        val common = surnamesA.intersect(surnamesB).size
        return common.toDouble() / min(surnamesA.size, surnamesB.size)
    }

    fun normalizeTitle(s: String): String = fold(s)
        .replace(Regex("\\[[^]]*]|\\([^)]*\\)"), " ")
        .replace(Regex("[^a-z0-9 ]"), " ")
        .replace(Regex("^(el|la|los|las|un|una|the|a|an|le|les|il|o|os|as)\\s+"), "")
        .replace(Regex("\\s+"), " ").trim()

    private fun nameTokens(name: String) = fold(name).replace(Regex("[^a-z ]"), " ").split(' ').filter { it.length >= 3 }

    private fun tokenSimilarity(a: String, b: String): Double {
        val ta = a.split(' ').toSet()
        val tb = b.split(' ').toSet()
        return ta.intersect(tb).size.toDouble() / ta.union(tb).size
    }

    private fun editSimilarity(a: String, b: String): Double {
        val d = levenshtein(a, b)
        return 1.0 - d.toDouble() / max(a.length, b.length)
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a.length > 300 || b.length > 300) return max(a.length, b.length)
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            for (j in 1..b.length) cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            prev = cur
        }
        return prev[b.length]
    }

    private fun languageMatches(local: String, remote: String): Boolean {
        val l = local.lowercase().take(2)
        val r = remote.lowercase()
        return r.startsWith(l) || (ISO3[r] == l)
    }

    private val ISO3 = mapOf("spa" to "es", "eng" to "en", "por" to "pt", "fre" to "fr", "fra" to "fr", "ita" to "it", "ger" to "de", "deu" to "de")

    fun fold(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()

    /** Normaliza ISBN-10 o 13 a ISBN-13 (sin validar el dígito de control del origen). */
    fun toIsbn13(raw: String): String? {
        val d = raw.uppercase().replace(Regex("[^0-9X]"), "")
        return when (d.length) {
            13 -> d
            10 -> {
                val core = "978" + d.take(9)
                val sum = core.mapIndexed { i, c -> (c - '0') * if (i % 2 == 0) 1 else 3 }.sum()
                core + ((10 - sum % 10) % 10)
            }
            else -> null
        }
    }

    /** Título de búsqueda a partir del nombre de archivo cuando el libro no trae metadatos. */
    fun titleFromFileName(name: String): String = name.substringBeforeLast('.')
        .replace(Regex("[_.]+"), " ")
        .replace(Regex("\\s*[-–]\\s*"), " - ")
        .replace(Regex("\\s+"), " ").trim()
}
