package com.castrolabs.kbplaybook.engine.text

/**
 * Cortes de línea de un texto ya diagramado al ancho de la página: dónde termina cada línea (índice exclusivo en el
 * texto completo) y su borde inferior acumulado en píxeles, contado desde la primera línea.
 */
class LineBreaks(val ends: IntArray, val bottoms: FloatArray) {
    init { require(ends.size == bottoms.size) }
    val count: Int get() = ends.size
}

/**
 * Diagramador de texto. En la app lo implementa el medidor de texto de Compose; en las pruebas, uno sintético.
 * Tiene que cortar las líneas igual que el dibujo (cortes simples, sin guiones automáticos).
 */
interface TextLayouter {
    /** Diagrama `text` desde `from` hasta el final. `from == 0` es el comienzo del párrafo (con sangría si la hay). */
    fun lines(text: String, from: Int): LineBreaks

    /** Alto del título de capítulo, incluido su margen inferior. */
    fun titleHeight(title: String): Float
}

/** Tramo de un párrafo que entra en una página: de [start] a [end], en [lines] líneas. */
data class PageSlice(val paragraph: Int, val start: Int, val end: Int, val lines: Int)

/** Página: capítulo, si lleva el título del capítulo arriba y los tramos de párrafo que muestra. */
data class ReaderPage(val chapter: Int, val showsTitle: Boolean, val slices: List<PageSlice>) {
    val start: ReaderPosition get() = slices.firstOrNull()?.let { ReaderPosition(chapter, it.paragraph, it.start) } ?: ReaderPosition(chapter, 0, 0)
    val end: ReaderPosition get() = slices.lastOrNull()?.let { ReaderPosition(chapter, it.paragraph, it.end) } ?: ReaderPosition(chapter, 0, 0)

    /** La posición cae en esta página. */
    operator fun contains(pos: ReaderPosition): Boolean = pos.chapter == chapter && slices.any { s ->
        s.paragraph == pos.paragraph && pos.char >= s.start && (pos.char < s.end || (pos.char == s.end && s.end == s.start))
    }
}

/**
 * Divide un libro en páginas del alto dado. Cada capítulo empieza en una página nueva, los párrafos se cortan en
 * límites de línea y entre párrafos queda [paragraphGap] píxeles. Determinista: mismos ajustes, mismas páginas.
 */
class ReaderPaginator(private val layouter: TextLayouter, private val pageHeight: Float, private val paragraphGap: Float) {
    init { require(pageHeight > 0f) }

    fun paginate(doc: ReaderDocument, isCancelled: () -> Boolean = { false }): List<ReaderPage> {
        val out = ArrayList<ReaderPage>()
        for (ch in doc.chapters) {
            if (isCancelled()) break
            out += paginateChapter(ch)
        }
        return out
    }

    fun paginateChapter(ch: ReaderChapter): List<ReaderPage> {
        val pages = ArrayList<ReaderPage>()
        var slices = ArrayList<PageSlice>()
        var showsTitle = ch.title.isNotBlank()
        var used = if (showsTitle) minOf(layouter.titleHeight(ch.title), pageHeight * 0.5f) else 0f

        fun flush() {
            pages += ReaderPage(ch.index, showsTitle, slices)
            slices = ArrayList(); showsTitle = false; used = 0f
        }

        for ((pi, para) in ch.paragraphs.withIndex()) {
            var from = 0
            if (para.text.isEmpty()) continue
            while (from < para.text.length) {
                val lb = layouter.lines(para.text, from)
                if (lb.count == 0) break
                val gap = if (slices.isEmpty()) 0f else paragraphGap
                val avail = pageHeight - used - gap
                var fit = 0
                while (fit < lb.count && lb.bottoms[fit] <= avail) fit++
                when {
                    fit == lb.count -> {
                        slices += PageSlice(pi, from, para.text.length, lb.count)
                        used += gap + lb.bottoms[lb.count - 1]
                        from = para.text.length
                    }
                    fit == 0 && slices.isEmpty() && !showsTitle -> {
                        // Una sola línea más alta que la página (letra enorme): se pone igual para no trabarse.
                        slices += PageSlice(pi, from, lb.ends[0], 1)
                        from = lb.ends[0]
                        flush()
                    }
                    fit == 0 -> flush()
                    else -> {
                        slices += PageSlice(pi, from, lb.ends[fit - 1], fit)
                        from = lb.ends[fit - 1]
                        flush()
                    }
                }
            }
        }
        if (slices.isNotEmpty() || pages.isEmpty()) flush()
        return pages
    }

    companion object {
        /** Índice de la página que contiene [pos] (o la última que empieza antes). */
        fun pageOf(pages: List<ReaderPage>, pos: ReaderPosition): Int {
            if (pages.isEmpty()) return 0
            var lo = 0; var hi = pages.lastIndex
            while (lo < hi) {
                val mid = (lo + hi + 1) / 2
                if (pages[mid].start <= pos) lo = mid else hi = mid - 1
            }
            return lo
        }
    }
}
