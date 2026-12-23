package com.castrolabs.kbplaybook

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.castrolabs.kbplaybook.engine.cache.AudioSegmentCache
import com.castrolabs.kbplaybook.engine.cache.WavWriter
import com.castrolabs.kbplaybook.engine.text.NarrationPlanner
import com.castrolabs.kbplaybook.engine.text.RawChapter
import com.castrolabs.kbplaybook.engine.tts.SynthesisParams
import com.castrolabs.kbplaybook.narration.InferenceGovernor
import com.castrolabs.kbplaybook.narration.NarrationController
import com.castrolabs.kbplaybook.narration.PositionStore
import com.castrolabs.kbplaybook.narration.ProducerState
import com.castrolabs.kbplaybook.narration.SegmentSynthesizer
import com.castrolabs.kbplaybook.narration.SynthesisPolicy
import com.castrolabs.kbplaybook.narration.ThermalMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/**
 * Fase 9.1 (calentamiento): comportamiento del productor de audio con el reproductor real.
 * Usa un sintetizador de prueba que escribe 3 s de silencio por fragmento (datos sintéticos): lo que se prueba
 * es cuándo se pide inferencia, no la voz. La voz real se mide en NeuralNarrationTest.
 */
@RunWith(AndroidJUnit4::class)
class ThermalGovernorTest {
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext

    private class CountingSynth : SegmentSynthesizer {
        val calls = AtomicInteger()
        override val voiceKey = "prueba:silencio"
        override val modelVersion = "1"
        override suspend fun synthesize(text: String, target: File, trailingSilenceMs: Int): Result<Long> = runCatching {
            calls.incrementAndGet()
            delay(150) // tiempo de "síntesis"
            WavWriter.writeMono16(target, FloatArray(16_000 * 3), 16_000, trailingSilenceMs)
            3_000L
        }
    }

    private fun plan(n: Int) = NarrationPlanner().prepare(
        listOf(RawChapter("Prueba", (1..n).joinToString("\n\n") { "Frase sintética de prueba número $it, sin contenido real." })),
    ).flatMap { it.segments }

