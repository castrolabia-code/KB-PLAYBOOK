package com.castrolabs.kbplaybook.engine.text

import java.security.MessageDigest

/** Reglas de KB Smart Pronunciation; cada una se puede activar o desactivar. */
enum class NormRule {
    ABBREVIATIONS, PHONES, DATES, TIMES, CURRENCY, PERCENT, UNITS, ROMAN, ORDINALS,
    RANGES, FRACTIONS, DECIMALS, NEGATIVES, CODES, CARDINALS,
}

/** Separador decimal: automático (convención hispana, con "3.14" leído como decimal), coma o punto. */
enum class DecimalStyle { AUTO, COMMA, DOT }

/** "$" es ambiguo (pesos o dólares): por defecto solo se lee el número; el usuario puede elegir. */
enum class DollarReading { NUMBER_ONLY, PESOS, DOLLARS }

data class NormalizerOptions(
    val enabled: Set<NormRule> = NormRule.entries.toSet(),
    val decimalStyle: DecimalStyle = DecimalStyle.AUTO,
    val dollar: DollarReading = DollarReading.NUMBER_ONLY,
    /** "1 de mayo": "primero de mayo" (América) o "uno de mayo" (España). */
    val firstOfMonthOrdinal: Boolean = true,
) {
    fun on(r: NormRule) = r in enabled

    /** Huella de las opciones para la clave de caché. */
    val fingerprint: String = run {
        val raw = NormRule.entries.joinToString("") { if (it in enabled) "1" else "0" } + "|$decimalStyle|$dollar|$firstOfMonthOrdinal"
        MessageDigest.getInstance("SHA-256").digest(raw.toByteArray()).take(4).joinToString("") { "%02x".format(it) }
    }
}

/** Un tramo reemplazado: [origStart, origEnd) del texto original pasó a [normStart, normEnd) del normalizado. */
data class Replacement(val origStart: Int, val origEnd: Int, val normStart: Int, val normEnd: Int, val rule: NormRule)

/** Resultado: el texto original se conserva intacto; [text] es solo lo que recibe el motor de voz. */
data class NormalizedText(val original: String, val text: String, val replacements: List<Replacement>) {
    val changed: Boolean get() = replacements.isNotEmpty()

    /** Posición del texto original que corresponde a [normOffset] del normalizado (para resaltar lo que se oye). */
    fun originalOffset(normOffset: Int): Int {
        var delta = 0
        for (r in replacements) {
            if (normOffset < r.normStart) break
            if (normOffset < r.normEnd) return r.origStart
            delta = r.origEnd - r.normEnd
        }
        return (normOffset + delta).coerceIn(0, original.length)
    }
}

/**
 * KB Smart Pronunciation: normalizador de texto para voz, en español, local y sin conexión, independiente del motor.
 * Convierte números, fechas, horas, monedas, porcentajes, unidades, números romanos (solo con contexto), ordinales,
 * fracciones, teléfonos, códigos, rangos y abreviaturas a palabras, **solo en el texto que recibe el motor**.
 *
 * Ante la ambigüedad no inventa significados: "$" no se asigna a una moneda salvo que el usuario lo elija, una
 * mayúscula suelta no se lee como romano sin contexto, "3:16" sin indicios de hora se lee como dos números.
 */
class SpeechNormalizer(val options: NormalizerOptions = NormalizerOptions()) {

    private data class Match(val end: Int, val spoken: String, val rule: NormRule)

    fun normalize(text: String): NormalizedText {
        val out = StringBuilder(text.length + 16)
        val reps = ArrayList<Replacement>()
        var i = 0
        var centuryCtx = false
        while (i < text.length) {
            val m = if (boundaryBefore(text, i)) matchAt(text, i, centuryCtx) else null
            if (m == null || m.end <= i) {
                val c = text[i]
                // El contexto de "siglos XV y XVI" sigue mientras solo haya conectores.
                if (c.isLetter()) {
                    val w = wordAt(text, i)
                    if (w.lowercase() !in CONTINUE_CTX) centuryCtx = false
                    out.append(w); i += w.length
                } else { out.append(c); i++ }
                continue
            }
            centuryCtx = m.rule == NormRule.ROMAN && (centuryCtx || prevWord(text, i).lowercase() in CENTURY_WORDS || prevWord(text, i) == "s.")
            var spoken = m.spoken
            // Separar de letras o dígitos pegados ("5mg" → "cinco miligramos").
            if (out.isNotEmpty() && out.last().isLetterOrDigit() && spoken.firstOrNull()?.isLetterOrDigit() == true) spoken = " $spoken"
            if (m.end < text.length && text[m.end].isLetterOrDigit() && spoken.lastOrNull()?.isLetterOrDigit() == true) spoken = "$spoken "
            // Abreviatura al final de la frase: conserva el punto para la entonación.
            if (m.rule == NormRule.ABBREVIATIONS && text[m.end - 1] == '.' && text.substring(m.end).isBlank()) spoken = "$spoken."
            val start = out.length
            out.append(spoken)
            reps += Replacement(i, m.end, start, out.length, m.rule)
            i = m.end
        }
        return NormalizedText(text, out.toString(), reps)
    }

    // ------------------------------------------------------------------ despacho

