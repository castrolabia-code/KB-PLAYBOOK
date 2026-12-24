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
        // El mismo sintetizador que usan el reproductor y el modo preparado (diccionario y KB Smart Pronunciation incluidos).
        val renderer = SegmentRenderer(graph.audioCache, graph.neuralSynth(voice), SynthesisParams(), 450, book)
        val segs = plan()
        segs.indices.forEach { assertTrue("segmento $it en caché", renderer.isCached(segs, it)) }
        Evidence.text("prepare_report.txt", "segmentos=$total bytes=$bytes estado=${info.state}\n")
        graph.pinBook(book, false)
        graph.audioCache.clearBook(book)
    }

    /**
     * Fase 9.1: Supertonic M1 con 1, 2 y 4 hilos, con y sin espera activa de ONNX Runtime. Mide RTF de pared y
     * segundos de CPU del proceso por segundo de audio (aproximación del consumo). Emulador de CI: no son
     * cifras de un teléfono; sirven para comparar configuraciones entre sí.
     */
    @Test
    fun c1_hilosYEsperaActivaDeSupertonic(): Unit = runBlocking {
        val stPack = VoiceCatalog.pack("supertonic-3-int8")!!
        installer.install(stPack)
        val v = VoiceCatalog.voice("supertonic-m1")!!
        val segs = plan().take(4)
        val runtimeDir = File(root, "onnx-runtime")
        val lines = mutableListOf("device=${Build.MANUFACTURER} ${Build.MODEL} api=${Build.VERSION.SDK_INT} abi=${Build.SUPPORTED_ABIS.first()} cores=${Runtime.getRuntime().availableProcessors()}")
        for (threads in listOf(1, 2, 4)) for (spinning in listOf(true, false)) {
            val engine = SherpaOnnxEngine(installer, threads, runtimeDir)
            engine.setRuntime(threads, spinning)
            assertEquals(spinning, engine.allowSpinning)
            var synth = 0L; var audio = 0L; var cpu = 0L; var load = 0L
            // Una pasada de calentamiento (carga del modelo) y dos medidas.
            for (pass in 0..2) segs.forEachIndexed { i, seg ->
                val f = engine.synthesizeToFile(v, SpeakRequest("th-$threads-$i", seg.text), SynthesisParams(), File(root, "th.wav"), 0).getOrThrow()
                assertTrue(WavWriter.durationMs(f) > 300)
                val st = engine.lastStats!!
                if (pass == 0) load += st.loadMs else { synth += st.synthesisMs; audio += st.audioMs; cpu += st.cpuMs }
            }
            engine.shutdown()
            lines += "threads=$threads spinning=$spinning rtf=%.3f cpu_por_seg_audio=%.3f carga_ms=$load audio_ms=$audio".format(synth.toDouble() / audio, cpu.toDouble() / audio)
        }
        Evidence.text("supertonic_threads.txt", lines.joinToString("\n") + "\n")
    }

    /**
     * Fase 9.1, KB Smart Pronunciation con audio real de Supertonic M1: los once ejemplos del pedido pasan por la
     * cadena de la app (diccionario → normalizador → motor). Se guarda el audio para escucharlo y el texto enviado.
     */
    @Test
    fun c2_pronunciacionDeNumerosConSupertonicM1(): Unit = runBlocking {
        val graph = (ctx.applicationContext as KbApp).graph
        val stPack = VoiceCatalog.pack("supertonic-3-int8")!!
        installer.install(stPack)
        val m1 = VoiceCatalog.voice("supertonic-m1")!!
        val examples = listOf(
            "1526.", "Año 1810.", "1.500.000.", "3,14.", "25%.", "Siglo XIX.", "Felipe II.", "25/05/1810.", "120 km/h.", "5 mg.", "Dr. Pérez.",
        )
        val normalizer = com.castrolabs.kbplaybook.engine.text.SpeechNormalizer(graph.normalizerSettings.options.value)
        val plan = NarrationPlanner().prepare(listOf(RawChapter("Números", examples.joinToString("\n\n")))).flatMap { it.segments }
        val cache = AudioSegmentCache(File(root, "kn-cache"), 50L * 1024 * 1024)
        val renderer = SegmentRenderer(cache, graph.neuralSynth(m1), SynthesisParams(), 300, "test-numeros")
        val raw = SegmentRenderer(cache, NeuralSynthesizer(graph.neural, m1), SynthesisParams(), 300, "test-numeros")
        val lines = mutableListOf<String>()
        val all = ArrayList<FloatArray>(); var rate = 0
        plan.indices.forEach { i ->
            val r = renderer.render(plan, i).getOrThrow()
            assertTrue("audio del ejemplo $i", r.durationMs > 300)
            val (pcm, sr) = WavWriter.readMono16(r.file); rate = sr; all += pcm
            val spoken = normalizer.normalize(plan[i].text).text
            lines += "\"${plan[i].text}\" -> \"$spoken\" ms=${r.durationMs}"
            // La clave de caché cambia (versión del normalizador) solo si cambia lo que se dice.
            assertTrue("clave distinta para ${plan[i].text}", renderer.keyFor(plan, i) != raw.keyFor(plan, i))
        }
        val plainPlan = NarrationPlanner().prepare(listOf(RawChapter("Sin números", "La tarde caía sobre la ciudad."))).flatMap { it.segments }
        assertEquals("sin números la clave no cambia (el audio ya preparado sigue valiendo)", raw.keyFor(plainPlan, 0), renderer.keyFor(plainPlan, 0))
        val joined = FloatArray(all.sumOf { it.size }); var o = 0; for (p in all) { p.copyInto(joined, o); o += p.size }
        val out = File(root, "numeros.wav"); WavWriter.writeMono16(out, joined, rate)
        androidx.test.services.storage.TestStorage().openOutputFile("pronunciacion_supertonic_m1.wav").use { w -> out.inputStream().use { it.copyTo(w) } }
        Evidence.text("pronunciation_supertonic_m1.txt", "voz=supertonic-m1 normalizador=${com.castrolabs.kbplaybook.engine.text.SpeechNormalizer.VERSION}\n" + lines.joinToString("\n") + "\n")
    }

    /**
     * Fase 9.2: el propietario oyó "mil quinientos cuarenta … cinco" con M1. Se mide el silencio interno más largo
     * con el texto tal cual ("cuarenta y cinco") y con la grafía simple que ahora recibe Supertonic ("cuarentaicinco").
     */
    @Test
    fun c3_pausaEnAniosCompuestosConSupertonicM1(): Unit = runBlocking {
        val stPack = VoiceCatalog.pack("supertonic-3-int8")!!
        installer.install(stPack)
        val m1 = VoiceCatalog.voice("supertonic-m1")!!
        val engine = SherpaOnnxEngine(installer)
        assertTrue(engine.selectVoice(with(SherpaOnnxEngine) { m1.toDescriptor() }))
        val sentences = listOf(
            "Nació en mil quinientos cuarenta y cinco.",
            "Murió en mil quinientos setenta y dos a los treinta y siete años.",
            "En mil novecientos ochenta y tres volvió la democracia.",
        )
        val lines = mutableListOf<String>()
        val parts = mutableMapOf<Boolean, ArrayList<FloatArray>>()
        var rate = 0
        var oldMax = 0L; var newMax = 0L
        for (join in listOf(false, true)) {
            engine.joinCompoundTens = join
            sentences.forEachIndexed { i, text ->
                val f = engine.synthesizeToFile(SpeakRequest("st-y-$join-$i", text), SynthesisParams(), File(root, "anio-$join-$i.wav")).getOrThrow()
                val (pcm, sr) = WavWriter.readMono16(f); rate = sr
                parts.getOrPut(join) { ArrayList() } += pcm
                parts.getValue(join) += FloatArray(sr / 2)
                val pause = longestInnerSilenceMs(pcm, sr)
                if (join) newMax = maxOf(newMax, pause) else oldMax = maxOf(oldMax, pause)
                lines += "forma=${if (join) "simple" else "con_y"} pausa_interna_max_ms=$pause audio_ms=${pcm.size * 1000L / sr} \"${if (join) com.castrolabs.kbplaybook.engine.tts.neural.SupertonicText.prepare(text, "es") else text}\""
            }
        }
        engine.shutdown()
        for ((join, list) in parts) {
            val all = FloatArray(list.sumOf { it.size }); var o = 0; for (p in list) { p.copyInto(all, o); o += p.size }
            val out = File(root, "anios-$join.wav"); WavWriter.writeMono16(out, all, rate)
            val name = if (join) "anios_supertonic_m1_sin_pausa.wav" else "anios_supertonic_m1_antes.wav"
            androidx.test.services.storage.TestStorage().openOutputFile(name).use { w -> out.inputStream().use { it.copyTo(w) } }
        }
        Evidence.text("anios_supertonic_m1.txt", "voz=supertonic-m1 pausa_max_con_y=$oldMax pausa_max_simple=$newMax\n" + lines.joinToString("\n") + "\n")
        // Medición, no umbral: Supertonic varía unas decenas de ms entre corridas (difusión). Se informa y se juzga de oído.
        assertTrue("hay audio con ambas formas", parts.size == 2 && parts.values.all { it.isNotEmpty() })
    }

    /**
     * Fase 9.2: pausas donde no hay signos. sherpa-onnx corta a los 300 caracteres en un espacio y mete 0,3 s de silencio
     * (más un punto). Oración sintética de más de 300 caracteres sin comas, con el límite por defecto y con el de la app.
     */
    @Test
    fun c4_oracionLargaSinPausaInventadaConSupertonicM1(): Unit = runBlocking {
        val stPack = VoiceCatalog.pack("supertonic-3-int8")!!
        installer.install(stPack)
        val m1 = VoiceCatalog.voice("supertonic-m1")!!
        val engine = SherpaOnnxEngine(installer)
        assertTrue(engine.selectVoice(with(SherpaOnnxEngine) { m1.toDescriptor() }))
        val text = "Cuando el tren salió de la estación todavía era de noche y los pasajeros que viajaban hacia el sur " +
            "miraban por la ventanilla los campos oscuros que se extendían hasta el horizonte mientras el guarda recorría " +
            "los vagones pidiendo los boletos con una linterna pequeña que apenas alcanzaba para leer los números impresos " +
            "en el papel arrugado que cada uno sacaba del bolsillo del abrigo."
        assertTrue("la oración de prueba supera los 300 caracteres", text.length > 300)
        val lines = mutableListOf("caracteres=${text.length}")
        val out = mutableMapOf<String, Long>()
        val maxLen = com.castrolabs.kbplaybook.engine.tts.neural.SupertonicText.MAX_LEN
        for ((label, cfg) in listOf("sherpa_300" to (null to false), "max_len_$maxLen" to (maxLen to false), "app" to (maxLen to true))) {
            engine.supertonicMaxLen = cfg.first
            engine.shapePauses = cfg.second
            val f = engine.synthesizeToFile(SpeakRequest("st-largo-$label", text), SynthesisParams(), File(root, "largo-$label.wav")).getOrThrow()
            val (pcm, sr) = WavWriter.readMono16(f)
            val pause = longestInnerSilenceMs(pcm, sr)
            out[label] = pause
            lines += "limite=$label pausa_interna_max_ms=$pause audio_ms=${pcm.size * 1000L / sr}"
            androidx.test.services.storage.TestStorage().openOutputFile("oracion_larga_m1_$label.wav").use { w -> f.inputStream().use { it.copyTo(w) } }
        }
        Evidence.text("oracion_larga_supertonic_m1.txt", lines.joinToString("\n") + "\n")
        // Sin signos en el texto, la app no debe dejar pausas de 0,25 s o más (antes: 1,35 s del corte y 0,3–0,4 s del modelo).
        assertTrue("con la app no debe quedar un silencio de 0,25 s (${out})", out.getValue("app") < 250)
        // Una oración con comas conserva sus pausas de coma.
        engine.supertonicMaxLen = maxLen; engine.shapePauses = true
        val comma = "Llegó a la casa, abrió la puerta y, sin decir una palabra, se sentó junto a la ventana."
        val fc = engine.synthesizeToFile(SpeakRequest("st-comas", comma), SynthesisParams(), File(root, "comas.wav")).getOrThrow()
        val (pc, src) = WavWriter.readMono16(fc)
        Evidence.text("oracion_comas_supertonic_m1.txt", "texto=$comma\npausa_interna_max_ms=${longestInnerSilenceMs(pc, src)}\n")
        androidx.test.services.storage.TestStorage().openOutputFile("oracion_comas_m1_app.wav").use { w -> fc.inputStream().use { it.copyTo(w) } }
        engine.shutdown()
    }

    /** Silencio más largo entre el primer y el último sonido (ventanas de 10 ms con amplitud máxima < 0,02). */
    private fun longestInnerSilenceMs(pcm: FloatArray, sr: Int): Long {
        val win = sr / 100
        val loud = (0 until pcm.size / win).map { w -> (w * win until (w + 1) * win).maxOf { kotlin.math.abs(pcm[it]) } >= 0.02f }
        val first = loud.indexOfFirst { it }; val last = loud.indexOfLast { it }
        if (first < 0) return 0
        var best = 0; var run = 0
        for (k in first..last) { if (loud[k]) run = 0 else { run++; best = maxOf(best, run) } }
        return best * 10L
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
        // Supertonic queda instalado para la prueba de la voz de diálogos (ca_), que lo desinstala.
    }

    /** Narrador Supertonic F1 y diálogos M1 con el sintetizador de la app (D-031). Texto sintético. */
    @Test
    fun ca_vozDeDialogosConSupertonic(): Unit = runBlocking {
        val graph = (ctx.applicationContext as KbApp).graph
        val stPack = VoiceCatalog.pack("supertonic-3-int8")!!
        installer.install(stPack)
        val narrator = VoiceCatalog.voice("supertonic-f1")!!
        val before = graph.voiceSettings.dialogueVoiceId
        try {
            graph.voiceSettings.dialogueVoiceId = "supertonic-m1"
            val synth = graph.neuralSynth(narrator)
            assertTrue("se arma el sintetizador de diálogos", synth is com.castrolabs.kbplaybook.narration.DialogueSynthesizer)
            val text = "—¿Seguimos leyendo esta noche? —preguntó Ana, cerrando la ventana—. Todavía faltan doce páginas.\n\nLa lluvia golpeaba los vidrios."
            val plan = NarrationPlanner().prepare(listOf(RawChapter("Diálogo", text))).flatMap { it.segments }
            val cache = AudioSegmentCache(File(root, "dlg-cache"), 50L * 1024 * 1024)
            val renderer = SegmentRenderer(cache, synth, SynthesisParams(), 300, "test-dialogo")
            val lines = mutableListOf<String>()
            val all = ArrayList<FloatArray>(); var rate = 0
            plan.indices.forEach { i ->
                val spans = com.castrolabs.kbplaybook.engine.text.DialogueSplitter.spansFor(plan, i)
                val r = renderer.render(plan, i).getOrThrow()
                assertTrue("audio del segmento $i", r.durationMs > 300)
                val (pcm, sr) = WavWriter.readMono16(r.file); rate = sr; all += pcm
                lines += "seg=$i ms=${r.durationMs} tramos=" + spans.joinToString(" | ") { (if (it.dialogue) "D:" else "N:") + it.text }
            }
            // La clave de caché incluye la voz de diálogos: sin ella sería otra entrada.
            val plain = SegmentRenderer(cache, graph.pronounce(com.castrolabs.kbplaybook.narration.NeuralSynthesizer(graph.neural, narrator)), SynthesisParams(), 300, "test-dialogo")
            assertTrue(plain.keyFor(plan, 0) != renderer.keyFor(plan, 0))
            val joined = FloatArray(all.sumOf { it.size }); var o = 0; for (p in all) { p.copyInto(joined, o); o += p.size }
            val out = File(root, "dialogo.wav"); WavWriter.writeMono16(out, joined, rate)
            androidx.test.services.storage.TestStorage().openOutputFile("dialogo_supertonic.wav").use { w -> out.inputStream().use { it.copyTo(w) } }
            Evidence.text("dialogue_report.txt", "narrador=supertonic-f1 dialogos=supertonic-m1\n" + lines.joinToString("\n") + "\n")
            assertTrue("hay tramos de diálogo y de narración", lines.any { "D:" in it } && lines.any { "N:" in it })
        } finally {
            graph.voiceSettings.dialogueVoiceId = before
            installer.uninstall(stPack)
        }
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
