package com.castrolabs.kbplaybook.engine.tts.neural

/**
 * Prepara texto para Pocket TTS en español igual que el código oficial de Kyutai
 * (`prepare_text_prompt` con la configuración `spanish.yaml`): sherpa-onnx 1.13.6 no lo hace.
 * - Quita comillas, paréntesis, corchetes y los signos de apertura ¡ ¿; la raya – pasa a coma.
 * - Tras un fin de oración, descarta la coma o el punto y coma que queda suelto.
 * - Pone mayúscula inicial y asegura puntuación final: sin eso el modelo suele comerse la primera
 *   palabra o repetir la última.
 */
object PocketText {
    private val replace = mapOf(
        '"' to "", '“' to "", '”' to "", '„' to "", '«' to "", '»' to "", '’' to "'", '‘' to "'",
        '(' to "", ')' to "", '[' to "", ']' to "", '¡' to "", '¿' to "", '–' to ",",
    )
    private val strayAfterStop = Regex("([.!?…])\\s*[,;:]")
    private val spaces = Regex("\\s+")
    private const val TERMINAL = ".!?…"

    fun prepare(input: String): String {
        val sb = StringBuilder(input.length)
        for (c in input) sb.append(replace[c] ?: c)
        var text = sb.toString().replace(spaces, " ").trim()
        text = strayAfterStop.replace(text, "$1")
        if (text.isEmpty()) return text
        val first = text.indexOfFirst { it.isLetterOrDigit() }
        if (first >= 0 && text[first].isLowerCase()) {
            text = text.substring(0, first) + text[first].uppercaseChar() + text.substring(first + 1)
        }
        if (text.last() !in TERMINAL) {
            // Una coma o dos puntos finales se reemplazan por punto.
            text = text.trimEnd(',', ';', ':', ' ') + "."
        }
        return text
    }
}