    private fun matchAt(t: String, i: Int, centuryCtx: Boolean): Match? {
        val c = t[i]
        if (c.isLetter() || c == '.') {
            if (options.on(NormRule.ABBREVIATIONS)) abbreviation(t, i)?.let { return it }
            if (options.on(NormRule.CURRENCY)) currency(t, i)?.let { return it }
            if (options.on(NormRule.ROMAN)) roman(t, i, centuryCtx)?.let { return it }
            if (options.on(NormRule.CODES)) letterCode(t, i)?.let { return it }
            return null
        }
        if (c == '+' || c == '(') {
            if (options.on(NormRule.PHONES)) phone(t, i)?.let { return it }
            return null
        }
        if (c in CURRENCY_SYMBOLS) return if (options.on(NormRule.CURRENCY)) currency(t, i) else null
        if (c == '-' || c == '−') {
            if (options.on(NormRule.NEGATIVES) && i + 1 < t.length && t[i + 1].isDigit() && !(i > 0 && t[i - 1].isDigit())) {
                number(t, i + 1)?.let { m -> return m.copy(spoken = "menos " + m.spoken, rule = NormRule.NEGATIVES) }
            }
            return null
        }
        if (c in UNICODE_FRACTIONS && options.on(NormRule.FRACTIONS)) {
            return Match(i + 1, UNICODE_FRACTIONS.getValue(c).let { (n, d) -> fraction(n, d) }, NormRule.FRACTIONS)
        }
        if (!c.isDigit()) return null
        if (options.on(NormRule.DATES)) date(t, i)?.let { return it }
        if (options.on(NormRule.PHONES)) phone(t, i)?.let { return it }
        if (options.on(NormRule.TIMES)) time(t, i)?.let { return it }
        if (options.on(NormRule.CURRENCY)) currency(t, i)?.let { return it }
        if (options.on(NormRule.RANGES)) range(t, i)?.let { return it }
        if (options.on(NormRule.FRACTIONS)) slash(t, i)?.let { return it }
        return number(t, i)
    }

    // ------------------------------------------------------------------ números

    private data class Num(val start: Int, val end: Int, val intDigits: String, val decDigits: String?, val decWord: String?, val grouped: Boolean) {
        val value: Long? get() = intDigits.takeIf { it.length <= 15 }?.toLong()
        val isInteger: Boolean get() = decDigits == null
    }

    private val groupedDot = Regex("\\G\\d{1,3}(?:\\.\\d{3})+(?:,\\d+)?(?![\\d.,]\\d)")
    private val groupedComma = Regex("\\G\\d{1,3}(?:,\\d{3})+(?:\\.\\d+)?(?![\\d.,]\\d)")
    private val groupedSpace = Regex("\\G\\d{1,3}(?:[\\u00A0\\u202F\\u2009]\\d{3})+(?:,\\d+)?")
    private val plain = Regex("\\G\\d+(?:[.,]\\d+)?")

    private fun readNumber(t: String, i: Int): Num? {
        val style = options.decimalStyle
        val decimalsOn = options.on(NormRule.DECIMALS)
        fun build(s: String, start: Int, thousands: Char?, decimal: Char?): Num {
            val decIdx = if (decimal != null) s.lastIndexOf(decimal) else -1
            val intPart = (if (decIdx >= 0) s.substring(0, decIdx) else s).filter { it.isDigit() }
            val dec = if (decIdx >= 0) s.substring(decIdx + 1) else null
            return Num(start, start + s.length, intPart, dec, if (decimal == ',') "coma" else "punto", thousands != null)
        }
        // Agrupados de forma inequívoca (dos o más grupos, o grupo y decimal del otro signo).
        if (style != DecimalStyle.DOT) groupedDot.find(t, i)?.takeIf { it.range.first == i }?.let { m ->
            val v = m.value
            if (v.count { it == '.' } >= 2 || ',' in v || style == DecimalStyle.COMMA || style == DecimalStyle.AUTO) return build(v, i, '.', ',')
        }
        if (style != DecimalStyle.COMMA) groupedComma.find(t, i)?.takeIf { it.range.first == i }?.let { m ->
            val v = m.value
            if (v.count { it == ',' } >= 2 || '.' in v || style == DecimalStyle.DOT) return build(v, i, ',', '.')
        }
        groupedSpace.find(t, i)?.takeIf { it.range.first == i }?.let { return build(it.value, i, ' ', ',') }
        val m = plain.find(t, i)?.takeIf { it.range.first == i } ?: return null
        val v = m.value
        val sep = v.firstOrNull { it == '.' || it == ',' }
        if (sep == null || !decimalsOn) {
            val digits = Regex("\\G\\d+").find(t, i)!!.value
            return Num(i, i + digits.length, digits, null, null, false)
        }
        return when (style) {
            DecimalStyle.COMMA -> if (sep == ',') build(v, i, null, ',') else build(Regex("\\G\\d+").find(t, i)!!.value, i, null, null)
            DecimalStyle.DOT -> if (sep == '.') build(v, i, null, '.') else build(Regex("\\G\\d+").find(t, i)!!.value, i, null, null)
            DecimalStyle.AUTO -> build(v, i, null, sep)
        }
    }

