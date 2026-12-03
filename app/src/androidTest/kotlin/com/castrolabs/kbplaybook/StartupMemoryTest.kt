package com.castrolabs.kbplaybook

import android.os.Debug
import android.os.SystemClock
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Fase 9: apertura de la pantalla principal y memoria real del proceso, medidas en el emulador.
 * Son valores del emulador de CI (no de un teléfono); sirven para detectar regresiones entre versiones.
 */
@RunWith(AndroidJUnit4::class)
class StartupMemoryTest {
    @get:Rule
    val compose = createEmptyComposeRule()
    private val instr = InstrumentationRegistry.getInstrumentation()

    private fun pssKb(): Int = Debug.MemoryInfo().also { Debug.getMemoryInfo(it) }.totalPss

    private fun shell(cmd: String): String =
        instr.uiAutomation.executeShellCommand(cmd).let { fd ->
            android.os.ParcelFileDescriptor.AutoCloseInputStream(fd).bufferedReader().use { it.readText() }
        }

    @Test
    fun aperturaYMemoria() {
        shell("logcat -c")
        val times = mutableListOf<Long>()
        repeat(3) {
            val t0 = SystemClock.elapsedRealtime()
            ActivityScenario.launch(MainActivity::class.java).use {
                compose.waitUntil(20_000) { compose.onAllNodesWithText("KB PLAYBOOK").fetchSemanticsNodes().isNotEmpty() }
                times += SystemClock.elapsedRealtime() - t0
            }
        }
        // Lo que informa el propio sistema al mostrar la Activity ("Displayed ... +NNNms").
        val displayed = shell("logcat -d -s ActivityTaskManager:I ActivityManager:I")
            .lines().filter { "Displayed" in it && "kbplaybook" in it }.map { it.substringAfter("Displayed ").trim() }

        // Memoria: en Inicio y tras recorrer las cuatro secciones.
        var pssHome = 0; var pssAll = 0
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil(20_000) { compose.onAllNodesWithText("KB PLAYBOOK").fetchSemanticsNodes().isNotEmpty() }
            SystemClock.sleep(1500)
            Runtime.getRuntime().gc(); SystemClock.sleep(300)
            pssHome = pssKb()
            val es = compose.onAllNodesWithText("Biblioteca").fetchSemanticsNodes().isNotEmpty()
            listOf(if (es) "Biblioteca" else "Library", "Voice Lab", if (es) "Ajustes" else "Settings").forEach { tab ->
                compose.onAllNodesWithText(tab).onFirst().performClick()
                compose.waitForIdle(); SystemClock.sleep(800)
            }
            Runtime.getRuntime().gc(); SystemClock.sleep(300)
            pssAll = pssKb()
        }
        val report = buildString {
            appendLine("api=${android.os.Build.VERSION.SDK_INT}")
            appendLine("apertura_hasta_logo_ms=${times.joinToString(",")} mediana=${times.sorted()[1]}")
            displayed.forEach { appendLine("sistema: $it") }
            val plan = (instr.targetContext.applicationContext as KbApp).graph.performance.value
            appendLine("perfil_auto=${plan.profile} hilos=${plan.synthesisThreads} bufer_ms=${plan.bufferAheadMs}")
            appendLine("pss_inicio_mb=${pssHome / 1024} pss_tras_secciones_mb=${pssAll / 1024}")
        }
        android.util.Log.i("KbPerf", report.replace('\n', ' '))
        Evidence.text("apertura_memoria.txt", report)
    }
}
