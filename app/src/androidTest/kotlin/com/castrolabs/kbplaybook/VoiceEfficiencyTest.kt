package com.castrolabs.kbplaybook

import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.castrolabs.kbplaybook.engine.voicepack.VoiceCatalog
import com.castrolabs.kbplaybook.narration.BenchState
import com.castrolabs.kbplaybook.narration.SYSTEM_VOICE_ID
import com.castrolabs.kbplaybook.narration.VoiceEfficiency
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Fase 9.1: comparación de eficiencia con la prueba local real de Voice Lab ([com.castrolabs.kbplaybook.narration.VoiceBenchmark])
 * sobre Piper Claude, Piper Ald, Piper Miro, Supertonic M1, Daniela, Kokoro y el motor de Android. Emulador de CI: las
 * cifras sirven para comparar voces entre sí, no son las de un teléfono.
 */
@RunWith(AndroidJUnit4::class)
class VoiceEfficiencyTest {
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun comparaLasVocesConLaPruebaLocal(): Unit = runBlocking {
        val graph = (ctx.applicationContext as KbApp).graph
        val ids = listOf("claude", "ald", "miro", "supertonic-m1", "daniela", "kokoro-dora")
        val packs = ids.mapNotNull { VoiceCatalog.voice(it)?.let { v -> VoiceCatalog.pack(v.packId) } }.distinct()
        val installedBefore = packs.filter { graph.voiceInstaller.isInstalled(it) }.toSet()
        val lines = mutableListOf("device=${Build.MANUFACTURER} ${Build.MODEL} api=${Build.VERSION.SDK_INT} abi=${Build.SUPPORTED_ABIS.first()} cores=${Runtime.getRuntime().availableProcessors()}")
        try {
            packs.forEach { graph.voiceInstaller.install(it) }
            graph.voiceBench.clear()
            val done = graph.benchmark.run(ids, graph.voiceBench, includeSystem = true)
            val results = graph.voiceBench.results.value
            lines += "medidas=${done.measured} detenida_por_temperatura=${done.stoppedByHeat}"
            (ids + SYSTEM_VOICE_ID).forEach { id ->
                val m = results[id]
                lines += if (m == null) "voz=$id sin_medicion" else
                    "voz=$id rtf=%.3f cpu_por_seg_audio=%s memoria_mb=%s modelo_mb=%s carga_ms=%s hilos=%s termico=%s->%s categoria=%s inmediata=%s".format(
                        m.rtf, m.cpuPerAudio?.let { "%.3f".format(it) } ?: "no_medible", m.memoryMb ?: "-", m.sizeMb ?: "-", m.loadMs ?: "-",
                        m.threads ?: "-", m.thermalStart, m.thermalEnd, VoiceEfficiency.categorize(m, null), VoiceEfficiency.immediateOk(m),
                    )
            }
            assertTrue("la prueba no debe cancelarse sola", done is BenchState.Done && !done.cancelled)
            ids.forEach { assertTrue("voz $it medida", results[it] != null || done.stoppedByHeat) }
        } finally {
            Evidence.text("voice_efficiency.txt", lines.joinToString("\n") + "\n")
            packs.filter { it !in installedBefore }.forEach { graph.voiceInstaller.uninstall(it) }
            graph.voiceBench.clear()
        }
    }
}
