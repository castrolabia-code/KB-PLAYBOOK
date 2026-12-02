package com.castrolabs.kbplaybook

import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.castrolabs.kbplaybook.engine.cache.AudioSegmentCache
import com.castrolabs.kbplaybook.engine.cache.WavWriter
import com.castrolabs.kbplaybook.engine.text.NarrationPlanner
import com.castrolabs.kbplaybook.engine.text.RawChapter
import com.castrolabs.kbplaybook.engine.tts.SpeakRequest
import com.castrolabs.kbplaybook.engine.tts.SynthesisParams
import com.castrolabs.kbplaybook.engine.tts.neural.SherpaOnnxEngine
import com.castrolabs.kbplaybook.engine.voicepack.VoiceCatalog
import com.castrolabs.kbplaybook.engine.voicepack.VoicePackInstaller
import com.castrolabs.kbplaybook.narration.NarrationController
import com.castrolabs.kbplaybook.narration.NeuralSynthesizer
import com.castrolabs.kbplaybook.narration.PositionStore
import com.castrolabs.kbplaybook.narration.PrepareBookWorker
import com.castrolabs.kbplaybook.narration.SegmentRenderer
import androidx.work.WorkInfo
import androidx.work.WorkManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.flow.first
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.io.File

/**
 * Fase 1 en emulador: descarga e instala una voz real con el instalador de la app, mide el factor de
 * tiempo real (RTF), narra un texto completo con caché y verifica la retoma de posición.
 */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class NeuralNarrationTest {

    companion object {
        private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
        private val pack = VoiceCatalog.pack("piper-es_MX-claude-high")!!
        private val voice = VoiceCatalog.voice("claude")!!
        private lateinit var installer: VoicePackInstaller
        private lateinit var root: File

        private val TEXT = """
            Capítulo de prueba sintético. La tarde caía lentamente sobre la ciudad, y las luces de los cafés se encendían una a una.
            —¿Vamos a seguir leyendo? —preguntó Ana, mientras cerraba la ventana. Bueno, sí. Todavía faltan doce páginas.

            El segundo párrafo comprueba la pausa entre párrafos. El Sr. Gómez llegó a la pág. 12 del informe y sonrió.
            Afuera, la lluvia empezaba a golpear los vidrios con un ritmo tranquilo.
        """.trimIndent()

        @BeforeClass @JvmStatic
        fun instalarVoz() {
            root = File(ctx.filesDir, "test-neural").apply { deleteRecursively(); mkdirs() }
            // Se usa el instalador real de la app: el worker del modo preparado lo necesita.
            installer = (ctx.applicationContext as KbApp).graph.voiceInstaller
            val t0 = System.nanoTime()
            installer.install(pack)
            val secs = (System.nanoTime() - t0) / 1e9
            Evidence.text("voice_install.txt", "pack=${pack.id}\nsha256=${pack.sha256}\ninstall_seconds=%.1f\n".format(secs))
        }

        @AfterClass @JvmStatic
        fun limpiar() {
            root.deleteRecursively()
            installer.uninstall(pack)
        }
    }

    private fun plan() = NarrationPlanner().prepare(listOf(RawChapter("Prueba", TEXT))).flatMap { it.segments }

    @Test
    fun a_midoRtfDeLaVozNeuronal(): Unit = runBlocking {
        val engine = SherpaOnnxEngine(installer)
        assertTrue(engine.selectVoice(with(SherpaOnnxEngine) { voice.toDescriptor() }))
        val out = File(root, "rtf").apply { mkdirs() }
        val lines = mutableListOf<String>()
        var synthTotal = 0L; var audioTotal = 0L
        plan().forEachIndexed { i, seg ->
            val f = engine.synthesizeToFile(SpeakRequest("rtf-$i", seg.text), SynthesisParams(), File(out, "$i.wav")).getOrThrow()
            val st = engine.lastStats!!
            assertTrue("audio vacío en segmento $i", WavWriter.durationMs(f) > 300)
            if (i > 0) { synthTotal += st.synthesisMs; audioTotal += st.audioMs } // el primero incluye la carga del modelo
            lines += "seg=$i chars=${seg.text.length} synth_ms=${st.synthesisMs} audio_ms=${st.audioMs} rtf=%.3f".format(st.rtf)
        }
        engine.shutdown()
        val rtf = synthTotal.toDouble() / audioTotal
        Evidence.text(
            "rtf_report.txt",
            "device=${Build.MANUFACTURER} ${Build.MODEL} api=${Build.VERSION.SDK_INT} abi=${Build.SUPPORTED_ABIS.first()} " +
                "cores=${Runtime.getRuntime().availableProcessors()} threads=${SherpaOnnxEngine.defaultThreads()}\n" +
                "voice=${voice.id} pack=${pack.id}\n" + lines.joinToString("\n") + "\nrtf_sin_primer_segmento=%.3f\n".format(rtf),
        )
        assertTrue("RTF medido $rtf: el emulador de CI no alcanza ni 1/3 del tiempo real", rtf < 3.0)
    }

    @Test
    fun d_modoPreparadoGeneraTodoEnSegundoPlano(): Unit = runBlocking {
        val graph = (ctx.applicationContext as KbApp).graph
        val book = "test-preparado-${System.nanoTime()}"
        val wm = WorkManager.getInstance(ctx)
        PrepareBookWorker.enqueue(ctx, book, voice.id, TEXT, 450)
        val info = withTimeout(240_000) {
            wm.getWorkInfosForUniqueWorkFlow(PrepareBookWorker.uniqueName(book)).first { l -> l.firstOrNull()?.state?.isFinished == true }.first()
        }
        assertEquals(WorkInfo.State.SUCCEEDED, info.state)
        val total = info.outputData.getInt(PrepareBookWorker.KEY_TOTAL, -1)
        assertEquals(plan().size, total)
        assertTrue("libro fijado", book in graph.audioCache.pinnedBooks)
        val bytes = graph.audioCache.bookSizeBytes(book)
        assertTrue("audio preparado en caché", bytes > 0)
        // Todos los segmentos deben estar en caché con las mismas claves que usa el reproductor.
        val renderer = SegmentRenderer(graph.audioCache, NeuralSynthesizer(graph.neural, voice), SynthesisParams(), 450, book)
        val segs = plan()
        segs.indices.forEach { assertTrue("segmento $it en caché", renderer.isCached(segs, it)) }
        Evidence.text("prepare_report.txt", "segmentos=$total bytes=$bytes estado=${info.state}\n")
        graph.pinBook(book, false)
        graph.audioCache.clearBook(book)
    }

    @Test
    fun c_midoRtfDeSupertonic(): Unit = runBlocking {
        val stPack = VoiceCatalog.pack("supertonic-3-int8")!!
        installer.install(stPack)
        val lines = mutableListOf<String>()
        for (id in listOf("supertonic-f1", "supertonic-m1")) {
            val v = VoiceCatalog.voice(id)!!
            val engine = SherpaOnnxEngine(installer)
            assertTrue(engine.selectVoice(with(SherpaOnnxEngine) { v.toDescriptor() }))
            var synth = 0L; var audio = 0L
            plan().take(4).forEachIndexed { i, seg ->
                val f = engine.synthesizeToFile(SpeakRequest("st-$id-$i", seg.text), SynthesisParams(), File(root, "st-$id-$i.wav")).getOrThrow()
                assertTrue(WavWriter.durationMs(f) > 300)
                val st = engine.lastStats!!
                if (i > 0) { synth += st.synthesisMs; audio += st.audioMs }
            }
            engine.shutdown()
            lines += "voice=$id rtf_sin_primer_segmento=%.3f".format(synth.toDouble() / audio)
        }
        Evidence.text("rtf_supertonic.txt", "api=${Build.VERSION.SDK_INT} threads=${SherpaOnnxEngine.defaultThreads()}\n" + lines.joinToString("\n"))
        installer.uninstall(stPack)
    }

    @Test
    fun b_narraTextoCompletoYRetomaDondeQuedo(): Unit = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val cache = AudioSegmentCache(File(root, "cache"), 200L * 1024 * 1024)
        val positions = PositionStore(ctx)
        val book = "test-libro-${System.nanoTime()}"
        val engine = SherpaOnnxEngine(installer)
        engine.selectVoice(with(SherpaOnnxEngine) { voice.toDescriptor() })
        val segments = plan()
        val report = StringBuilder()
        try {
            // 1) Narración completa: debe terminar sin error.
            val c1 = withContext(Dispatchers.Main) { NarrationController(ctx, scope, cache, positions) }
            withContext(Dispatchers.Main) {
                c1.setPlaybackSpeed(2.0f)
                c1.start(book, "v1", segments, NeuralSynthesizer(engine, voice), SynthesisParams(), 450, 0)
            }
            val t0 = System.nanoTime()
            val end = withTimeout(180_000) { c1.state.first { it.finished || it.error != null } }
            val secs = (System.nanoTime() - t0) / 1e9
            assertNull("error de narración: ${end.error}", end.error)
            assertTrue(end.finished)
            report.appendLine("narracion_completa segmentos=${segments.size} segundos=%.1f velocidad=2.0 rtf_medio=%.3f faltas_de_bufer=%d"
                .format(secs, end.averageRtf ?: -1.0, end.underruns))
            withContext(Dispatchers.Main) { c1.release() }
            val cached = cache.sizeBytes()
            assertTrue("la caché debe contener el audio", cached > 0)
            report.appendLine("cache_bytes=$cached")

            // 2) Smart Resume: interrumpir en la frase 3 y retomar.
            positions.clear(book)
            val c2 = withContext(Dispatchers.Main) { NarrationController(ctx, scope, cache, positions) }
            withContext(Dispatchers.Main) { c2.start(book, "v1", segments, NeuralSynthesizer(engine, voice), SynthesisParams(), 450, 0) }
            withTimeout(60_000) { c2.state.first { it.currentIndex >= 2 && it.playing } }
            val stoppedAt = withContext(Dispatchers.Main) { c2.currentPosition()!!.also { c2.release() } }
            val c3 = withContext(Dispatchers.Main) { NarrationController(ctx, scope, cache, positions) }
            withContext(Dispatchers.Main) { c3.start(book, "v1", segments, NeuralSynthesizer(engine, voice), SynthesisParams(), 450, 0) }
            withTimeout(30_000) { c3.state.first { it.playing } }
            val resumedAt = withContext(Dispatchers.Main) { c3.currentPosition()!!.also { c3.release() } }
            report.appendLine("retoma detenido_en=$stoppedAt retomado_en=$resumedAt")
            assertEquals("debe retomar en la misma frase", stoppedAt.copy(charOffset = 0), resumedAt.copy(charOffset = 0))

            // 3) Texto modificado (otra versión): no se usa la posición vieja.
            val c4 = withContext(Dispatchers.Main) { NarrationController(ctx, scope, cache, positions) }
            withContext(Dispatchers.Main) { c4.start(book, "v2", segments, NeuralSynthesizer(engine, voice), SynthesisParams(), 450, 0) }
            withTimeout(30_000) { c4.state.first { it.playing } }
            val v2At = withContext(Dispatchers.Main) { c4.currentPosition()!!.also { c4.release() } }
            assertEquals(0, v2At.segmentIndex)
            report.appendLine("version_nueva_empieza_en=$v2At")
        } finally {
            engine.shutdown()
            positions.clear(book)
            scope.cancel()
            Evidence.text("narration_report.txt", report.toString())
        }
    }
}
