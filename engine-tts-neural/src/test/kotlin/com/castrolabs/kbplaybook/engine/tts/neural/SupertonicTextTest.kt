package com.castrolabs.kbplaybook.engine.tts.neural

import org.junit.Assert.assertEquals
import org.junit.Test

class SupertonicTextTest {
    private fun p(t: String) = SupertonicText.prepare(t, "es")

    @Test
    fun numerosCompuestosSinPausa() {
        assertEquals("nació en mil quinientos cuarentaicinco.", p("nació en mil quinientos cuarenta y cinco."))
        assertEquals("treintaidós, ochentaitrés y noventaiséis", p("treinta y dos, ochenta y tres y noventa y seis"))
        assertEquals("cincuentaiún años, sesentaiuna páginas", p("cincuenta y un años, sesenta y una páginas"))
        assertEquals("Cuarentaicinco", p("Cuarenta y cinco"))
    }

    @Test
    fun noTocaOtrasYNiOtrosIdiomas() {
        assertEquals("veinte y pico, treinta y tantos, pan y cinco peces", p("veinte y pico, treinta y tantos, pan y cinco peces"))
        assertEquals("cuarenta y cincos", p("cuarenta y cincos"))
        assertEquals("forty y five", SupertonicText.prepare("forty y five", "en"))
        assertEquals("cuarenta y cinco", SupertonicText.prepare("cuarenta y cinco", "en"))
    }
}

class SupertonicAccentRepairTest {
    @Test
    fun recomponeTildesSueltasDePdf() {
        assertEquals("acción, niño, pingüino, árbol", SupertonicText.repairAccents("accio´n, nin˜o, pingu¨ino, ´arbol"))
        assertEquals("Está", SupertonicText.repairAccents("Esta´"))
    }

    @Test
    fun noTocaApostrofosNiCombinacionesAjenas() {
        assertEquals("rock'n'roll, x´y", SupertonicText.repairAccents("rock'n'roll, x´y"))
        assertEquals("sin cambios", SupertonicText.repairAccents("sin cambios"))
    }
}
