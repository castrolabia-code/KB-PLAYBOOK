package com.castrolabs.kbplaybook.engine.summary

import java.text.Normalizer
import kotlin.math.ln
import kotlin.math.sqrt

/** Una oración del libro con su ubicación (índice global del segmento y capítulo). */
data class SourceSentence(val index: Int, val chapter: Int, val text: String)

/** Oración elegida para el resumen, con su puntaje (0..1). */
data class Picked(val sentence: SourceSentence, val score: Double)

/**
 * Resumen **extractivo**: elige oraciones textuales del propio libro, nunca escribe texto nuevo, así que no puede
 * inventar hechos ni personajes. TextRank sobre similitud TF-IDF (coseno), con preferencia por oraciones informativas
 * (largo medio, nombres propios) y selección MMR para no repetir ideas. Determinista: mismo texto, mismo resumen.
 */
object ExtractiveSummarizer {

    private val STOP = (
        "a al algo algun alguna algunas alguno algunos ante antes aquel aquella aquello aqui asi aun cada como con contra cual cuando " +
            "de del desde donde dos el ella ellas ello ellos en entre era eran es esa esas ese eso esos esta estaba estaban estan estar este esto estos " +
            "fue fueron ha habia habian han hasta hay la las le les lo los mas me mi mis mucho muy nada ni no nos nosotros o os otra otro para pero poco " +
            "por porque que quien se sea ser si sin sobre su sus tambien tan te tenia tiene todo todos tu tus un una uno unos y ya yo usted ustedes " +
            "the a an and or but of to in on at for with from by as is was were be been are it its this that these those he she they them his her " +
            "their we you i not no so if then than there here what which who whom when where why how all any some had has have do did does"
        ).split(' ').toSet()

    internal fun fold(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()

    internal fun terms(text: String): List<String> =
        fold(text).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 3 && it !in STOP }.map { stem(it) }

    /** Raíz muy simple (plurales y género en español, plurales en inglés) para agrupar variantes. */
    private fun stem(w: String): String = when {
        w.length > 5 && w.endsWith("es") -> w.dropLast(2)
        w.length > 4 && (w.endsWith("os") || w.endsWith("as")) -> w.dropLast(2)
        w.length > 4 && (w.endsWith("o") || w.endsWith("a") || w.endsWith("s")) -> w.dropLast(1)
        else -> w
    }

    /** Cantidad de nombres propios (mayúscula que no inicia la oración): señal de contenido narrativo relevante. */
    private fun properNouns(text: String): Int =
        Regex("(?<=[^.!?¡¿«\"—\\s]\\s)\\p{Lu}\\p{Ll}{2,}").findAll(text).count()

