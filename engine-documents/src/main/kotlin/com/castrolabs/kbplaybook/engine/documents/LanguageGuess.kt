package com.castrolabs.kbplaybook.engine.documents

/**
 * Detección de idioma liviana por palabras funcionales (sin modelos ni red). Suficiente para elegir la
 * voz adecuada entre los idiomas del catálogo; devuelve null si no hay evidencia clara.
 */
object LanguageGuess {
    private val STOPWORDS = mapOf(
        "es" to setOf("el", "la", "de", "que", "y", "en", "los", "las", "un", "una", "por", "con", "para", "del", "se", "no", "es", "su", "al", "como"),
        "en" to setOf("the", "and", "of", "to", "in", "is", "that", "it", "was", "he", "for", "on", "with", "as", "his", "she", "at", "by", "you", "had"),
        "pt" to setOf("o", "a", "de", "que", "e", "do", "da", "em", "um", "uma", "para", "com", "não", "os", "as", "no", "na", "se", "por", "mais"),
        "fr" to setOf("le", "la", "de", "et", "les", "des", "un", "une", "du", "en", "que", "est", "dans", "qui", "pas", "pour", "il", "elle", "au", "sur"),
        "it" to setOf("il", "di", "che", "e", "la", "un", "una", "per", "non", "in", "del", "della", "sono", "con", "gli", "le", "si", "ma", "lo", "nel"),
        "de" to setOf("der", "die", "und", "das", "ist", "nicht", "ein", "eine", "zu", "den", "mit", "sich", "des", "auf", "für", "im", "dem", "von", "es", "auch"),
    )

    fun guess(text: String, sampleChars: Int = 20_000): String? {
        val words = text.take(sampleChars).lowercase().split(Regex("[^\\p{L}]+")).filter { it.isNotEmpty() }
        if (words.size < 20) return null
        val scores = STOPWORDS.mapValues { (_, set) -> words.count { it in set } }
        val best = scores.maxByOrNull { it.value } ?: return null
        val second = scores.filterKeys { it != best.key }.values.maxOrNull() ?: 0
        return if (best.value >= words.size * 0.08 && best.value > second * 1.3) best.key else null
    }
}
