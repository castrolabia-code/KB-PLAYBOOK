package com.castrolabs.kbplaybook.engine.tts.neural

import kotlin.test.Test
import kotlin.test.assertEquals

/** Casos equivalentes a prepare_text_prompt de Kyutai con spanish.yaml. */
class PocketTextTest {
    @Test
    fun quitaSignosDeAperturaYComillas() {
        assertEquals("Qué hora es? Ya es tarde!", PocketText.prepare("¿Qué hora es? ¡Ya es tarde!"))
        assertEquals("Hola, dijo ella.", PocketText.prepare("«Hola», dijo ella"))
        assertEquals("Ve!", PocketText.prepare("\"¡Ve!\","))
    }

    @Test
    fun mayusculaYPuntoFinal() {
        assertEquals("Había una vez.", PocketText.prepare("  había una vez  "))
        assertEquals("Primero, después.", PocketText.prepare("primero, después,"))
        assertEquals("El año 2026.", PocketText.prepare("el año 2026"))
    }

    @Test
    fun rayaPasaAComaYParentesisSeQuitan() {
        // Igual que Kyutai: la raya se cambia por coma sin mover los espacios.
        assertEquals("Llegó , por fin , a casa.", PocketText.prepare("Llegó – por fin – a casa."))
        assertEquals("Un libro corto.", PocketText.prepare("Un libro (corto)."))
    }

    @Test
    fun vacioQuedaVacio() {
        assertEquals("", PocketText.prepare("  «»  "))
    }
}