    /** Número en palabras; [gender] y [beforeNoun] para la concordancia con lo que sigue. */
    private fun speak(n: Num, gender: Gender = Gender.MASCULINE, beforeNoun: Boolean = false): String {
        val intDigits = n.intDigits
        val intWords = when {
            intDigits.length > 1 && intDigits.startsWith("0") && n.isInteger -> SpanishNumbers.digits(intDigits)
            intDigits.length > 15 || (!n.grouped && intDigits.length >= 10) -> SpanishNumbers.digits(intDigits)
            else -> SpanishNumbers.cardinal(intDigits.toLong(), gender, beforeNoun && n.isInteger)
        }
        val dec = n.decDigits ?: return intWords
        val decWords = if (dec.length <= 3 && !dec.startsWith("0")) SpanishNumbers.cardinal(dec.toLong())
        else if (dec.startsWith("0") && dec.length <= 3) dec.takeWhile { it == '0' }.map { "cero" }.joinToString(" ") +
            dec.trimStart('0').let { if (it.isEmpty()) "" else " " + SpanishNumbers.cardinal(it.toLong()) }
        else SpanishNumbers.digits(dec)
        return "$intWords ${n.decWord} $decWords"
    }

    /** Número suelto, con sufijo de ordinal, porcentaje, unidad o letras pegadas (código). */
    private fun number(t: String, i: Int): Match? {
        val n = readNumber(t, i) ?: return null
        var j = n.end
        // Ordinales: 1.º, 2.ª, 1er, 3.er, 1ra, 2do, 4to, 7mo...
        if (options.on(NormRule.ORDINALS) && n.isInteger) ordinalSuffix(t, j)?.let { (end, gender, apocope) ->
            val v = n.value?.toInt()
            SpanishNumbers.ordinal(v ?: 0, gender, apocope)?.let { return Match(end, it, NormRule.ORDINALS) }
        }
        val afterSpace = if (j < t.length && (t[j] == ' ' || t[j] == '\u00A0' || t[j] == '\u202F')) j + 1 else j
        if (options.on(NormRule.PERCENT) && afterSpace < t.length && (t[afterSpace] == '%' || t[afterSpace] == '‰')) {
            val word = if (t[afterSpace] == '%') "por ciento" else "por mil"
            return Match(afterSpace + 1, speak(n) + " " + word, NormRule.PERCENT)
        }
        if (options.on(NormRule.UNITS)) unitAt(t, afterSpace)?.let { (end, u) ->
            val one = n.isInteger && n.value == 1L
            val words = speak(n, u.gender, beforeNoun = true)
            return Match(end, words + " " + (if (one) u.singular else u.plural), NormRule.UNITS)
        }
        if (options.on(NormRule.FRACTIONS) && j + 1 < t.length && t[j] == ' ' && t[j + 1] in UNICODE_FRACTIONS && n.isInteger) {
            val (num, den) = UNICODE_FRACTIONS.getValue(t[j + 1])
            return Match(j + 2, speak(n) + " y " + fraction(num, den).removePrefix("un "), NormRule.FRACTIONS)
        }
        // Letras pegadas: "4G", "3D" (código), sin tocar las letras.
        if (j < t.length && t[j].isLetter()) {
            if (!options.on(NormRule.CODES)) return null
            val letters = Regex("\\G\\p{L}+").find(t, j)!!.value
            return Match(j + letters.length, speak(n) + " " + letters, NormRule.CODES)
        }
        if (!options.on(NormRule.CARDINALS) && n.isInteger) return null
        if (!n.isInteger && !options.on(NormRule.DECIMALS)) return null
        // Concordancia con el sustantivo siguiente: "un libro", "una casa", "doscientas personas".
        val next = nextWord(t, j)
        val beforeNoun = next != null && next.lowercase() !in FUNCTION_WORDS && next.first().isLowerCase()
        val gender = if (beforeNoun) SpanishNumbers.genderOf(next!!) else Gender.MASCULINE
        return Match(j, speak(n, gender, beforeNoun), if (n.isInteger) NormRule.CARDINALS else NormRule.DECIMALS)
    }

    private fun ordinalSuffix(t: String, j: Int): Triple<Int, Gender, Boolean>? {
        val rest = t.substring(j, minOf(t.length, j + 4))
        val options = listOf(
            ".º" to (Gender.MASCULINE to false), "º" to (Gender.MASCULINE to false), ".°" to (Gender.MASCULINE to false),
            ".ª" to (Gender.FEMININE to false), "ª" to (Gender.FEMININE to false),
            ".er" to (Gender.MASCULINE to true), "er" to (Gender.MASCULINE to true),
            ".ra" to (Gender.FEMININE to false), "ra" to (Gender.FEMININE to false), "da" to (Gender.FEMININE to false),
            "do" to (Gender.MASCULINE to false), "ro" to (Gender.MASCULINE to false), "to" to (Gender.MASCULINE to false),
            "vo" to (Gender.MASCULINE to false), "no" to (Gender.MASCULINE to false), "mo" to (Gender.MASCULINE to false),
        )
        for ((suffix, g) in options) {
            if (rest.startsWith(suffix)) {
                val end = j + suffix.length
                if (end < t.length && t[end].isLetterOrDigit()) continue
                // "°" sin punto es grado, no ordinal; "2do"/"4to" solo con su número correcto.
                if (suffix.length == 2 && suffix[0].isLetter() && !latamSuffixFits(t.substring(0, j).takeLastWhile { it.isDigit() }, suffix)) continue
                return Triple(end, g.first, g.second)
            }
        }
        return null
    }

