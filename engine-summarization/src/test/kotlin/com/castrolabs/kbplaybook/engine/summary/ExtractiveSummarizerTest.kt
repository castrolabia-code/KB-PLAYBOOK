package com.castrolabs.kbplaybook.engine.summary

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Texto sintético de prueba (no pertenece a ninguna obra). */
class ExtractiveSummarizerTest {
    private val ch1 = listOf(
        "Marta llegó a la ciudad de Valdeluz una mañana de lluvia, con una maleta y una carta de su abuelo.",
        "La carta hablaba de una biblioteca escondida bajo el viejo mercado de Valdeluz.",
        "Hacía frío.",
        "Marta buscó la biblioteca durante días, preguntando a los vendedores del mercado.",
        "Un vendedor de naranjas le contó que el abuelo de Marta había sido bibliotecario en el mercado.",
        "—¿Usted lo conoció? —preguntó ella.",
        "El vendedor sonrió y le dio una llave de bronce que el abuelo había dejado para su nieta.",
    )
    private val ch2 = listOf(
        "Con la llave de bronce, Marta abrió una puerta oculta detrás de un puesto de flores.",
        "Detrás de la puerta había una escalera que bajaba hacia la biblioteca escondida.",
        "Los libros de la biblioteca estaban ordenados por el abuelo con etiquetas escritas a mano.",
        "Marta encontró un cuaderno con el nombre de su abuelo y una lista de libros prohibidos.",
        "Llovía otra vez.",
        "Al final del cuaderno, el abuelo pedía a Marta que cuidara la biblioteca de Valdeluz.",
    )
    private val all = (ch1.mapIndexed { i, t -> SourceSentence(i, 0, t) } + ch2.mapIndexed { i, t -> SourceSentence(ch1.size + i, 1, t) })

    @Test fun eligeOracionesTextualesYEnOrden() {
        val picks = ExtractiveSummarizer.summarize(all, 4)
        assertEquals(4, picks.size)
        val texts = all.map { it.text }.toSet()
        assertTrue(picks.all { it.sentence.text in texts }, "solo frases del libro")
        assertEquals(picks.map { it.sentence.index }.sorted(), picks.map { it.sentence.index }, "en orden del libro")
        assertTrue(picks.none { it.sentence.text == "Hacía frío." || it.sentence.text == "Llovía otra vez." }, "descarta frases vacías de contenido")
    }

    @Test fun determinista() = assertEquals(ExtractiveSummarizer.summarize(all, 5), ExtractiveSummarizer.summarize(all, 5))

    @Test fun sinSpoilers() {
        // Escuchado hasta la oración 5 del capítulo 1: nada del capítulo 2 puede aparecer.
        val sections = RecapBuilder.build(all, listOf("Uno", "Dos"), currentIndex = 5, scope = RecapScope.LISTENED, budget = 6)
        assertTrue(sections.flatMap { it.picks }.all { it.sentence.index <= 5 })
        assertEquals(listOf(0), sections.map { it.chapter })
    }

    @Test fun repartePorCapitulos() {
        val sections = RecapBuilder.build(all, listOf("Uno", "Dos"), currentIndex = all.last().index, scope = RecapScope.LISTENED, budget = 6)
        assertEquals(listOf(0, 1), sections.map { it.chapter })
        assertTrue(sections.last().picks.size >= 2, "más peso al capítulo actual")
        assertEquals("Dos", sections.last().title)
    }

    @Test fun capituloHastaAqui() {
        val sections = RecapBuilder.build(all, listOf("Uno", "Dos"), currentIndex = 9, scope = RecapScope.CHAPTER_SO_FAR, budget = 5)
        assertTrue(sections.single().picks.all { it.sentence.chapter == 1 && it.sentence.index <= 9 })
    }

    @Test fun libroLargoEsRapido() {
        val big = (0 until 6000).map { SourceSentence(it, it / 300, "Oración sintética número $it sobre el tema ${it % 37} con la palabra clave ${it % 11} y algo de contexto adicional.") }
        val t0 = System.nanoTime()
        val s = RecapBuilder.build(big, List(20) { "Cap ${it + 1}" }, 5999, RecapScope.LISTENED, 12)
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertTrue(s.sumOf { it.picks.size } in 10..12)
        assertTrue(ms < 8_000, "tardó $ms ms")
    }

    @Test fun vacio() {
        assertTrue(ExtractiveSummarizer.summarize(emptyList(), 3).isEmpty())
        assertTrue(RecapBuilder.build(emptyList(), emptyList(), 0, RecapScope.LISTENED).isEmpty())
    }
}