    fun summarize(sentences: List<SourceSentence>, max: Int, lambda: Double = 0.7): List<Picked> {
        if (sentences.isEmpty() || max <= 0) return emptyList()
        val cand = sentences.filter { it.text.length in 30..400 && it.text.any(Char::isLetter) }.ifEmpty { sentences }
        val n = cand.size
        val tokens = cand.map { terms(it.text) }
        val df = HashMap<String, Int>()
        tokens.forEach { t -> t.toSet().forEach { df[it] = (df[it] ?: 0) + 1 } }
        val vecs = tokens.map { t ->
            val tf = t.groupingBy { it }.eachCount()
            val v = tf.mapValues { (w, c) -> (1 + ln(c.toDouble())) * ln((n + 1.0) / (df[w]!! + 0.5)) }
            val norm = sqrt(v.values.sumOf { it * it }).takeIf { it > 0 } ?: 1.0
            v.mapValues { it.value / norm }
        }
        fun sim(a: Int, b: Int): Double {
            val (x, y) = if (vecs[a].size < vecs[b].size) vecs[a] to vecs[b] else vecs[b] to vecs[a]
            var s = 0.0
            for ((w, v) in x) y[w]?.let { s += v * it }
            return s
        }
        // Grafo de similitud (limitado a vecinos cercanos en libros largos para mantener el costo acotado).
        val window = if (n > 800) 200 else n
        val edges = Array(n) { DoubleArray(0) }
        val neigh = Array(n) { IntArray(0) }
        for (i in 0 until n) {
            val js = ArrayList<Int>(); val ws = ArrayList<Double>()
            for (j in maxOf(0, i - window) until minOf(n, i + window + 1)) {
                if (j == i) continue
                val s = sim(i, j)
                if (s > 0.05) { js += j; ws += s }
            }
            neigh[i] = js.toIntArray(); edges[i] = ws.toDoubleArray()
        }
        val outSum = DoubleArray(n) { edges[it].sum() }
        var rank = DoubleArray(n) { 1.0 / n }
        repeat(40) {
            val next = DoubleArray(n) { 0.15 / n }
            for (j in 0 until n) {
                if (outSum[j] == 0.0) continue
                val share = 0.85 * rank[j] / outSum[j]
                for (k in neigh[j].indices) next[neigh[j][k]] += share * edges[j][k]
            }
            rank = next
        }
        val maxRank = rank.maxOrNull()?.takeIf { it > 0 } ?: 1.0
        val score = DoubleArray(n) { i ->
            val len = cand[i].text.length
            val lenFactor = when { len < 60 -> 0.7; len > 280 -> 0.85; else -> 1.0 }
            val dialogue = cand[i].text.trimStart().let { it.startsWith("—") || it.startsWith("-") || it.startsWith("«") || it.startsWith("\"") }
            (rank[i] / maxRank) * lenFactor * (if (dialogue) 0.75 else 1.0) * (1 + 0.08 * minOf(3, properNouns(cand[i].text)))
        }
        // MMR: relevancia menos redundancia con lo ya elegido.
        val chosen = ArrayList<Int>()
        val k = minOf(max, n)
        while (chosen.size < k) {
            var best = -1; var bestVal = Double.NEGATIVE_INFINITY
            for (i in 0 until n) {
                if (i in chosen) continue
                val red = chosen.maxOfOrNull { sim(i, it) } ?: 0.0
                val v = lambda * score[i] - (1 - lambda) * red
                if (v > bestVal + 1e-12) { bestVal = v; best = i }
            }
            if (best < 0) break
            chosen += best
        }
        val top = score.maxOrNull()?.takeIf { it > 0 } ?: 1.0
        return chosen.sorted().map { Picked(cand[it], (score[it] / top).coerceIn(0.0, 1.0)) }
    }
}

/** Alcance del resumen. */
enum class RecapScope {
    /** Todo lo escuchado hasta la posición actual (sin spoilers: nunca mira más adelante). */
    LISTENED,
    /** El capítulo actual hasta la posición actual (sin spoilers). */
    CHAPTER_SO_FAR,
    /** El capítulo actual completo (puede adelantar lo que falta: se avisa). */
    FULL_CHAPTER,
}

data class RecapSection(val chapter: Int, val title: String, val picks: List<Picked>)

/** Arma el resumen por capítulos con un presupuesto total de oraciones. */
object RecapBuilder {
    fun build(
        sentences: List<SourceSentence>, chapterTitles: List<String>, currentIndex: Int, scope: RecapScope, budget: Int = 12,
    ): List<RecapSection> {
        val cur = sentences.firstOrNull { it.index == currentIndex } ?: sentences.lastOrNull { it.index <= currentIndex } ?: return emptyList()
        val pool = when (scope) {
            RecapScope.LISTENED -> sentences.filter { it.index <= currentIndex }
            RecapScope.CHAPTER_SO_FAR -> sentences.filter { it.chapter == cur.chapter && it.index <= currentIndex }
            RecapScope.FULL_CHAPTER -> sentences.filter { it.chapter == cur.chapter }
        }
        if (pool.isEmpty()) return emptyList()
        val byChapter = pool.groupBy { it.chapter }.toSortedMap()
        // Más peso a lo reciente: el capítulo actual recibe la mitad del presupuesto y los anteriores se reparten el resto,
        // con al menos una oración cada uno (los más viejos primero se recortan si no alcanza).
        val chapters = byChapter.keys.toList()
        val alloc = HashMap<Int, Int>()
        if (chapters.size == 1) alloc[chapters[0]] = budget
        else {
            alloc[chapters.last()] = maxOf(2, budget / 2)
            var left = budget - alloc[chapters.last()]!!
            val previous = chapters.dropLast(1).reversed()
            for (c in previous) { if (left <= 0) break; alloc[c] = 1; left-- }
            var i = 0
            while (left > 0 && previous.isNotEmpty()) { val c = previous[i % previous.size]; if (c in alloc) { alloc[c] = alloc[c]!! + 1; left-- }; i++; if (i > budget * 4) break }
        }
        return chapters.filter { (alloc[it] ?: 0) > 0 }.map { c ->
            RecapSection(c, chapterTitles.getOrNull(c) ?: "", ExtractiveSummarizer.summarize(byChapter[c]!!, alloc[c]!!))
        }
    }
}