    @Test
    fun enPausaNoSeInfiereYConBuferLlenoSeDescansa(): Unit = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val root = File(ctx.cacheDir, "thermal-test").apply { deleteRecursively(); mkdirs() }
        val cache = AudioSegmentCache(File(root, "cache"), 50L * 1024 * 1024)
        val positions = PositionStore(ctx)
        val book = "test-termico-${System.nanoTime()}"
        val governor = InferenceGovernor(ThermalMonitor(ctx), { 4 }) { _, _ -> }
        val synth = CountingSynth()
        val segments = plan(40)
        val report = StringBuilder()
        try {
            val c = withContext(Dispatchers.Main) { NarrationController(ctx, scope, cache, positions, governor = governor) }
            withContext(Dispatchers.Main) {
                c.targetAheadMs = 15_000 // umbral alto 15 s, bajo 10 s
                c.start(book, "v1", segments, synth, SynthesisParams(), 0, 0)
            }
            // 1) Llena el búfer hasta el umbral alto y descansa (no sintetiza el libro entero).
            withTimeout(30_000) { governor.telemetry.first { it.state == ProducerState.BUFFER_FULL } }
            val filled = synth.calls.get()
            report.appendLine("lleno: sintesis=$filled umbral_alto=15000 audio_listo=${governor.telemetry.value.bufferedAheadMs}")
            assertTrue("con 3 s por fragmento y 15 s de umbral no debe preparar más de 7 fragmentos ($filled)", filled in 5..7)
            delay(2_000)
            assertEquals("descansando (búfer entre umbrales) no se sintetiza", filled, synth.calls.get())

            // 2) En pausa no se infiere nada, aunque el búfer baje.
            withContext(Dispatchers.Main) { c.pause() }
            withTimeout(10_000) { governor.telemetry.first { it.state == ProducerState.PAUSED || it.state == ProducerState.BUFFER_FULL } }
            val atPause = synth.calls.get()
            delay(6_000)
            report.appendLine("pausa: sintesis_antes=$atPause sintesis_despues_6s=${synth.calls.get()} estado=${governor.telemetry.value.state}")
            assertEquals("en pausa no debe haber inferencia", atPause, synth.calls.get())
            assertTrue("sin narración activa la preparación en segundo plano puede usar el motor", !governor.narrationActive.value)

            // 3) Al reanudar sigue preparando cuando el búfer baja del umbral bajo.
            withContext(Dispatchers.Main) { c.togglePlayPause() }
            assertTrue(withTimeout(5_000) { governor.narrationActive.first { it } })
            withTimeout(40_000) { while (synth.calls.get() <= atPause) delay(200) }
            report.appendLine("reanuda: sintesis=${synth.calls.get()} faltas_de_bufer=${c.state.value.underruns}")
            assertEquals("sin faltas de búfer", 0, c.state.value.underruns)
            withContext(Dispatchers.Main) { c.release() }
            assertTrue(!governor.narrationActive.value)
            report.appendLine("umbral_bajo=${SynthesisPolicy.lowWatermark(15_000)} nivel_termico=${governor.telemetry.value.level}")
        } finally {
            positions.clear(book)
            scope.cancel()
            root.deleteRecursively()
            Evidence.text("thermal_governor_report.txt", report.toString())
        }
    }

    /**
     * Fase 9.2: en una sesión larga la cola del reproductor no crece sin límite (antes guardaba todas las frases
     * escuchadas desde el inicio). Se narra a 3× con un umbral de retroceso corto para recorrer muchas frases rápido.
     */
    @Test
    fun colaDelReproductorAcotadaEnSesionLarga(): Unit = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val root = File(ctx.cacheDir, "queue-test").apply { deleteRecursively(); mkdirs() }
        val cache = AudioSegmentCache(File(root, "cache"), 200L * 1024 * 1024)
        val positions = PositionStore(ctx)
        val book = "test-cola-${System.nanoTime()}"
        val governor = InferenceGovernor(ThermalMonitor(ctx), { 2 }) { _, _ -> }
        val report = StringBuilder()
        try {
            val c = withContext(Dispatchers.Main) { NarrationController(ctx, scope, cache, positions, governor = governor) }
            withContext(Dispatchers.Main) {
                c.targetAheadMs = 15_000
                c.keepBehindMs = 15_000
                c.start(book, "v1", plan(80), CountingSynth(), SynthesisParams(), 0, 0)
                c.setPlaybackSpeed(3f)
            }
            var maxQueue = 0
            withTimeout(150_000) {
                while (c.state.value.currentIndex < 45) {
                    maxQueue = maxOf(maxQueue, withContext(Dispatchers.Main) { c.queuedItems })
                    delay(250)
                }
            }
            val idx = c.state.value.currentIndex
            report.appendLine("frase_actual=$idx cola_maxima=$maxQueue cola_ahora=${withContext(Dispatchers.Main) { c.queuedItems }} " +
                "faltas_de_bufer=${c.state.value.underruns} memoria_mb=${governor.telemetry.value.memoryMb}")
            // 15 s detrás = 5 frases (mínimo 3) + tanda de 10 + ~7 por delante.
            assertTrue("la cola debe quedar acotada (máximo $maxQueue con frase $idx)", maxQueue <= 26)
            // Retroceder dentro de lo conservado sigue funcionando.
            withContext(Dispatchers.Main) { c.seekBy(-6_000) }
            delay(500)
            val back = c.state.value.currentIndex
            report.appendLine("retroceso_6s: frase=$back")
            assertTrue("retroceder 6 s vuelve a una frase anterior ($back de $idx)", back < c.state.value.preparedUntil)
            withContext(Dispatchers.Main) { c.release() }
        } finally {
            positions.clear(book)
            scope.cancel()
            root.deleteRecursively()
            Evidence.text("cola_reproductor.txt", report.toString())
        }
    }
}
