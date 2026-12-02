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
