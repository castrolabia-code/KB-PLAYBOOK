package com.castrolabs.kbplaybook.engine.text

/**
 * Libro preparado para leer: los mismos párrafos y oraciones que usa la narración ([NarrationPlanner]), así que cada
 * lugar del texto tiene un segmento de narración exacto. Leer y escuchar comparten posición.
 */
class ReaderDocument(val chapters: List<ReaderChapter>) {
    val totalChars: Long = chapters.sumOf { it.chars.toLong() }

    /** Caracteres antes del capítulo `i` (para el porcentaje del libro). */
    private val prefix: LongArray = LongArray(chapters.size + 1).also { p ->
        chapters.forEachIndexed { i, c -> p[i + 1] = p[i] + c.chars }
    }

    /** Fracción del libro (0..1) en una posición. */
    fun fraction(pos: ReaderPosition): Float {
        if (totalChars == 0L || chapters.isEmpty()) return 0f
        val c = pos.chapter.coerceIn(0, chapters.lastIndex)
        return ((prefix[c] + chapters[c].offsetOf(pos)).toDouble() / totalChars).toFloat().coerceIn(0f, 1f)
    }

    /** Posición en una fracción del libro (barra de progreso). */
    fun positionAt(fraction: Float): ReaderPosition {
        if (chapters.isEmpty()) return ReaderPosition(0, 0, 0)
        val target = (fraction.coerceIn(0f, 1f) * totalChars).toLong()
        var c = 0
        while (c < chapters.lastIndex && prefix[c + 1] <= target) c++
        return chapters[c].positionAtOffset((target - prefix[c]).toInt())
    }

    /** Segmento de narración (dentro del capítulo) de una posición de lectura. */
    fun segmentOf(pos: ReaderPosition): Int = chapters.getOrNull(pos.chapter)?.segmentAt(pos.paragraph, pos.char) ?: 0

    /** Posición de lectura donde empieza un segmento de narración. */
    fun positionOfSegment(chapter: Int, segment: Int): ReaderPosition {
        val ch = chapters.getOrNull(chapter) ?: return ReaderPosition(0, 0, 0)
        val p = ch.paragraphs.indexOfLast { it.firstSegment <= segment }.coerceAtLeast(0)
        val para = ch.paragraphs.getOrNull(p) ?: return ReaderPosition(chapter, 0, 0)
        val local = (segment - para.firstSegment).coerceIn(0, para.segmentStarts.lastIndex.coerceAtLeast(0))
        return ReaderPosition(chapter, p, para.segmentStarts.getOrElse(local) { 0 })
    }

    /** Búsqueda sin distinguir mayúsculas ni acentos. Devuelve hasta [limit] coincidencias en orden de lectura. */
    fun search(query: String, limit: Int = 200): List<SearchHit> {
        val q = fold(query.trim())
        if (q.length < 2) return emptyList()
        val hits = ArrayList<SearchHit>()
        for ((ci, ch) in chapters.withIndex()) for ((pi, p) in ch.paragraphs.withIndex()) {
            val folded = fold(p.text)
            var from = 0
            while (true) {
                val i = folded.indexOf(q, from)
                if (i < 0) break
                val a = (i - 40).coerceAtLeast(0)
                val b = (i + q.length + 60).coerceAtMost(p.text.length)
                hits += SearchHit(ReaderPosition(ci, pi, i), i + q.length, (if (a > 0) "…" else "") + p.text.substring(a, b) + (if (b < p.text.length) "…" else ""), i - a + (if (a > 0) 1 else 0))
                if (hits.size >= limit) return hits
                from = i + q.length
            }
        }
        return hits
    }

