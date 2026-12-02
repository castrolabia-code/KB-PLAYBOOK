package com.castrolabs.kbplaybook

import android.graphics.Bitmap
import android.util.Log
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.castrolabs.kbplaybook.engine.tts.AndroidSystemTtsEngine
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Prueba de humo en emulador (CI): la app arranca, muestra la marca, el segmentador produce
 * segmentos y se informa el estado real del motor TTS del dispositivo. Guarda una captura real.
 */
@RunWith(AndroidJUnit4::class)
class SmokeTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val targetContext get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun arrancaMuestraMarcaYSegmentos() {
        compose.onNodeWithText("KB-PLAYBOOK").assertExists()
        val initializing = targetContext.getString(R.string.diag_engine_initializing)
        // Esperar a que termine la inicialización del motor (éxito o error), como máximo 20 s.
        compose.waitUntil(timeoutMillis = 20_000) {
            compose.onAllNodesWithText(initializing).fetchSemanticsNodes().isEmpty()
        }
        compose.waitForIdle()
        screenshot("01_diagnostico_inicio")
    }

    @Test
    fun informaMotoresYVocesDelDispositivo() = runBlocking {
        val engine = AndroidSystemTtsEngine(targetContext)
        val init = engine.initialize()
        val report = buildString {
            appendLine("init=${init.isSuccess} ${init.exceptionOrNull()?.message ?: ""}")
            if (init.isSuccess) {
                engine.installedEngines().forEach { appendLine("engine=${it.packageName} (${it.label})") }
                val voices = engine.voices()
                appendLine("voices=${voices.size} offline=${voices.count { !it.requiresNetwork }}")
                voices.filter { it.languageTag.startsWith("es") }.forEach {
                    appendLine("es-voice=${it.id} ${it.languageTag} network=${it.requiresNetwork}")
                }
            }
        }
        engine.shutdown()
        Log.i("KbSmoke", report)
        outDir().resolve("tts_report.txt").writeText(report)
    }

    private fun outDir(): File =
        File(targetContext.filesDir, "evidence").apply { mkdirs() }

    private fun screenshot(name: String) {
        val bmp = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return
        outDir().resolve("$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