    /** 1ro/1ra, 2do/2da, 3ro/3ra, 3er/1er, 4to, 5to, 6to, 7mo, 8vo, 9no, 10mo: el sufijo debe corresponder al número. */
    private fun latamSuffixFits(digits: String, suffix: String): Boolean {
        val last = digits.lastOrNull() ?: return false
        val n = digits.toIntOrNull() ?: return false
        return when (suffix) {
            "er" -> last == '1' || last == '3'
            "ra", "ro" -> last == '1' || last == '3'
            "da", "do" -> last == '2'
            "to" -> last == '4' || last == '5' || last == '6'
            "mo" -> last == '7' || n % 10 == 0
            "vo" -> last == '8'
            "no" -> last == '9'
            else -> false
        }
    }

    // ------------------------------------------------------------------ fechas y horas

    private val dmy = Regex("\\G(\\d{1,2})([/.\\-])(\\d{1,2})\\2(\\d{4})(?!\\d)")
    private val iso = Regex("\\G(\\d{4})-(\\d{2})-(\\d{2})(?!\\d)")

    private fun date(t: String, i: Int): Match? {
        iso.find(t, i)?.takeIf { it.range.first == i }?.let { m ->
            val (y, mo, d) = m.destructured
            dateWords(d.toInt(), mo.toInt(), y.toInt())?.let { return Match(m.range.last + 1, it, NormRule.DATES) }
        }
        val m = dmy.find(t, i)?.takeIf { it.range.first == i } ?: return null
        val a = m.groupValues[1].toInt(); val b = m.groupValues[3].toInt(); val y = m.groupValues[4].toInt()
        // Convención hispana día/mes; si solo vale mes/día (p. ej. 05/25/1810), se usa esa (única lectura posible).
        val words = dateWords(a, b, y) ?: dateWords(b, a, y) ?: return null
        return Match(m.range.last + 1, words, NormRule.DATES)
    }

