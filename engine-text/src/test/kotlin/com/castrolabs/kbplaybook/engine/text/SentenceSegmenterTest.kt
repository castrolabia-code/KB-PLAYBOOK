package com.castrolabs.kbplaybook.engine.text

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SentenceSegmenterTest {
    private val seg = SentenceSegmenter(maxChars = 120)

    private fun texts(p: String) = seg.segment(p).map { it.text }

    @Test
    fun separaOracionesSimples() {
        assertEquals(
            listOf("Llovía sobre la ciudad.", "Nadie salió de casa."),
            texts("Llovía sobre la ciudad. Nadie salió de casa."),
        )
    }

    @Test
    fun respetaAbreviaturasEspanolas() {
        assertEquals(
            listOf("El Sr. Gómez y la Dra. Pérez llegaron a la pág. 12 del informe.", "Luego se fueron."),
            texts("El Sr. Gómez y la Dra. Pérez llegaron a la pág. 12 del informe. Luego se fueron."),
        )
    }

    @Test
    fun respetaInicialesYSiglas() {
        assertEquals(
            listOf("J. R. R. Tolkien viajó a EE.UU. en otoño.", "Fin."),
            texts("J. R. R. Tolkien viajó a EE.UU. en otoño. Fin."),
        )
    }

    @Test
    fun noCortaDecimalesNiUrls() {
        assertEquals(listOf("Pi vale 3.14 y la web es www.ejemplo.org según dicen."),
            texts("Pi vale 3.14 y la web es www.ejemplo.org según dicen."))
    }

    @Test
    fun dialogoConRayaNoSeCortaAntesDelVerboDeHabla() {
        assertEquals(
            listOf("—¿Vienes? —preguntó Ana.", "—Sí.", "¡Claro que sí!"),
            texts("—¿Vienes? —preguntó Ana. —Sí. ¡Claro que sí!"),
        )
    }

    @Test
    fun puntosSuspensivos() {
        assertEquals(listOf("Bueno... no sé.", "Quizás mañana…", "Ya veremos."),
            texts("Bueno... no sé. Quizás mañana… Ya veremos."))
    }

    @Test
    fun comillasDeCierreQuedanEnLaOracion() {
        assertEquals(listOf("Dijo: «Ya basta.»", "Y se marchó."), texts("Dijo: «Ya basta.» Y se marchó."))
    }

    @Test
    fun etcAlFinalDeOracionCorta() {
        assertEquals(listOf("Compró pan, leche, etc.", "Después volvió."), texts("Compró pan, leche, etc. Después volvió."))
    }

    @Test
    fun oracionLargaSeDivideEnLimitesSecundariosSinRomperPalabras() {
        val p = (1..30).joinToString(", ") { "elemento número $it" } + "."
        val parts = seg.segment(p)
        assertTrue(parts.size > 1)
        parts.forEach {
            assertTrue(it.text.length <= 120, "segmento demasiado largo: ${it.text.length}")
            assertEquals(it.text, p.substring(it.start, it.end))
        }
        val rejoined = parts.joinToString(" ") { it.text }
        assertEquals(p, rejoined, "no se debe perder ni inventar texto")
    }

    @Test
    fun offsetsCoincidenConElParrafo() {
        val p = "  Primera frase.   Segunda frase!  ¿Tercera?  "
        seg.segment(p).forEach { assertEquals(it.text, p.substring(it.start, it.end)) }
        assertEquals(3, seg.segment(p).size)
    }

    @Test
    fun palabraMasLargaQueElLimiteSeCortaSinBucleInfinito() {
        val p = "a".repeat(300)
        val parts = seg.segment(p)
        assertEquals(p, parts.joinToString("") { it.text })
        assertTrue(parts.all { it.text.length <= 120 })
    }
}
