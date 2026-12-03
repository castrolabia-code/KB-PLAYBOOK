package com.castrolabs.kbplaybook

import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.services.storage.TestStorage
import com.castrolabs.kbplaybook.engine.cache.WavWriter
import com.castrolabs.kbplaybook.engine.tts.SpeakRequest
import com.castrolabs.kbplaybook.engine.tts.SynthesisParams
import com.castrolabs.kbplaybook.engine.tts.neural.SherpaOnnxEngine
import com.castrolabs.kbplaybook.engine.voicepack.NeuralVoice
import com.castrolabs.kbplaybook.engine.voicepack.VoiceCatalog
import com.castrolabs.kbplaybook.engine.voicepack.VoiceGender
import com.castrolabs.kbplaybook.myvoice.MyVoiceStore
import com.castrolabs.kbplaybook.myvoice.PackArchive
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * KB My Voice de punta a punta en Android: instala el paquete real del modelo (verificado por SHA-256 con el
 * instalador de la app) y narra con una referencia **sintética** de 10 s (señal armónica con sílabas), nunca una voz
 * real. Mide el RTF del motor en el emulador.
 *
 * Necesita el paquete en el dispositivo (`adb push` a la ruta del argumento `myvoicePack`): lo hace el workflow
 * `myvoice-device`. En la CI general no hay paquete y la prueba queda **omitida** (assume), no aprobada.
 */
@RunWith(AndroidJUnit4::class)
class MyVoiceSynthesisTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val graph get() = (ctx.applicationContext as KbApp).graph

    private fun syntheticReference(file: File) {
        val sr = MyVoiceStore.SAMPLE_RATE
        val s = FloatArray(sr * MyVoiceStore.REFERENCE_SECONDS) { i ->
            val t = i.toDouble() / sr
            val f0 = 140 + 25 * sin(2 * PI * 0.7 * t)                  // entonación lenta
            val syll = ((sin(2 * PI * 4.0 * t) + 1) / 2).let { it * it } // ~4 sílabas por segundo
            val pause = if ((t % 2.5) > 2.2) 0.0 else 1.0
            var v = 0.0
            for (h in 1..8) v += sin(2 * PI * f0 * h * t) / h
            (0.25 * v * syll * pause).toFloat()
        }
        WavWriter.writeMono16(file, s, sr)
    }

    @Test
    fun instalaElModeloYNarraConUnaReferencia(): Unit = runBlocking {
        val path = InstrumentationRegistry.getArguments().getString("myvoicePack")
        assumeTrue("sin paquete del modelo en el dispositivo (solo en el workflow myvoice-device)", path != null)
        val pack = VoiceCatalog.pack(MyVoiceStore.PACK_ID)!!
        val installer = graph.voiceInstaller
        val tmp = File(ctx.cacheDir, "myvoice-pack-test.tar.bz2")
        // La app no puede leer /data/local/tmp: se copia con el shell de la instrumentación.
        val pfd = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("cat $path")
        val t0 = System.nanoTime()
        ParcelFileDescriptor.AutoCloseInputStream(pfd).use { PackArchive.extract(it, tmp, pack.sizeBytes + 1) }
        installer.installFromArchive(pack, tmp)
        tmp.delete()
        val installSecs = (System.nanoTime() - t0) / 1e9
        assertTrue(installer.isInstalled(pack))

        val root = File(ctx.filesDir, "test-myvoice").apply { deleteRecursively(); mkdirs() }
        val ref = File(root, "reference.wav").also(::syntheticReference)
        val voice = NeuralVoice(
            id = "myvoice-test", packId = pack.id, displayName = "Prueba", languageTag = "es", accentLabel = "Sintética",
            gender = VoiceGender.UNSPECIFIED, referenceAudio = ref.absolutePath, referenceFingerprint = "sintetica",
        )
        val engine = SherpaOnnxEngine(installer)
        val texts = listOf(
            "Había una vez una biblioteca que podía leer en voz alta.",
            "El niño comió ñoquis con su abuela en Córdoba, y después durmió la siesta.",
            "¿Seguimos mañana? Todavía faltan doce páginas del capítulo.",
        )
        val lines = mutableListOf<String>()
        var synth = 0L; var audio = 0L
        val storage = TestStorage()
        texts.forEachIndexed { i, text ->
            val out = File(root, "$i.wav")
            engine.synthesizeToFile(voice, SpeakRequest("mv-$i", text), SynthesisParams(), out, trailingSilenceMs = 0).getOrThrow()
            val st = engine.lastStats!!
            val (pcm, sr) = WavWriter.readMono16(out)
            val rms = sqrt(pcm.fold(0.0) { a, x -> a + x * x } / pcm.size.coerceAtLeast(1))
            assertTrue("audio demasiado corto en $i", pcm.size > sr)
            assertTrue("audio en silencio en $i (rms $rms)", rms > 1e-3)
            if (i > 0) { synth += st.synthesisMs; audio += st.audioMs } // el primero incluye cargar el modelo y la referencia
            lines += "seg=$i chars=${text.length} synth_ms=${st.synthesisMs} audio_ms=${st.audioMs} rtf=%.3f rms=%.4f".format(st.rtf, rms)
            storage.openOutputFile("myvoice_$i.wav").use { o -> out.inputStream().use { it.copyTo(o) } }
        }
        engine.shutdown()
        val rtf = synth.toDouble() / audio
        Evidence.text(
            "myvoice_synthesis.txt",
            "device=${Build.MANUFACTURER} ${Build.MODEL} api=${Build.VERSION.SDK_INT} abi=${Build.SUPPORTED_ABIS.first()} " +
                "cores=${Runtime.getRuntime().availableProcessors()} threads=${SherpaOnnxEngine.defaultThreads()}\n" +
                "pack=${pack.id} sha256=${pack.sha256} install_seconds=%.1f\n".format(installSecs) +
                "referencia=sintética 10 s\n" + lines.joinToString("\n") + "\nrtf_sin_primer_segmento=%.3f\n".format(rtf),
        )
        root.deleteRecursively()
        installer.uninstall(pack)
    }
}
