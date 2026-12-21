package com.castrolabs.kbplaybook.engine.text

/** Género gramatical para la concordancia de "uno/una", "doscientos/doscientas" y los ordinales. */
enum class Gender { MASCULINE, FEMININE }

/**
 * Números en palabras en español (escala larga: millón = 10⁶, billón = 10¹²). Reglas de la RAE:
 * - "uno" se apocopa en "un" delante de un sustantivo masculino ("un kilómetro", "veintiún años", "un millón").
 * - En femenino: "una", "veintiuna", "doscientas" (pero "mil" y "millones" no cambian: "doscientas mil personas").
 * - "cien" exacto y "ciento" con decenas o unidades; "mil" sin "un" delante.
 * - Ordinales hasta 999: primero/primer, tercero/tercer, decimotercero, vigésimo primero, centésimo.
 */
object SpanishNumbers {
    private val units = arrayOf(
        "cero", "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve", "diez",
        "once", "doce", "trece", "catorce", "quince", "dieciséis", "diecisiete", "dieciocho", "diecinueve", "veinte",
        "veintiuno", "veintidós", "veintitrés", "veinticuatro", "veinticinco", "veintiséis", "veintisiete", "veintiocho", "veintinueve",
    )
    private val tens = arrayOf("", "", "", "treinta", "cuarenta", "cincuenta", "sesenta", "setenta", "ochenta", "noventa")
    private val hundreds = arrayOf("", "ciento", "doscientos", "trescientos", "cuatrocientos", "quinientos", "seiscientos", "setecientos", "ochocientos", "novecientos")

    /**
     * Cardinal de [n].
     * @param beforeNoun true si va delante de un sustantivo (apócope "un", "veintiún").
     */
    fun cardinal(n: Long, gender: Gender = Gender.MASCULINE, beforeNoun: Boolean = false): String {
        if (n < 0) return "menos " + cardinal(-n, gender, beforeNoun)
        if (n == 0L) return "cero"
        val parts = ArrayList<String>()
        var rest = n
        val billions = rest / 1_000_000_000_000L; rest %= 1_000_000_000_000L
        val millions = rest / 1_000_000L; rest %= 1_000_000L
        val thousands = rest / 1_000L; rest %= 1_000L
        if (billions > 0) parts += scale(billions, "billón", "billones")
        if (millions > 0) parts += scale(millions, "millón", "millones")
        if (thousands > 0) {
            // "mil", "dos mil", "veintiún mil", "doscientas mil" (femenino concuerda con el sustantivo).
            parts += if (thousands == 1L) "mil" else below1000(thousands.toInt(), gender, apocope = true) + " mil"
        }
        if (rest > 0) parts += below1000(rest.toInt(), gender, apocope = beforeNoun)
        return parts.joinToString(" ")
    }

    /** "un millón", "dos millones", "mil millones" (10⁹ en escala larga). */
    private fun scale(n: Long, singular: String, plural: String): String =
        if (n == 1L) "un $singular" else cardinal(n, Gender.MASCULINE, beforeNoun = true) + " " + plural

    /** true si el cardinal termina en "millón/millones/billón/billones" exactos: se dice "un millón de euros". */
    fun needsDe(n: Long): Boolean = n != 0L && n % 1_000_000L == 0L

    private fun below1000(n: Int, gender: Gender, apocope: Boolean): String {
        val h = n / 100
        val r = n % 100
        val sb = StringBuilder()
        if (h > 0) {
            sb.append(
                when {
                    n == 100 -> "cien"
                    gender == Gender.FEMININE && h > 1 -> hundreds[h].replace("ientos", "ientas")
                    else -> hundreds[h]
                },
            )
        }
        if (r > 0) {
            if (sb.isNotEmpty()) sb.append(' ')
            sb.append(below100(r, gender, apocope))
        }
        return sb.toString()
    }

    private fun below100(n: Int, gender: Gender, apocope: Boolean): String {
        val word = if (n < 30) units[n] else tens[n / 10] + if (n % 10 > 0) " y " + units[n % 10] else ""
        if (n % 10 != 1 || n == 11) return word
        // Terminaciones en "uno": un/una, veintiún/veintiuna, treinta y un/una.
        return when {
            gender == Gender.FEMININE -> if (n == 21) "veintiuna" else word.removeSuffix("uno") + "una"
            apocope -> if (n == 21) "veintiún" else word.removeSuffix("uno") + "un"
            else -> word
        }
    }

    /** Dígito por dígito ("007" → "cero cero siete"). */
    fun digits(s: String): String = s.filter { it.isDigit() }.map { units[it - '0'] }.joinToString(" ")

