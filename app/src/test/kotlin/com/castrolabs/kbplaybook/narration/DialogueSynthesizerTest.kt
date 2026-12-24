package com.castrolabs.kbplaybook.narration

import com.castrolabs.kbplaybook.engine.cache.WavWriter
import com.castrolabs.kbplaybook.engine.text.SpeechSpan
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** Sintetizadores falsos que escriben un tono constante distinto por voz (datos sintéticos). */
class DialogueSynthesizerTest {
    private class Tone(override val voiceKey: String, private val level: Float, private val rate: Int = 22_050) : SegmentSynthesizer {
        override val modelVersion = "m"
        val said = mutableListOf<String>()
        override suspend fun synthesize(text: String, target: File, trailingSilenceMs: Int): Result<Long> {
            said += text
            WavWriter.writeMono16(target, FloatArray(rate / 10 * text.length) { level }, rate, trailingSilenceMs)
            return Result.success(0)
        }
    }

    @Test
    fun uneLosTramosConLaVozDeCadaUno(): Unit = runBlocking {
        val narrator = Tone("n", 0.1f); val dialogue = Tone("d", 0.5f)
        val s = DialogueSynthesizer(narrator, dialogue)
        val out = Files.createTempFile("dlg", ".wav").toFile()
        s.synthesizeSpans(listOf(SpeechSpan("Hola", true), SpeechSpan("dijo", false)), out, 0).getOrThrow()
        // Tramo intermedio sin puntuación: coma de continuación (Fase 9.2), no el punto que agrega Supertonic.
        assertEquals(listOf("Hola,"), dialogue.said)
        assertEquals(listOf("dijo"), narrator.said)
        val (pcm, rate) = WavWriter.readMono16(out)
        assertEquals(22_050, rate)
        val gap = rate * DialogueSynthesizer.GAP_MS / 1000
        assertEquals(rate / 10 * 9 + gap, pcm.size) // el tono de prueba dura 0,1 s por carácter: "Hola," + "dijo"
        assertEquals(0.5f, pcm[10], 1e-3f)
        assertEquals(0.1f, pcm[pcm.size - 10], 1e-3f)
        assertTrue(out.parentFile!!.listFiles()!!.none { it.name.startsWith(out.name + ".part") })
    }

    @Test
    fun frecuenciasDistintasFallanConClaridad(): Unit = runBlocking {
        val s = DialogueSynthesizer(Tone("n", 0.1f, 22_050), Tone("d", 0.5f, 24_000))
        val r = s.synthesizeSpans(listOf(SpeechSpan("Hola", true), SpeechSpan("dijo", false)), Files.createTempFile("dlg", ".wav").toFile(), 0)
        assertTrue(r.isFailure)
    }

    @Test
    fun laVozDeDialogoEntraEnLaClave() {
        assertNotEquals(DialogueSynthesizer(Tone("n", 0f), Tone("d1", 0f)).modelVersion, DialogueSynthesizer(Tone("n", 0f), Tone("d2", 0f)).modelVersion)
    }
}
