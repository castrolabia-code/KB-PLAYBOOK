package com.castrolabs.kbplaybook.narration

import com.castrolabs.kbplaybook.engine.text.SentenceContinuation

import com.castrolabs.kbplaybook.engine.cache.AudioCacheKey
import com.castrolabs.kbplaybook.engine.cache.AudioSegmentCache
import com.castrolabs.kbplaybook.engine.cache.WavWriter
import com.castrolabs.kbplaybook.engine.text.PreparedSegment
import com.castrolabs.kbplaybook.engine.tts.SynthesisParams
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Resultado de preparar un segmento: archivo listo y, si hubo síntesis, su RTF medido, el tiempo de síntesis
 * y el tiempo de CPU del proceso durante ella (0 si vino de la caché).
 */
data class RenderedSegment(val file: File, val durationMs: Long, val rtf: Double?, val synthMs: Long = 0, val cpuMs: Long = 0) {
    val synthesized: Boolean get() = rtf != null
}

/**
 * Prepara el audio de un segmento: lo toma de la caché o lo sintetiza y lo guarda de forma atómica.
 * Lo usan tanto la narración inmediata como la preparación en segundo plano, para que ambas produzcan
 * exactamente las mismas claves de caché.
 */
class SegmentRenderer(
    private val cache: AudioSegmentCache,
    private val synthesizer: SegmentSynthesizer,
    private val params: SynthesisParams,
    private val paragraphPauseMs: Int,
    private val bookId: String,
) {
    fun pauseAfter(plan: List<PreparedSegment>, i: Int): Int {
        // Oración que sigue en el próximo fragmento: sin pausa de párrafo (Fase 9.2).
        if (SentenceContinuation.continues(plan, i)) return 0
        val seg = plan[i]
        val endsParagraph = i == plan.lastIndex || plan[i + 1].paragraphIndex != seg.paragraphIndex ||
            plan[i + 1].position.chapterIndex != seg.position.chapterIndex
        return if (endsParagraph) paragraphPauseMs else 0
    }

    fun keyFor(plan: List<PreparedSegment>, i: Int): AudioCacheKey {
        val seg = plan[i]
        return AudioCacheKey(
            bookId = bookId,
            textHash = AudioCacheKey.textHash(seg.text),
            voiceId = synthesizer.voiceKey,
            modelVersion = synthesizer.modelVersion,
            synthesisParams = "p=${params.pitch};s=${params.speechRate};pause=${pauseAfter(plan, i)}" +
                (if (SentenceContinuation.continues(plan, i)) ";cont1" else "") +
                (if (synthesizer is DialogueSynthesizer) ";sp1" else "") +
                synthesizer.cacheSuffix(seg.text).let { if (it.isEmpty()) "" else ";$it" },
            position = seg.position,
        )
    }

    suspend fun isCached(plan: List<PreparedSegment>, i: Int): Boolean =
        withContext(Dispatchers.IO) { cache.get(keyFor(plan, i)) != null }

    suspend fun render(plan: List<PreparedSegment>, i: Int): Result<RenderedSegment> {
        val key = keyFor(plan, i)
        withContext(Dispatchers.IO) { cache.get(key) }?.let {
            return Result.success(RenderedSegment(it, WavWriter.durationMs(it), null))
        }
        val tmp = withContext(Dispatchers.IO) { cache.tempFileFor(key) }
        val t0 = System.nanoTime()
        val cpu0 = android.os.Process.getElapsedCpuTime()
        val continues = SentenceContinuation.continues(plan, i)
        val synth = (synthesizer as? DialogueSynthesizer)
            ?.synthesizeSpans(
                com.castrolabs.kbplaybook.engine.text.DialogueSplitter.spansFor(plan, i).let { spans ->
                    if (!continues || spans.isEmpty()) spans
                    else spans.dropLast(1) + spans.last().copy(text = SentenceContinuation.mark(spans.last().text))
                },
                tmp, pauseAfter(plan, i),
            )
            ?: synthesizer.synthesize(if (continues) SentenceContinuation.mark(plan[i].text) else plan[i].text, tmp, pauseAfter(plan, i))
        return withContext(Dispatchers.IO) {
            runCatching {
                synth.getOrThrow()
                val f = cache.commit(key, tmp)
                val audioMs = WavWriter.durationMs(f)
                val synthMs = (System.nanoTime() - t0) / 1_000_000
                val cpuMs = android.os.Process.getElapsedCpuTime() - cpu0
                RenderedSegment(f, audioMs, if (audioMs > 0) synthMs.toDouble() / audioMs else null, synthMs, cpuMs)
            }.onFailure { tmp.delete() }
        }
    }
}
