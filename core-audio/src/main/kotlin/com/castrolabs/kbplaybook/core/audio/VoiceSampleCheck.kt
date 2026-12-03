package com.castrolabs.kbplaybook.core.audio

import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

/** Problema detectado en una grabación de voz para KB My Voice. */
enum class VoiceSampleIssue {
    /** Menos voz útil que el mínimo: el clon sale inestable. */
    TOO_SHORT,
    /** Casi silencio: el micrófono no captó la voz. */
    TOO_QUIET,
    /** Muchas muestras en el límite: la voz está saturada. */
    CLIPPED,
    /** Poca diferencia entre la voz y el ruido de fondo. */
    NOISY,
}

/** Resultado del análisis. [ok] es verdadero solo si no hay problemas. */
data class VoiceSampleReport(
    val speechSeconds: Double,
    val totalSeconds: Double,
    /** Nivel de la voz (percentil 90 de energía por ventana), en dBFS. */
    val speechDbfs: Double,
    /** Nivel del fondo (percentil 10), en dBFS. */
    val noiseDbfs: Double,
    val clippedRatio: Double,
    val issues: Set<VoiceSampleIssue>,
) {
    val snrDb: Double get() = speechDbfs - noiseDbfs
    val ok: Boolean get() = issues.isEmpty()
}

/**
 * Revisa una muestra de voz antes de usarla como referencia de clonación. Trabaja con ventanas de 20 ms:
 * la voz se estima con el percentil 90 de energía y el fondo con el percentil 10 (las pausas naturales).
 * Los umbrales son conservadores y están cubiertos por pruebas con señales sintéticas.
 */
object VoiceSampleCheck {
    const val MIN_SPEECH_SECONDS = 5.0
    const val MIN_SPEECH_DBFS = -40.0
    const val MIN_SNR_DB = 20.0
    const val MAX_CLIPPED_RATIO = 0.001
    private const val CLIP_LEVEL = 0.99f
    private const val WINDOW_MS = 20

    fun analyze(samples: FloatArray, sampleRate: Int): VoiceSampleReport {
        require(sampleRate > 0)
        val window = max(1, sampleRate * WINDOW_MS / 1000)
        val levels = ArrayList<Double>(samples.size / window + 1)
        var clipped = 0
        var i = 0
        while (i < samples.size) {
            val end = minOf(samples.size, i + window)
            var sum = 0.0
            for (j in i until end) {
                val s = samples[j]
                if (s >= CLIP_LEVEL || s <= -CLIP_LEVEL) clipped++
                sum += s.toDouble() * s
            }
            levels += dbfs(sqrt(sum / (end - i)))
            i = end
        }
        val total = samples.size.toDouble() / sampleRate
        if (levels.isEmpty()) {
            return VoiceSampleReport(0.0, 0.0, -120.0, -120.0, 0.0, setOf(VoiceSampleIssue.TOO_SHORT, VoiceSampleIssue.TOO_QUIET))
        }
        val sorted = levels.sorted()
        val speech = percentile(sorted, 0.90)
        val noise = percentile(sorted, 0.10)
        // Voz útil: ventanas a menos de 25 dB del nivel de la voz y por encima del fondo + 10 dB.
        val threshold = max(speech - 25.0, noise + 10.0)
        val speechSeconds = levels.count { it >= threshold } * WINDOW_MS / 1000.0
        val clippedRatio = clipped.toDouble() / samples.size
        val issues = buildSet {
            if (speechSeconds < MIN_SPEECH_SECONDS) add(VoiceSampleIssue.TOO_SHORT)
            if (speech < MIN_SPEECH_DBFS) add(VoiceSampleIssue.TOO_QUIET)
            if (clippedRatio > MAX_CLIPPED_RATIO) add(VoiceSampleIssue.CLIPPED)
            if (speech >= MIN_SPEECH_DBFS && speech - noise < MIN_SNR_DB) add(VoiceSampleIssue.NOISY)
        }
        return VoiceSampleReport(speechSeconds, total, speech, noise, clippedRatio, issues)
    }

    private fun dbfs(rms: Double): Double = if (rms <= 1e-6) -120.0 else 20 * log10(rms)

    private fun percentile(sorted: List<Double>, p: Double): Double =
        sorted[((sorted.size - 1) * p).toInt().coerceIn(0, sorted.size - 1)]
}
