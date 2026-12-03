package com.castrolabs.kbplaybook.engine.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PronunciationDictionaryTest {
    private fun dict(vararg p: Pair<String, String>) = PronunciationDictionary(p.map { PronunciationEntry(it.first, it.second) })

    @Test
    fun reemplazaPalabrasCompletasSinDistinguirMayusculas() {
        val d = dict("cap." to "capítulo", "Ñandú" to "ñan-dú")
        assertEquals("Ver capítulo 3 y el capítulo 4.", d.apply("Ver Cap. 3 y el cap. 4."))
        assertEquals("Un ñan-dú corre.", d.apply("Un ñandú corre."))
        // No toca la palabra dentro de otra.
        assertEquals("El capítulo y el ñandúes.", d.apply("El capítulo y el ñandúes."))
    }

    @Test
    fun unaSolaPasadaYGanaLaMasLarga() {
        val d = dict("Sr." to "señor", "Sr. Gómez" to "el señor Gómez", "señor" to "NO")
        assertEquals("Llegó el señor Gómez con el señor Pérez.", d.apply("Llegó Sr. Gómez con el Sr. Pérez."))
    }

    @Test
    fun caracteresEspecialesSonLiterales() {
        val d = dict("C++" to "ce más más", "\$5" to "cinco dólares")
        assertEquals("Uso ce más más y pago cinco dólares.", d.apply("Uso C++ y pago \$5."))
    }

    @Test
    fun versionCambiaConLasReglasYVaciaSinReglas() {
        assertEquals("", PronunciationDictionary.EMPTY.version)
        assertTrue(PronunciationDictionary.EMPTY.isEmpty)
        assertNotEquals(dict("a" to "b").version, dict("a" to "c").version)
        assertEquals(dict("A" to "b").version, dict("a" to "b").version)
        assertEquals("sin cambios", PronunciationDictionary.EMPTY.apply("sin cambios"))
    }

    @Test
    fun limpiaYDescartaReglasInvalidas() {
        val d = dict("  hola\tmundo " to "x\ny", "" to "nada", "dup" to "1", "DUP" to "2", "x".repeat(200) to "y")
        assertEquals(listOf(PronunciationEntry("hola mundo", "x y"), PronunciationEntry("dup", "1")), d.entries)
    }
}
