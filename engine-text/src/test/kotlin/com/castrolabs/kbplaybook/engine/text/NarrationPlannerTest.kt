package com.castrolabs.kbplaybook.engine.text

import com.castrolabs.kbplaybook.core.model.TextPosition
import kotlin.test.Test
import kotlin.test.assertEquals

class NarrationPlannerTest {
    private val chapters = listOf(
        RawChapter("Uno", "Primera oración. Segunda oración.\n\nTercera en otro párrafo."),
        RawChapter("Dos", "Otra cosa."),
    )

    @Test
    fun asignaPosicionesEstablesYOrdenadas() {
        val plan = NarrationPlanner().prepare(chapters)
        assertEquals(2, plan.size)
        assertEquals(
            listOf(TextPosition(0, 0), TextPosition(0, 1), TextPosition(0, 2)),
            plan[0].segments.map { it.position },
        )
        assertEquals(listOf(0, 0, 1), plan[0].segments.map { it.paragraphIndex })
        assertEquals(TextPosition(1, 0), plan[1].segments.single().position)
        val all = plan.flatMap { c -> c.segments.map { it.position } }
        assertEquals(all.sorted(), all)
    }

    @Test
    fun esDeterminista() {
        assertEquals(NarrationPlanner().prepare(chapters), NarrationPlanner().prepare(chapters))
    }
}

class LongBookPlannerTest {
    /** Libro sintético de ~500 páginas (≈ 1.000.000 caracteres): debe prepararse rápido y sin perder texto. */
    @Test
    fun preparaUnLibroDeQuinientasPaginas() {
        val sentence = "El Sr. Pérez caminó hasta la estación, miró el reloj y pensó en todo lo que faltaba por hacer. "
        val chapters = (1..55).map { c ->
            RawChapter("Capítulo $c", (1..40).joinToString("\n\n") { p -> "Párrafo $p. " + sentence.repeat(5) })
        }
        val totalChars = chapters.sumOf { it.text.length }
        kotlin.test.assertTrue(totalChars > 1_000_000, "texto sintético de $totalChars caracteres")
        val t0 = System.nanoTime()
        val plan = NarrationPlanner().prepare(chapters)
        val ms = (System.nanoTime() - t0) / 1_000_000
        val segments = plan.sumOf { it.segments.size }
        println("libro_500_paginas caracteres=$totalChars segmentos=$segments ms=$ms")
        kotlin.test.assertTrue(ms < 10_000, "la preparación tardó $ms ms")
        val narrated = plan.sumOf { c -> c.segments.sumOf { it.text.count { ch -> !ch.isWhitespace() } } }
        val source = chapters.sumOf { c -> c.text.count { ch -> !ch.isWhitespace() } }
        assertEquals(source, narrated, "no se pierde ni se agrega texto")
    }
}
