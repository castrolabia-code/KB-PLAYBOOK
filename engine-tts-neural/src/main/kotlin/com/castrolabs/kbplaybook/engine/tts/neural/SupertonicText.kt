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
    const val VERSION = "2"

    /**
     * Límite de caracteres por trozo que se le pasa a sherpa-onnx (`max_len`). Por defecto corta a los 300 en el último
     * espacio y mete 0,3 s de silencio (más un punto agregado): pausas donde el texto no tiene signos. Los fragmentos
     * del plan miden hasta 400 caracteres, así que con este valor llegan enteros al modelo.
     */
    const val MAX_LEN = 1000
    /** Largo a partir del cual el audio cambia respecto del límite por defecto de sherpa-onnx (300). */
    const val DEFAULT_MAX_LEN = 300

    /**
     * Tildes sueltas de algunos PDF (LaTeX): "accio´n", "nin˜o", "pingu¨ino". Supertonic convierte "´" en apóstrofo, lo
     * que parte la palabra y le cambia el acento. Se recomponen en la letra acentuada.
     */
    private val SPACING_MARKS = Regex("([aeiouAEIOUnNuU])([\u00B4\u02CA\u02DC\u00A8])|([\u00B4\u02CA\u02DC\u00A8])([aeiouAEIOUnN])")
    private val COMBINING = mapOf('\u00B4' to '\u0301', '\u02CA' to '\u0301', '\u02DC' to '\u0303', '\u00A8' to '\u0308')

    fun repairAccents(text: String): String {
        if (text.none { it in COMBINING.keys }) return text
        return SPACING_MARKS.replace(text) { m ->
            val (letter, mark) = if (m.groupValues[1].isNotEmpty()) m.groupValues[1] to m.groupValues[2] else m.groupValues[4] to m.groupValues[3]
            val combined = java.text.Normalizer.normalize(letter + COMBINING.getValue(mark[0]), java.text.Normalizer.Form.NFC)
            // Solo si da una letra del español (á, é, í, ó, ú, ñ, ü); si no, se deja como estaba.
            if (combined.length == 1 && combined[0] in "áéíóúÁÉÍÓÚñÑüÜ") combined else m.value
        }
    }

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
        return COMPOUND.replace(repairAccents(text)) { m ->
            val tens = m.groupValues[1]
            val unit = m.groupValues[2]
            val joined = UNITS.getValue(unit.lowercase())
            tens + "i" + if (unit.first().isUpperCase()) joined.replaceFirstChar { it.uppercaseChar() } else joined
        }
    }
}
