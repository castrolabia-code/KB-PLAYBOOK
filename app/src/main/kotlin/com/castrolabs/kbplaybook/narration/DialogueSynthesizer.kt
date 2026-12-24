package com.castrolabs.kbplaybook.narration

import com.castrolabs.kbplaybook.engine.cache.WavWriter
import com.castrolabs.kbplaybook.engine.text.SpeechSpan
import java.io.File

/**
 * Narrador y diálogos con voces distintas. Cada segmento se parte en tramos ([com.castrolabs.kbplaybook.engine.text.DialogueSplitter])
 * y los tramos se sintetizan con su voz y se unen en un solo archivo, así que posiciones y caché siguen siendo por segmento.
 * Las dos voces deben ser del mismo paquete (mismo modelo cargado y misma frecuencia de muestreo).
 */
class DialogueSynthesizer(
    private val narrator: SegmentSynthesizer,
    private val dialogue: SegmentSynthesizer,
) : SegmentSynthesizer {
    override val voiceKey = narrator.voiceKey
    override val modelVersion = narrator.modelVersion + "+dlg:" + dialogue.voiceKey + "/" + dialogue.modelVersion
    override fun cacheSuffix(text: String): String = narrator.cacheSuffix(text)

    /** Sin contexto de párrafo todo lo dice el narrador. */
    override suspend fun synthesize(text: String, target: File, trailingSilenceMs: Int): Result<Long> =
        narrator.synthesize(text, target, trailingSilenceMs)

    suspend fun synthesizeSpans(spans: List<SpeechSpan>, target: File, trailingSilenceMs: Int): Result<Long> {
        if (spans.size == 1) return (if (spans[0].dialogue) dialogue else narrator).synthesize(spans[0].text, target, trailingSilenceMs)
        return runCatching {
            var rate = 0
            val parts = ArrayList<FloatArray>()
            spans.forEachIndexed { k, s ->
                val part = File(target.parentFile, "${target.name}.part$k.wav")
                try {
                    // Un tramo intermedio sin puntuación (inciso con raya) no es fin de oración: coma, no punto.
                    val text = if (k < spans.lastIndex) com.castrolabs.kbplaybook.engine.text.SentenceContinuation.mark(s.text) else s.text
                    (if (s.dialogue) dialogue else narrator).synthesize(text, part, 0).getOrThrow()
                    val (pcm, r) = WavWriter.readMono16(part)
                    check(rate == 0 || r == rate) { "Las voces de narrador y diálogo tienen frecuencias distintas ($rate y $r Hz)" }
                    rate = r
                    if (parts.isNotEmpty()) parts += FloatArray(rate * GAP_MS / 1000)
                    parts += pcm
                } finally {
                    part.delete()
                }
            }
            val all = FloatArray(parts.sumOf { it.size })
            var o = 0
            for (p in parts) { p.copyInto(all, o); o += p.size }
            WavWriter.writeMono16(target, all, rate, trailingSilenceMs)
            WavWriter.durationMs(target)
        }
    }

    companion object {
        /** Respiro entre el narrador y el personaje. */
        const val GAP_MS = 120
    }
}
