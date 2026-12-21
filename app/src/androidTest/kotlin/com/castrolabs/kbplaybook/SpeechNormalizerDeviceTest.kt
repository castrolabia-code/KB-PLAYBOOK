package com.castrolabs.kbplaybook

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.castrolabs.kbplaybook.engine.text.NormalizerOptions
import com.castrolabs.kbplaybook.engine.text.SpeechNormalizer
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * El normalizador en Android: las expresiones regulares de Android (ICU) no siempre se comportan como las de la JVM
 * (por ejemplo `\G` con un índice de inicio), así que los ejemplos obligatorios se comprueban también en el dispositivo,
 * con los números a mitad de frase.
 */
@RunWith(AndroidJUnit4::class)
class SpeechNormalizerDeviceTest {
    private val n = SpeechNormalizer(NormalizerOptions())
    private fun say(s: String) = n.normalize(s).text.lowercase()

    @Test
    fun ejemplosObligatoriosEnElDispositivo() {
        val cases = listOf(
            "Nació en 1526." to "nació en mil quinientos veintiséis.",
            "El Año 1810 cambió todo." to "el año mil ochocientos diez cambió todo.",
            "Costó 1.500.000 pesos." to "costó un millón quinientos mil pesos.",
            "Vale 3,14 aproximadamente." to "vale tres coma catorce aproximadamente.",
            "Subió un 25% este año." to "subió un veinticinco por ciento este año.",
            "Era el Siglo XIX en Europa." to "era el siglo diecinueve en europa.",
            "Reinaba Felipe II entonces." to "reinaba felipe segundo entonces.",
            "Ocurrió el 25/05/1810 en Buenos Aires." to "ocurrió el veinticinco de mayo de mil ochocientos diez en buenos aires.",
            "Iba a 120 km/h por la ruta." to "iba a ciento veinte kilómetros por hora por la ruta.",
            "Tomó 5 mg por día." to "tomó cinco miligramos por día.",
            "Lo atendió el Dr. Pérez ayer." to "lo atendió el doctor pérez ayer.",
            // Pedido del propietario: siglas y direcciones web.
            "Vivo en C.A.B.A. desde chico." to "vivo en caba desde chico.",
            "Trajo el DNI y el F.B.I. también." to "trajo el de ene i y el efe be i también.",
            "Entrá a www.googe.com y buscalo." to "entrá a doble ve doble ve doble ve punto googe punto com y buscalo.",
            "Escribí a juan.perez@correo.com.ar hoy." to "escribí a juan punto perez arroba correo punto com punto a erre hoy.",
        )
        val out = StringBuilder()
        cases.forEach { (input, expected) ->
            val got = say(input)
            out.append("\"$input\" -> \"$got\"\n")
            assertEquals(input, expected, got)
        }
        Evidence.text("normalizador_dispositivo.txt", out.toString())
    }
}
