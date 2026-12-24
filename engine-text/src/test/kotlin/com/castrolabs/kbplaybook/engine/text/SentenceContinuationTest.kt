package com.castrolabs.kbplaybook.engine.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SentenceContinuationTest {
    private fun plan(vararg chapters: String) = NarrationPlanner().prepare(chapters.map { RawChapter("C", it) }).flatMap { it.segments }

    @Test
    fun oracionLargaCortadaSinSignosContinua() {
        // Más de 400 caracteres sin comas: el plan la corta en un espacio.
        val long = (1..80).joinToString(" ") { "palabra$it" } + "."
        val p = plan(long)
        assertTrue(p.size >= 2)
        assertTrue(SentenceContinuation.continues(p, 0))
        assertFalse(SentenceContinuation.continues(p, p.lastIndex))
        assertTrue(SentenceContinuation.mark(p[0].text).endsWith(","))
    }

    @Test
    fun parrafoPartidoEnMinusculaContinua() {
        val p = plan("La tarde caía sobre la ciudad y los\n\nfaroles se encendían de a uno.\n\nOtro párrafo.")
        assertTrue(SentenceContinuation.continues(p, 0))
        assertFalse("termina en punto", SentenceContinuation.continues(p, 1))
    }

    @Test
    fun tituloYOracionesCompletasNoContinuan() {
        val p = plan("CAPÍTULO PRIMERO\n\nEra de noche. Llovía.")
        assertFalse("título seguido de mayúscula", SentenceContinuation.continues(p, 0))
        assertFalse(SentenceContinuation.continues(p, 1))
        assertFalse("último del capítulo", SentenceContinuation.continues(plan("sin punto final", "siguiente capítulo"), 0))
    }

    @Test
    fun marcaRespetaLaPuntuacionExistente() {
        assertEquals("Hola, dijo.", SentenceContinuation.mark("Hola, dijo."))
        assertEquals("«Vamos»,", SentenceContinuation.mark("«Vamos»"))
        assertEquals("y entonces,", SentenceContinuation.mark("y entonces"))
        assertEquals("—dijo Ana,", SentenceContinuation.mark("—dijo Ana —"))
        assertTrue(SentenceContinuation.endsWithPunctuation("—¿Vienes?»"))
        assertFalse(SentenceContinuation.endsWithPunctuation("«Vamos»"))
    }
}
