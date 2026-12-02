package com.castrolabs.kbplaybook.engine.text

import kotlin.test.Test
import kotlin.test.assertEquals

class TextNormalizerTest {
    @Test
    fun uneLineasYSeparaParrafos() {
        val raw = "Era una noche\nfría y oscura.\n\nAl día siguiente\r\nsalió el sol."
        assertEquals(
            listOf("Era una noche fría y oscura.", "Al día siguiente salió el sol."),
            TextNormalizer().paragraphs(raw),
        )
    }

    @Test
    fun uneGuionesDeCorteDeLinea() {
        assertEquals(listOf("La biblioteca estaba cerrada."), TextNormalizer().paragraphs("La biblio-\nteca estaba cerrada."))
    }

    @Test
    fun noUneGuionesLegitimosAntesDeMayuscula() {
        assertEquals(listOf("Relación franco- Alemana."), TextNormalizer().paragraphs("Relación franco-\nAlemana."))
    }

    @Test
    fun filtroDeGuionesDesactivable() {
        val n = TextNormalizer(TextNormalizer.Options(joinHyphenatedLineBreaks = false))
        assertEquals(listOf("La biblio- teca."), n.paragraphs("La biblio-\nteca."))
    }

    @Test
    fun normalizaUnicodeNfcYEspacios() {
        val decomposed = "Café  con\tleche­."
        assertEquals(listOf("Café con leche."), TextNormalizer().paragraphs(decomposed))
    }

    @Test
    fun descartaParrafosVacios() {
        assertEquals(listOf("Hola."), TextNormalizer().paragraphs("\n\n  \n\nHola.\n\n\u000C\n"))
    }
}