    private fun dateWords(day: Int, month: Int, year: Int): String? {
        if (month !in 1..12 || year < 100) return null
        val max = when (month) { 2 -> if (year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)) 29 else 28; 4, 6, 9, 11 -> 30; else -> 31 }
        if (day !in 1..max) return null
        val d = if (day == 1 && options.firstOfMonthOrdinal) "primero" else SpanishNumbers.cardinal(day.toLong())
        return "$d de ${SpanishNumbers.months[month - 1]} de ${SpanishNumbers.cardinal(year.toLong())}"
    }

    private val hhmm = Regex("\\G([01]?\\d|2[0-3]):([0-5]\\d)(?::([0-5]\\d))?(?!\\d)")
    private val hourSuffix = Regex("\\G ?(h|hs|hrs|horas|am|pm|a\\. ?m\\.|p\\. ?m\\.)(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)

    private fun time(t: String, i: Int): Match? {
        val m = hhmm.find(t, i)?.takeIf { it.range.first == i } ?: return null
        val hText = m.groupValues[1]
        val h = hText.toInt(); val mi = m.groupValues[2].toInt(); val s = m.groupValues[3].takeIf { it.isNotEmpty() }?.toInt()
        var end = m.range.last + 1
        val suffix = hourSuffix.find(t, end)?.takeIf { it.range.first == end }
        val prev = prevWord(t, i).lowercase()
        // Solo es hora con indicios: dos dígitos de hora, "la/las" delante o "h", "horas", "a. m." detrás.
        val looksLikeTime = hText.length == 2 || prev == "la" || prev == "las" || suffix != null || s != null
        if (!looksLikeTime) {
            // "Juan 3:16": dos números, sin inventar que es una hora.
            return Match(end, SpanishNumbers.cardinal(h.toLong()) + " " + SpanishNumbers.cardinal(mi.toLong()), NormRule.TIMES)
        }
        val hour = SpanishNumbers.cardinal(h.toLong(), Gender.FEMININE)
        val sb = StringBuilder()
        if (s != null) {
            sb.append(hour).append(if (h == 1) " hora, " else " horas, ")
                .append(SpanishNumbers.cardinal(mi.toLong())).append(if (mi == 1) " minuto y " else " minutos y ")
                .append(SpanishNumbers.cardinal(s.toLong())).append(if (s == 1) " segundo" else " segundos")
        } else {
            sb.append(hour)
            if (mi == 0) sb.append(if (suffix?.groupValues?.get(1)?.lowercase()?.startsWith("h") == true) " horas" else " en punto")
            else sb.append(" y ").append(SpanishNumbers.cardinal(mi.toLong()))
        }
        if (suffix != null) {
            val sx = suffix.groupValues[1].lowercase().replace(" ", "")
            when {
                sx == "am" || sx == "a.m." -> sb.append(" de la mañana")
                sx == "pm" || sx == "p.m." -> sb.append(if (h in 1..7 || h == 12) " de la tarde" else " de la noche")
            }
            end = suffix.range.last + 1
        }
        return Match(end, sb.toString(), NormRule.TIMES)
    }

    // ------------------------------------------------------------------ monedas

    private data class Money(val singular: String, val plural: String, val gender: Gender, val minor: String?)

    private fun moneyFor(code: String): Money? = when (code) {
        "€", "EUR" -> Money("euro", "euros", Gender.MASCULINE, "céntimos")
        "US$", "U\$S", "u\$s", "USD" -> Money("dólar", "dólares", Gender.MASCULINE, "centavos")
        "£", "GBP" -> Money("libra", "libras", Gender.FEMININE, "peniques")
        "R$", "BRL" -> Money("real", "reales", Gender.MASCULINE, "centavos")
        "ARS" -> Money("peso argentino", "pesos argentinos", Gender.MASCULINE, "centavos")
        "MXN" -> Money("peso mexicano", "pesos mexicanos", Gender.MASCULINE, "centavos")
        "$" -> when (options.dollar) {
            DollarReading.PESOS -> Money("peso", "pesos", Gender.MASCULINE, "centavos")
            DollarReading.DOLLARS -> Money("dólar", "dólares", Gender.MASCULINE, "centavos")
            DollarReading.NUMBER_ONLY -> Money("", "", Gender.MASCULINE, null)
        }
        else -> null
    }

    private val prefixMoney = Regex("\\G(US\\$|U\\\$S|u\\\$s|R\\$|\\$|€|£|USD|EUR|GBP|BRL|ARS|MXN) ?(?=\\d)")
    private val suffixMoney = Regex("\\G ?(€|USD|EUR|GBP|ARS|MXN|\\$)(?![\\p{L}\\p{N}])")

    private fun currency(t: String, i: Int): Match? {
        if (t[i].isDigit()) {
            val n = readNumber(t, i) ?: return null
            val m = suffixMoney.find(t, n.end)?.takeIf { it.range.first == n.end } ?: return null
            val money = moneyFor(m.groupValues[1]) ?: return null
            return Match(m.range.last + 1, moneyWords(n, money), NormRule.CURRENCY)
        }
        val m = prefixMoney.find(t, i)?.takeIf { it.range.first == i } ?: return null
        val money = moneyFor(m.groupValues[1]) ?: return null
        val n = readNumber(t, m.range.last + 1) ?: return null
        // Escala escrita después: "$5 millones" → "cinco millones de pesos".
        val scale = Regex("\\G (millón|millones|mil millones|billón|billones)(?![\\p{L}])").find(t, n.end)?.takeIf { it.range.first == n.end }
        if (scale != null) {
            val unit = if (money.plural.isEmpty()) "" else " de " + money.plural
            return Match(scale.range.last + 1, speak(n, beforeNoun = true) + " " + scale.groupValues[1] + unit, NormRule.CURRENCY)
        }
        return Match(n.end, moneyWords(n, money), NormRule.CURRENCY)
    }

    private fun moneyWords(n: Num, money: Money): String {
        if (money.singular.isEmpty()) {
            // "$" sin moneda elegida: solo el número ("doce con cincuenta").
            val dec = n.decDigits
            return if (dec != null && dec.length == 2) speak(n.copy(decDigits = null)) + " con " + SpanishNumbers.cardinal(dec.toLong()) else speak(n)
        }
        val v = n.value ?: return speak(n) + " " + money.plural
        val dec = n.decDigits
        val intN = n.copy(decDigits = null)
        val name = if (v == 1L) money.singular else money.plural
        val de = if (SpanishNumbers.needsDe(v)) " de" else ""
        val base = speak(intN, money.gender, beforeNoun = true) + de + " " + name
        if (dec == null) return base
        if (dec.length != 2) return speak(n, money.gender) + " " + money.plural
        val cents = dec.toLong()
        return if (cents == 0L) base else base + " con " + SpanishNumbers.cardinal(cents)
    }

    // ------------------------------------------------------------------ rangos, fracciones, teléfonos

    private val rangeRe = Regex("\\G(\\d{1,4})(?:[-–]| – | - )(\\d{1,4})(?![\\d/:.,]\\d)")

    private fun range(t: String, i: Int): Match? {
        val m = rangeRe.find(t, i)?.takeIf { it.range.first == i } ?: return null
        val (a, b) = m.destructured
        if ((a.length > 1 && a.startsWith("0")) || (b.length > 1 && b.startsWith("0"))) return null
        // "1990-91": segundo año abreviado. En otro caso el segundo debe ser mayor (si no, puede ser un código).
        val av = a.toLong(); val bv = b.toLong()
        if (bv <= av && !(a.length == 4 && b.length == 2)) return null
        var end = m.range.last + 1
        val first = SpanishNumbers.cardinal(av)
        var second = SpanishNumbers.cardinal(bv)
        val afterSpace = if (end < t.length && t[end] == ' ') end + 1 else end
        if (options.on(NormRule.UNITS)) unitAt(t, afterSpace)?.let { (e, u) ->
            second = SpanishNumbers.cardinal(bv, u.gender, beforeNoun = true) + " " + u.plural
            end = e
        }
        if (options.on(NormRule.PERCENT) && afterSpace < t.length && t[afterSpace] == '%') { second += " por ciento"; end = afterSpace + 1 }
        return Match(end, "$first a $second", NormRule.RANGES)
    }

    private val slashRe = Regex("\\G(\\d{1,4})/(\\d{1,4})(?![\\d/])")

    private fun slash(t: String, i: Int): Match? {
        val m = slashRe.find(t, i)?.takeIf { it.range.first == i } ?: return null
        val (a, b) = m.destructured
        if (a.startsWith("0") || b.startsWith("0")) {
            return Match(m.range.last + 1, SpanishNumbers.digits(a) + " barra " + SpanishNumbers.digits(b), NormRule.FRACTIONS)
        }
        val den = b.toInt()
        val num = a.toInt()
        // Solo fracciones plausibles (propias o poco mayores que la unidad): "24/7" no es una fracción.
        if (den in FRACTION_NAMES && num in 1 until den * 2) return Match(m.range.last + 1, fraction(num, den), NormRule.FRACTIONS)
        // Sin denominador con nombre: no se inventa que es una fracción.
        return Match(m.range.last + 1, SpanishNumbers.cardinal(num.toLong()) + " barra " + SpanishNumbers.cardinal(den.toLong()), NormRule.FRACTIONS)
    }

    private fun fraction(num: Int, den: Int): String {
        val (sing, plural) = FRACTION_NAMES.getValue(den)
        return if (num == 1) "un $sing" else SpanishNumbers.cardinal(num.toLong(), beforeNoun = true) + " " + plural
    }

    private val phoneRe = Regex("\\G(\\+\\d{1,3}[ .\\-]?)?(\\(\\d{1,5}\\)[ .\\-]?)?\\d{2,5}(?:[ .\\-]\\d{2,5}){1,4}(?!\\d)")
    private val phoneKeyword = Regex("(tel\\.?|teléfono|telefono|celular|cel\\.|móvil|movil|whatsapp|fax|llam[ae]\\w* al?)[:\\s]*$", RegexOption.IGNORE_CASE)

    private fun phone(t: String, i: Int): Match? {
        val m = phoneRe.find(t, i)?.takeIf { it.range.first == i } ?: return null
        val v = m.value
        val digits = v.count { it.isDigit() }
        if (digits !in 7..15) return null
        val groups = v.split(Regex("[ .\\-()]+")).filter { it.isNotEmpty() }
        val keyword = phoneKeyword.containsMatchIn(t.substring(maxOf(0, i - 24), i))
        val strong = v.startsWith("+") || v.startsWith("(") || keyword || (groups.size >= 3 && groups.none { it.length > 4 } && !v.contains('.'))
        if (!strong) return null
        val spoken = groups.joinToString(", ") { g ->
            if (g.startsWith("+")) "más " + SpanishNumbers.cardinal(g.drop(1).toLong()) else SpanishNumbers.digits(g)
        }
        return Match(m.range.last + 1, spoken, NormRule.PHONES)
    }

    // ------------------------------------------------------------------ letras: abreviaturas, romanos, códigos

    private fun abbreviation(t: String, i: Int): Match? {
        // "s. XIX" → "siglo diecinueve"; solo delante de un romano.
        if (t.startsWith("s. ", i) || t.startsWith("S. ", i)) {
            val w = wordAt(t, i + 3)
            if (w.isNotEmpty() && SpanishNumbers.roman(w) != null) return Match(i + 2, "siglo", NormRule.ABBREVIATIONS)
        }
        for ((abbr, full) in ABBREVIATIONS) {
            if (!t.startsWith(abbr, i)) continue
            val end = i + abbr.length
            if (end < t.length && t[end].isLetterOrDigit()) continue
            return Match(end, full, NormRule.ABBREVIATIONS)
        }
        return null
    }

    private fun roman(t: String, i: Int, centuryCtx: Boolean): Match? {
        val w = wordAt(t, i)
        if (w.isEmpty() || w.any { it !in "IVXLCDM" }) return null
        val v = SpanishNumbers.roman(w) ?: return null
        val prev = prevWord(t, i)
        val p = prev.lowercase()
        return when {
            centuryCtx || p in CENTURY_WORDS || prev == "s." -> Match(i + w.length, SpanishNumbers.cardinal(v.toLong()), NormRule.ROMAN)
            p in NUMBERED_WORDS -> Match(i + w.length, SpanishNumbers.cardinal(v.toLong()), NormRule.ROMAN)
            // Nombre propio + romano ("Felipe II", "Juan Pablo II"): ordinal hasta décimo, cardinal desde once.
            prev.length > 1 && prev.first().isUpperCase() && prev.drop(1).all { it.isLowerCase() } && v <= 50 -> {
                val g = if (prev in FEMININE_NAMES) Gender.FEMININE else Gender.MASCULINE
                val words = if (v <= 10) SpanishNumbers.ordinal(v, g)!! else SpanishNumbers.cardinal(v.toLong())
                Match(i + w.length, words, NormRule.ROMAN)
            }
            else -> null
        }
    }

    private val letterCodeRe = Regex("\\G(\\p{L}+)-?(\\d+)(?![\\p{L}\\p{N}])")

    private fun letterCode(t: String, i: Int): Match? {
        val m = letterCodeRe.find(t, i)?.takeIf { it.range.first == i } ?: return null
        val (letters, digits) = m.destructured
        val num = if (digits.length <= 4 && !(digits.length > 1 && digits.startsWith("0"))) SpanishNumbers.cardinal(digits.toLong()) else SpanishNumbers.digits(digits)
        return Match(m.range.last + 1, "$letters $num", NormRule.CODES)
    }

    // ------------------------------------------------------------------ unidades

    private data class Unit(val singular: String, val plural: String, val gender: Gender = Gender.MASCULINE)

    private fun unitAt(t: String, j: Int): Pair<Int, Unit>? {
        if (j >= t.length) return null
        for ((sym, u) in UNITS) {
            if (!t.startsWith(sym, j)) continue
            val end = j + sym.length
            if (end < t.length && (t[end].isLetterOrDigit() || t[end] == '/' || t[end] == '²' || t[end] == '³')) continue
            return end to u
        }
        return null
    }

    // ------------------------------------------------------------------ utilidades

    private fun boundaryBefore(t: String, i: Int): Boolean {
        if (i == 0) return true
        val p = t[i - 1]
        if (p.isLetterOrDigit()) return false
        // "COVID-19": el guion entre letra y número es parte del código (lo trata letterCode).
        if (p == '-' && i >= 2 && t[i - 2].isLetter() && t[i].isDigit()) return false
        return true
    }

    private fun wordAt(t: String, i: Int): String {
        var j = i
        while (j < t.length && t[j].isLetter()) j++
        return t.substring(i, j)
    }

    /** Palabra anterior (con su punto si es abreviatura, p. ej. "s." o "cap."). */
    private fun prevWord(t: String, i: Int): String {
        var j = i - 1
        while (j >= 0 && t[j] == ' ') j--
        val end = j + 1
        while (j >= 0 && (t[j].isLetter() || t[j] == '.')) j--
        return t.substring(j + 1, end).trimStart('.')
    }

    private fun nextWord(t: String, j: Int): String? {
        if (j >= t.length || t[j] != ' ') return null
        val w = wordAt(t, j + 1)
        return w.ifEmpty { null }
    }

    companion object {
        /** Versión de las reglas: entra en la clave de caché del audio de los segmentos que cambian. */
        const val VERSION = "1"

        private val CURRENCY_SYMBOLS = setOf('$', '€', '£')
        private val CONTINUE_CTX = setOf("y", "e", "o", "u", "al", "a", "hasta", "del", "entre", "siglos", "siglo", "s")
        private val CENTURY_WORDS = setOf("siglo", "siglos")
        private val NUMBERED_WORDS = setOf(
            "capítulo", "capítulos", "cap.", "tomo", "tomos", "libro", "libros", "parte", "partes", "volumen", "vol.", "acto", "actos",
            "escena", "canto", "título", "artículo", "art.", "lección", "unidad", "fascículo", "apartado", "sección", "anexo",
            "cuadro", "tabla", "figura", "fig.", "tema", "bloque", "módulo", "nivel", "época", "fase", "etapa", "olimpiada", "edición",
            "tipo", "clase", "grado", "categoría", "estadio", "episodio", "temporada", "concilio", "congreso", "sinfonía", "salmo",
        )
        private val FEMININE_NAMES = setOf(
            "Isabel", "María", "Juana", "Catalina", "Victoria", "Ana", "Leonor", "Cristina", "Margarita", "Urraca", "Berenguela",
            "Blanca", "Constanza", "Mariana", "Carlota", "Sofía", "Beatriz",
        )
        private val FUNCTION_WORDS = setOf(
            "de", "del", "y", "e", "o", "u", "a", "al", "en", "por", "para", "con", "sin", "que", "entre", "sobre", "hasta", "desde",
            "contra", "según", "tras", "ante", "bajo", "es", "son", "fue", "era", "más", "menos", "como", "cuando", "si",
            "no", "ya", "se", "lo", "la", "las", "los", "el", "un", "una", "le", "les", "me", "te", "nos",
        )
        private val ABBREVIATIONS: List<Pair<String, String>> = listOf(
            "EE. UU." to "Estados Unidos", "EE.UU." to "Estados Unidos", "a. C." to "antes de Cristo", "d. C." to "después de Cristo",
            "a.C." to "antes de Cristo", "d.C." to "después de Cristo", "p. ej." to "por ejemplo", "n.º" to "número", "N.º" to "número",
            "Srta." to "señorita", "Sras." to "señoras", "Sres." to "señores", "Sra." to "señora", "Sr." to "señor",
            "Dra." to "doctora", "Dr." to "doctor", "Uds." to "ustedes", "Ud." to "usted", "Vds." to "ustedes", "Vd." to "usted",
            "Profa." to "profesora", "Prof." to "profesor", "Lic." to "licenciado", "Lcda." to "licenciada", "Ing." to "ingeniero",
            "Arq." to "arquitecto", "Gral." to "general", "Cnel." to "coronel", "Mtro." to "maestro", "Mtra." to "maestra",
            "Dña." to "doña", "Sto." to "santo", "Sta." to "santa", "Cía." to "compañía", "Excmo." to "excelentísimo",
            "etc." to "etcétera", "págs." to "páginas", "pág." to "página", "pp." to "páginas", "núm." to "número", "Núm." to "número",
            "nº" to "número", "Nº" to "número", "tel." to "teléfono", "Tel." to "teléfono", "avda." to "avenida", "Avda." to "avenida",
            "av." to "avenida", "Av." to "avenida", "aprox." to "aproximadamente", "vol." to "volumen", "Vol." to "volumen",
            "cap." to "capítulo", "Cap." to "capítulo", "dpto." to "departamento", "Dpto." to "departamento", "hnos." to "hermanos",
            "máx." to "máximo", "mín." to "mínimo", "admón." to "administración", "art." to "artículo", "Art." to "artículo",
            "fig." to "figura", "Fig." to "figura",
        ).sortedByDescending { it.first.length }

        private val UNITS: List<Pair<String, Unit>> = listOf(
            "km/h" to Unit("kilómetro por hora", "kilómetros por hora"), "m/s" to Unit("metro por segundo", "metros por segundo"),
            "km²" to Unit("kilómetro cuadrado", "kilómetros cuadrados"), "m²" to Unit("metro cuadrado", "metros cuadrados"),
            "m2" to Unit("metro cuadrado", "metros cuadrados"), "m³" to Unit("metro cúbico", "metros cúbicos"),
            "m3" to Unit("metro cúbico", "metros cúbicos"), "cm²" to Unit("centímetro cuadrado", "centímetros cuadrados"),
            "kWh" to Unit("kilovatio hora", "kilovatios hora"), "mAh" to Unit("miliamperio hora", "miliamperios hora"),
            "kcal" to Unit("kilocaloría", "kilocalorías", Gender.FEMININE), "mph" to Unit("milla por hora", "millas por hora", Gender.FEMININE),
            "°C" to Unit("grado Celsius", "grados Celsius"), "ºC" to Unit("grado Celsius", "grados Celsius"), "° C" to Unit("grado Celsius", "grados Celsius"),
            "°F" to Unit("grado Fahrenheit", "grados Fahrenheit"), "ºF" to Unit("grado Fahrenheit", "grados Fahrenheit"),
            "km" to Unit("kilómetro", "kilómetros"), "cm" to Unit("centímetro", "centímetros"), "mm" to Unit("milímetro", "milímetros"),
            "kg" to Unit("kilogramo", "kilogramos"), "mg" to Unit("miligramo", "miligramos"), "µg" to Unit("microgramo", "microgramos"),
            "mcg" to Unit("microgramo", "microgramos"), "ml" to Unit("mililitro", "mililitros"), "mL" to Unit("mililitro", "mililitros"),
            "cl" to Unit("centilitro", "centilitros"), "cc" to Unit("centímetro cúbico", "centímetros cúbicos"),
            "GB" to Unit("gigabyte", "gigabytes"), "MB" to Unit("megabyte", "megabytes"), "KB" to Unit("kilobyte", "kilobytes"),
            "kB" to Unit("kilobyte", "kilobytes"), "TB" to Unit("terabyte", "terabytes"), "GHz" to Unit("gigahercio", "gigahercios"),
            "MHz" to Unit("megahercio", "megahercios"), "kHz" to Unit("kilohercio", "kilohercios"), "Hz" to Unit("hercio", "hercios"),
            "kW" to Unit("kilovatio", "kilovatios"), "min" to Unit("minuto", "minutos"), "seg" to Unit("segundo", "segundos"),
            "ms" to Unit("milisegundo", "milisegundos"), "hs" to Unit("hora", "horas", Gender.FEMININE),
            "m" to Unit("metro", "metros"), "g" to Unit("gramo", "gramos"), "l" to Unit("litro", "litros"), "L" to Unit("litro", "litros"),
            "h" to Unit("hora", "horas", Gender.FEMININE), "s" to Unit("segundo", "segundos"), "W" to Unit("vatio", "vatios"),
            "V" to Unit("voltio", "voltios"), "°" to Unit("grado", "grados"), "º" to Unit("grado", "grados"),
        ).sortedByDescending { it.first.length }

        private val FRACTION_NAMES = mapOf(
            2 to ("medio" to "medios"), 3 to ("tercio" to "tercios"), 4 to ("cuarto" to "cuartos"), 5 to ("quinto" to "quintos"),
            6 to ("sexto" to "sextos"), 7 to ("séptimo" to "séptimos"), 8 to ("octavo" to "octavos"), 9 to ("noveno" to "novenos"),
            10 to ("décimo" to "décimos"), 11 to ("onceavo" to "onceavos"), 12 to ("doceavo" to "doceavos"),
            100 to ("centésimo" to "centésimos"), 1000 to ("milésimo" to "milésimos"),
        )
        private val UNICODE_FRACTIONS = mapOf(
            '½' to (1 to 2), '⅓' to (1 to 3), '⅔' to (2 to 3), '¼' to (1 to 4), '¾' to (3 to 4), '⅕' to (1 to 5),
            '⅛' to (1 to 8), '⅜' to (3 to 8), '⅝' to (5 to 8), '⅞' to (7 to 8),
        )
    }
}
