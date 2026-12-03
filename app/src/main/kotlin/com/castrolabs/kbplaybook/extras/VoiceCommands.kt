package com.castrolabs.kbplaybook.extras

import java.text.Normalizer

/** Órdenes que entiende el reproductor por voz. */
sealed interface VoiceCommand {
    data object Play : VoiceCommand
    data object Pause : VoiceCommand
    data object NextChapter : VoiceCommand
    data object PreviousChapter : VoiceCommand
    data class GoToChapter(val number: Int) : VoiceCommand
    data class Rewind(val seconds: Int) : VoiceCommand
    data class Forward(val seconds: Int) : VoiceCommand
    data class Speed(val value: Float) : VoiceCommand
    data object Bookmark : VoiceCommand
    data class SleepMinutes(val minutes: Int) : VoiceCommand
    data object SleepEndOfChapter : VoiceCommand
    data object CancelSleep : VoiceCommand
    data object WhereAmI : VoiceCommand
}

/**
 * Intérprete simple y local de órdenes en español e inglés (sin servicios externos). Recibe las alternativas del
 * reconocedor y devuelve la primera que entiende. Números en cifras o en palabras ("treinta segundos").
 */
object VoiceCommandParser {
    private fun fold(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase().trim()

    private val WORDS = mapOf(
        "un" to 1, "uno" to 1, "una" to 1, "dos" to 2, "tres" to 3, "cuatro" to 4, "cinco" to 5, "seis" to 6, "siete" to 7, "ocho" to 8,
        "nueve" to 9, "diez" to 10, "once" to 11, "doce" to 12, "quince" to 15, "veinte" to 20, "treinta" to 30, "cuarenta" to 40,
        "cuarenta y cinco" to 45, "sesenta" to 60, "noventa" to 90,
        "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10,
        "fifteen" to 15, "twenty" to 20, "thirty" to 30, "forty" to 40, "forty five" to 45, "sixty" to 60, "ninety" to 90,
        "media" to 30, "half" to 30,
    )

    /** Primer número del texto (cifra o palabra); también decimales "1,5" o "uno coma cinco". */
    internal fun number(t: String): Float? {
        Regex("(\\d+(?:[.,]\\d+)?)").find(t)?.let { return it.value.replace(',', '.').toFloatOrNull() }
        Regex("(\\w+) (?:coma|punto|point) (\\w+)").find(t)?.let { m ->
            val a = WORDS[m.groupValues[1]]; val b = WORDS[m.groupValues[2]]
            if (a != null && b != null) return "$a.$b".toFloat()
        }
        // Las frases de dos palabras primero ("cuarenta y cinco").
        WORDS.keys.sortedByDescending { it.length }.firstOrNull { Regex("\\b$it\\b").containsMatchIn(t) }?.let { return WORDS[it]!!.toFloat() }
        return null
    }

    fun parse(alternatives: List<String>): VoiceCommand? = alternatives.firstNotNullOfOrNull { parse(it) }

    fun parse(raw: String): VoiceCommand? {
        val t = fold(raw)
        if (t.isEmpty()) return null
        fun has(vararg w: String) = w.any { Regex("\\b$it\\b").containsMatchIn(t) }
        val n = number(t)
        return when {
            has("cancelar temporizador", "sin temporizador", "cancel timer", "cancel sleep") -> VoiceCommand.CancelSleep
            has("temporizador", "dormir", "apagar en", "sleep", "timer") && has("capitulo", "chapter") -> VoiceCommand.SleepEndOfChapter
            has("temporizador", "dormir", "apagar en", "sleep", "timer") && n != null -> VoiceCommand.SleepMinutes(if (has("hora", "horas", "hour", "hours")) (n * 60).toInt() else n.toInt())
            has("velocidad", "speed") && n != null && n in 0.5f..3f -> VoiceCommand.Speed(n)
            has("mas rapido", "faster") -> VoiceCommand.Speed(1.25f)
            has("mas lento", "slower") -> VoiceCommand.Speed(0.9f)
            has("marcador", "marca", "bookmark") -> VoiceCommand.Bookmark
            has("donde estoy", "que capitulo", "where am i") -> VoiceCommand.WhereAmI
            has("siguiente capitulo", "proximo capitulo", "capitulo siguiente", "next chapter") -> VoiceCommand.NextChapter
            has("capitulo anterior", "anterior capitulo", "previous chapter") -> VoiceCommand.PreviousChapter
            has("capitulo", "chapter") && n != null && n >= 1 -> VoiceCommand.GoToChapter(n.toInt())
            has("retroceder", "atras", "volver", "rewind", "back") -> VoiceCommand.Rewind(secondsOf(t, n) ?: 30)
            has("adelantar", "avanzar", "saltar", "forward", "skip") -> VoiceCommand.Forward(secondsOf(t, n) ?: 30)
            has("pausa", "pausar", "detener", "para", "stop", "pause") -> VoiceCommand.Pause
            has("seguir", "continuar", "reproducir", "play", "resume", "continue", "dale") -> VoiceCommand.Play
            has("siguiente", "next") -> VoiceCommand.NextChapter
            has("anterior", "previous") -> VoiceCommand.PreviousChapter
            else -> null
        }
    }

    private fun secondsOf(t: String, n: Float?): Int? {
        n ?: return null
        val minutes = Regex("\\b(minuto|minutos|minute|minutes)\\b").containsMatchIn(t)
        return ((if (minutes) n * 60 else n).toInt()).coerceIn(1, 3600)
    }
}
