package com.castrolabs.kbplaybook.engine.cache

import com.castrolabs.kbplaybook.core.model.TextPosition
import java.security.MessageDigest

/**
 * Identidad de un segmento de audio sintetizado. Cambiar cualquier componente que afecte al sonido
 * produce otra clave, así que solo se invalidan los segmentos afectados.
 */
data class AudioCacheKey(
    val bookId: String,
    /** Hash del texto normalizado del segmento (cambia si cambia la extracción o la limpieza). */
    val textHash: String,
    val voiceId: String,
    val modelVersion: String,
    /** Parámetros que alteran el audio sintetizado (velocidad de síntesis, tono, pausas). */
    val synthesisParams: String,
    val position: TextPosition,
) {
    /** Nombre de archivo estable y seguro (hex SHA-256), sin datos del usuario en claro. */
    fun fileName(): String = sha256Hex(
        listOf(
            bookId, textHash, voiceId, modelVersion, synthesisParams,
            position.chapterIndex.toString(), position.segmentIndex.toString(),
        ).joinToString("\u001F"),
    ) + ".wav"

    companion object {
        fun textHash(text: String): String = sha256Hex(text).take(32)

        internal fun sha256Hex(value: String): String =
            MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
    }
}
