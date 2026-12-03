package com.castrolabs.kbplaybook.engine.text

import java.security.MessageDigest
import java.util.regex.Matcher
import java.util.regex.Pattern

/** Una regla: cómo debe leerse [word] (palabra o expresión completa, sin distinguir mayúsculas). */
data class PronunciationEntry(val word: String, val sayAs: String)

/**
 * Diccionario de pronunciación del usuario. Reemplaza palabras completas por cómo deben leerse **solo en el texto que
 * recibe el motor de voz**; el texto mostrado y las posiciones no cambian.
 *
 * - Coincidencia por palabra completa (no cambia "cap" dentro de "capítulo"), sin distinguir mayúsculas ni acentos
 *   de mayúscula ("Cap." = "cap.").
 * - Una sola pasada: un reemplazo no vuelve a reemplazarse. Si dos reglas se solapan, gana la más larga.
 * - Determinista: [version] cambia si cambia cualquier regla, para que la caché de audio no mezcle versiones.
 */
class PronunciationDictionary(entries: List<PronunciationEntry>) {
    val entries: List<PronunciationEntry> = entries
        .map { PronunciationEntry(clean(it.word), clean(it.sayAs)) }
        .filter { it.word.isNotEmpty() && it.word.length <= MAX_LEN && it.sayAs.length <= MAX_LEN }
        .distinctBy { it.word.lowercase() }
        .take(MAX_ENTRIES)

    private val lookup = this.entries.associate { it.word.lowercase() to it.sayAs }

    private val pattern: Pattern? = this.entries.takeIf { it.isNotEmpty() }?.let { list ->
        val alternatives = list.map { it.word }.sortedByDescending { it.length }.joinToString("|") { Pattern.quote(it) }
        // Límite de palabra con letras y números Unicode (\b no sirve para "ñ" ni para reglas que terminan en ".").
        Pattern.compile("(?<![\\p{L}\\p{N}])(?:$alternatives)(?![\\p{L}\\p{N}])", Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE)
    }

    val isEmpty: Boolean get() = entries.isEmpty()

    /** Huella corta de las reglas ("" si no hay ninguna). */
    val version: String = if (entries.isEmpty()) "" else {
        val md = MessageDigest.getInstance("SHA-256")
        entries.forEach { md.update("${it.word.lowercase()}\u0000${it.sayAs}\u0001".toByteArray()) }
        md.digest().take(6).joinToString("") { "%02x".format(it) }
    }

    fun apply(text: String): String {
        val p = pattern ?: return text
        val m = p.matcher(text)
        val sb = StringBuffer()
        while (m.find()) m.appendReplacement(sb, Matcher.quoteReplacement(lookup[m.group().lowercase()] ?: m.group()))
        m.appendTail(sb)
        return sb.toString()
    }

    companion object {
        const val MAX_ENTRIES = 500
        const val MAX_LEN = 100
        val EMPTY = PronunciationDictionary(emptyList())

        /** Sin saltos de línea ni tabulaciones (se guardan como líneas TSV) y sin espacios de más. */
        fun clean(s: String): String = s.replace(Regex("[\\t\\r\\n]+"), " ").replace(Regex(" {2,}"), " ").trim()
    }
}