    companion object {
        /** Arma el documento con el mismo normalizador y segmentador que la narración. */
        fun build(raw: List<RawChapter>, normalizer: TextNormalizer = TextNormalizer(), segmenter: SentenceSegmenter = SentenceSegmenter()): ReaderDocument =
            ReaderDocument(
                raw.mapIndexed { i, r ->
                    var seg = 0
                    val paragraphs = normalizer.paragraphs(r.text).map { text ->
                        val real = segmenter.segment(text).map { it.start }
                        // Igual que NarrationPlanner: un párrafo sin oraciones no suma segmentos.
                        ReaderParagraph(text, seg, real.ifEmpty { listOf(0) }.toIntArray()).also { seg += real.size }
                    }
                    ReaderChapter(i, r.title, paragraphs)
                },
            )

        /** Minúsculas sin tildes: la longitud se conserva carácter a carácter, así los índices siguen valiendo. */
        fun fold(s: String): String {
            val sb = StringBuilder(s.length)
            for (c in s) sb.append(FOLD[c] ?: c.lowercaseChar())
            return sb.toString()
        }

        private val FOLD: Map<Char, Char> = buildMap {
            "áàäâã" .forEach { put(it, 'a') }; "ÁÀÄÂÃ".forEach { put(it, 'a') }
            "éèëê".forEach { put(it, 'e') }; "ÉÈËÊ".forEach { put(it, 'e') }
            "íìïî".forEach { put(it, 'i') }; "ÍÌÏÎ".forEach { put(it, 'i') }
            "óòöôõ".forEach { put(it, 'o') }; "ÓÒÖÔÕ".forEach { put(it, 'o') }
            "úùüû".forEach { put(it, 'u') }; "ÚÙÜÛ".forEach { put(it, 'u') }
            put('ç', 'c'); put('Ç', 'c')
        }
    }
}

/** Capítulo para leer. */
class ReaderChapter(val index: Int, val title: String, val paragraphs: List<ReaderParagraph>) {
    val chars: Int = paragraphs.sumOf { it.text.length }

    private val prefix: IntArray = IntArray(paragraphs.size + 1).also { p ->
        paragraphs.forEachIndexed { i, para -> p[i + 1] = p[i] + para.text.length }
    }

    fun offsetOf(pos: ReaderPosition): Int {
        if (paragraphs.isEmpty()) return 0
        val p = pos.paragraph.coerceIn(0, paragraphs.lastIndex)
        return prefix[p] + pos.char.coerceIn(0, paragraphs[p].text.length)
    }

    fun positionAtOffset(offset: Int): ReaderPosition {
        if (paragraphs.isEmpty()) return ReaderPosition(index, 0, 0)
        var p = 0
        while (p < paragraphs.lastIndex && prefix[p + 1] <= offset) p++
        return ReaderPosition(index, p, (offset - prefix[p]).coerceIn(0, paragraphs[p].text.length))
    }

    fun segmentAt(paragraph: Int, char: Int): Int {
        val para = paragraphs.getOrNull(paragraph) ?: return paragraphs.lastOrNull()?.let { it.firstSegment + it.segmentStarts.size - 1 } ?: 0
        var s = 0
        while (s < para.segmentStarts.lastIndex && para.segmentStarts[s + 1] <= char) s++
        return para.firstSegment + s
    }
}

/**
 * Párrafo con el índice (dentro del capítulo) de su primer segmento de narración y dónde empieza cada uno.
 */
class ReaderParagraph(val text: String, val firstSegment: Int, val segmentStarts: IntArray) {
    /** Oración (inicio, fin) que contiene [char]. */
    fun sentenceAt(char: Int): IntRange {
        var s = 0
        while (s < segmentStarts.lastIndex && segmentStarts[s + 1] <= char) s++
        val start = segmentStarts[s]
        val end = if (s < segmentStarts.lastIndex) segmentStarts[s + 1] else text.length
        return start until end.coerceAtLeast(start)
    }

    /** Siguiente límite de oración después de [end] (para ampliar una selección), o el final del párrafo. */
    fun nextSentenceEnd(end: Int): Int = segmentStarts.firstOrNull { it > end } ?: text.length

    /** Límite de oración anterior a [start] (para ampliar hacia atrás), o el principio del párrafo. */
    fun previousSentenceStart(start: Int): Int = segmentStarts.lastOrNull { it < start } ?: 0
}

/** Lugar del libro: capítulo, párrafo y carácter dentro del párrafo. */
data class ReaderPosition(val chapter: Int, val paragraph: Int, val char: Int) : Comparable<ReaderPosition> {
    override fun compareTo(other: ReaderPosition): Int =
        compareValuesBy(this, other, { it.chapter }, { it.paragraph }, { it.char })
}

/** Resultado de búsqueda: dónde empieza, dónde termina (en el párrafo) y un fragmento con [matchInSnippet]. */
data class SearchHit(val position: ReaderPosition, val end: Int, val snippet: String, val matchInSnippet: Int)
