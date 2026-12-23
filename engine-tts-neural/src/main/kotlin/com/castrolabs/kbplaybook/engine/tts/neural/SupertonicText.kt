package com.castrolabs.kbplaybook.engine.tts.neural

/**
 * Ajustes del texto que recibe Supertonic en español (Fase 9.2).
 *
 * Supertonic hace una pausa en la "y" de los números compuestos: "mil quinientos cuarenta y cinco" se oía
 * "mil quinientos cuarenta … cinco" (informado por el propietario con M1). Se le envía la grafía simple que la
 * Ortografía de la RAE (2010) admite para 31–99: "cuarentaicinco", "treintaidós"; se pronuncia igual, sin la
 * pausa. Solo se toca la combinación decena + "y" + unidad; el texto que ve el usuario no cambia.
 */
object SupertonicText {
    /** Versión de estos ajustes: forma parte de la clave de caché del audio que cambia. */
    const val VERSION = "1"

    private val TENS = "treinta|cuarenta|cincuenta|sesenta|setenta|ochenta|noventa"
    private val UNITS = mapOf(
        "un" to "ún", "uno" to "uno", "una" to "una", "dos" to "dós", "tres" to "trés", "cuatro" to "cuatro",
        "cinco" to "cinco", "seis" to "séis", "siete" to "siete", "ocho" to "ocho", "nueve" to "nueve",
    )
    private val COMPOUND = Regex(
        "\\b($TENS) y (${UNITS.keys.joinToString("|")})\\b",
        setOf(RegexOption.IGNORE_CASE),
    )

    fun prepare(text: String, lang: String?): String {
        if (lang != null && !lang.startsWith("es")) return text
        return COMPOUND.replace(text) { m ->
            val tens = m.groupValues[1]
            val unit = m.groupValues[2]
            val joined = UNITS.getValue(unit.lowercase())
            tens + "i" + if (unit.first().isUpperCase()) joined.replaceFirstChar { it.uppercaseChar() } else joined
        }
    }
}