    private val ordUnits = arrayOf("", "primero", "segundo", "tercero", "cuarto", "quinto", "sexto", "séptimo", "octavo", "noveno")
    private val ordTens = arrayOf("", "décimo", "vigésimo", "trigésimo", "cuadragésimo", "quincuagésimo", "sexagésimo", "septuagésimo", "octogésimo", "nonagésimo")
    private val ordHundreds = arrayOf("", "centésimo", "ducentésimo", "tricentésimo", "cuadringentésimo", "quingentésimo", "sexcentésimo", "septingentésimo", "octingentésimo", "noningentésimo")

    /**
     * Ordinal de 1 a 999 ("primero", "decimotercero", "vigésimo primero"); null fuera de rango.
     * @param apocope "primer"/"tercer" delante de sustantivo masculino ("1.er piso", "3er capítulo").
     */
    fun ordinal(n: Int, gender: Gender = Gender.MASCULINE, apocope: Boolean = false): String? {
        if (n !in 1..999) return null
        val parts = ArrayList<String>()
        val h = n / 100
        val r = n % 100
        if (h > 0) parts += ordHundreds[h]
        if (r in 11..19) {
            parts += when (r) { 11 -> "undécimo"; 12 -> "duodécimo"; 18 -> "decimoctavo"; else -> "decimo" + ordUnits[r - 10] }
        } else {
            if (r >= 10) parts += ordTens[r / 10]
            if (r % 10 > 0) parts += ordUnits[r % 10]
        }
        var s = parts.joinToString(" ")
        if (gender == Gender.FEMININE) s = s.split(' ').joinToString(" ") { feminineOrdinal(it) }
        else if (apocope && (s.endsWith("primero") || s.endsWith("tercero"))) s = s.removeSuffix("o")
        return s
    }

    private fun feminineOrdinal(w: String): String = if (w.endsWith("o")) w.dropLast(1) + "a" else w

    private val romanRe = Regex("^M{0,3}(CM|CD|D?C{0,3})(XC|XL|L?X{0,3})(IX|IV|V?I{0,3})$")

    /** Valor de un número romano válido en mayúsculas, o null. */
    fun roman(s: String): Int? {
        if (s.isEmpty() || !romanRe.matches(s)) return null
        val v = mapOf('I' to 1, 'V' to 5, 'X' to 10, 'L' to 50, 'C' to 100, 'D' to 500, 'M' to 1000)
        var total = 0
        for (i in s.indices) {
            val cur = v.getValue(s[i])
            val next = if (i + 1 < s.length) v.getValue(s[i + 1]) else 0
            total += if (cur < next) -cur else cur
        }
        return total.takeIf { it > 0 }
    }

    private val masculineInA = setOf(
        "día", "días", "mapa", "mapas", "problema", "problemas", "programa", "programas", "idioma", "idiomas", "planeta", "planetas",
        "tema", "temas", "sistema", "sistemas", "clima", "climas", "poema", "poemas", "drama", "dramas", "esquema", "esquemas",
        "dilema", "dilemas", "teorema", "teoremas", "síntoma", "síntomas", "telegrama", "telegramas", "kilogramo", "kilogramos",
        "panorama", "panoramas", "fantasma", "fantasmas", "cometa", "cometas", "aroma", "aromas", "diploma", "diplomas",
        "papa", "papas", "guía", "guías", "atleta", "atletas", "poeta", "poetas", "profeta", "profetas", "pirata", "piratas",
    )
    private val feminineOther = setOf(
        "mujer", "mujeres", "vez", "veces", "noche", "noches", "tarde", "tardes", "parte", "partes", "calle", "calles", "gente",
        "llave", "llaves", "nave", "naves", "fuente", "fuentes", "imagen", "imágenes", "orden", "flor", "flores", "luz", "luces",
        "voz", "voces", "cruz", "cruces", "red", "redes", "sed", "pared", "paredes", "nube", "nubes", "clase", "clases",
        "frase", "frases", "base", "bases", "fase", "fases", "madre", "madres", "leche", "carne", "carnes", "torre", "torres",
        "muerte", "muertes", "suerte", "sal", "piel", "miel", "señal", "señales", "catedral", "catedrales", "ley", "leyes",
        "hora", "horas", "semana", "semanas", "milla", "millas", "tonelada", "toneladas", "libra", "libras", "pulgada", "pulgadas",
    )

    /**
     * Género probable de un sustantivo para la concordancia del número que lo precede. Heurística determinista:
     * terminaciones -a/-as, -ión/-iones, -dad/-dades, -tud/-tudes, -umbre son femeninas salvo excepciones conocidas.
     * Ante la duda, masculino (concordancia por defecto en español).
     */
    fun genderOf(word: String): Gender {
        val w = word.lowercase()
        if (w in masculineInA) return Gender.MASCULINE
        if (w in feminineOther) return Gender.FEMININE
        val fem = listOf("a", "as", "ión", "iones", "dad", "dades", "tad", "tades", "tud", "tudes", "umbre", "umbres", "sis", "itis")
        return if (fem.any { w.endsWith(it) } && w.length > 2) Gender.FEMININE else Gender.MASCULINE
    }

    val months = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")
}
