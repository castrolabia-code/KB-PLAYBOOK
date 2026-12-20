package com.castrolabs.kbplaybook.engine.text

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Texto sintético de prueba; el diagramador es monoespaciado (N letras por línea, alto fijo). */
class ReaderTest {

    private class Mono(val perLine: Int, val lineHeight: Float = 10f, val title: Float = 30f) : TextLayouter {
        override fun lines(text: String, from: Int): LineBreaks {
            val ends = ArrayList<Int>()
            var i = from
            while (i < text.length) {
                var end = minOf(text.length, i + perLine)
                if (end < text.length) {
                    val space = text.lastIndexOf(' ', end)
                    if (space > i) end = space + 1
                }
                ends += end
                i = end
            }
            return LineBreaks(ends.toIntArray(), FloatArray(ends.size) { (it + 1) * lineHeight })
        }
        override fun titleHeight(title: String) = this.title
    }

    private val raw = listOf(
        RawChapter("Uno", (1..12).joinToString("\n\n") { "Párrafo $it del capítulo uno. Tiene dos oraciones sintéticas para probar." }),
        RawChapter("Dos", (1..5).joinToString("\n\n") { "Segundo capítulo, párrafo $it. Otra oración más. Y una tercera." }),
    )
    private val doc = ReaderDocument.build(raw)

    @Test
    fun losSegmentosCoincidenConLaNarracion() {
        val plan = NarrationPlanner().prepare(raw)
        for ((ci, ch) in doc.chapters.withIndex()) {
            val segs = plan[ci].segments
            ch.paragraphs.forEachIndexed { pi, p ->
                p.segmentStarts.forEachIndexed { k, start ->
                    val seg = segs[p.firstSegment + k]
                    assertEquals(pi, seg.paragraphIndex)
                    assertTrue(p.text.startsWith(seg.text, start), "segmento ${seg.text} en $start")
                    // Ida y vuelta: posición ↔ segmento.
                    assertEquals(p.firstSegment + k, doc.segmentOf(ReaderPosition(ci, pi, start + 1)))
                    assertEquals(ReaderPosition(ci, pi, start), doc.positionOfSegment(ci, p.firstSegment + k))
                }
            }
        }
    }

    @Test
    fun paginaSinPerderNiRepetirTexto() {
        val pages = ReaderPaginator(Mono(perLine = 30), pageHeight = 100f, paragraphGap = 5f).paginate(doc)
        assertTrue(pages.size > 4)
        // Cada capítulo empieza en página nueva y con título.
        assertEquals(listOf(0, 1), pages.filter { it.showsTitle }.map { it.chapter })
        // Concatenar los tramos devuelve el texto exacto, en orden.
        for ((ci, ch) in doc.chapters.withIndex()) {
            val rebuilt = ch.paragraphs.indices.map { pi ->
                pages.filter { it.chapter == ci }.flatMap { it.slices }.filter { it.paragraph == pi }
                    .joinToString("") { ch.paragraphs[pi].text.substring(it.start, it.end) }
            }
            assertEquals(ch.paragraphs.map { it.text }, rebuilt)
        }
        // Ninguna página se pasa del alto.
        for (p in pages) {
            val h = (if (p.showsTitle) 30f else 0f) + p.slices.sumOf { it.lines * 10.0 }.toFloat() + (p.slices.size - 1).coerceAtLeast(0) * 5f
            assertTrue(h <= 100f, "página de $h px")
        }
    }

    @Test
    fun encuentraLaPaginaDeCadaPosicionYElPorcentaje() {
        val pages = ReaderPaginator(Mono(perLine = 30), pageHeight = 100f, paragraphGap = 5f).paginate(doc)
        pages.forEachIndexed { i, p ->
            assertEquals(i, ReaderPaginator.pageOf(pages, p.start))
            assertTrue(p.start in p)
        }
        assertEquals(0f, doc.fraction(ReaderPosition(0, 0, 0)))
        val last = doc.chapters.last()
        assertEquals(1f, doc.fraction(ReaderPosition(1, last.paragraphs.lastIndex, last.paragraphs.last().text.length)))
        val mid = doc.positionAt(0.5f)
        assertEquals(0.5f, doc.fraction(mid), 0.01f)
    }

    @Test
    fun letraEnormeNoTrabaLaPaginacion() {
        val pages = ReaderPaginator(Mono(perLine = 5, lineHeight = 150f), pageHeight = 100f, paragraphGap = 5f).paginate(doc)
        assertTrue(pages.all { it.slices.size <= 1 })
        assertTrue(pages.size > 100)
    }

    @Test
    fun buscaSinAcentosNiMayusculas() {
        val hits = doc.search("PARRAFO 3")
        // "Párrafo 3" en el capítulo uno y "párrafo 3" en el dos.
        assertEquals(2, hits.size)
        assertEquals(ReaderPosition(0, 2, 0), hits[0].position)
        assertTrue(hits[0].snippet.substring(hits[0].matchInSnippet).startsWith("Párrafo 3"))
        assertEquals(5, doc.search("segundo capitulo").size)
        assertTrue(doc.search("x").isEmpty())
    }

    @Test
    fun seleccionaOracionesYLasAmplia() {
        val p = doc.chapters[1].paragraphs[0]
        val first = p.sentenceAt(3)
        assertEquals(0, first.first)
        assertTrue(p.text.substring(first.first, first.last + 1).trim().endsWith("."))
        val next = p.nextSentenceEnd(first.last + 1)
        assertTrue(next > first.last + 1)
        assertEquals(0, p.previousSentenceStart(first.first))
    }
}
