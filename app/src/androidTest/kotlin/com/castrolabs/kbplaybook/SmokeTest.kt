package com.castrolabs.kbplaybook

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.castrolabs.kbplaybook.engine.tts.AndroidSystemTtsEngine
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Prueba de humo: la app arranca, muestra la marca y se informa el estado real del TTS del sistema. */
@RunWith(AndroidJUnit4::class)
class SmokeTest {

    companion object {
        /** La captura se toma con la app en español latinoamericano (idioma prioritario). */
        @org.junit.BeforeClass @JvmStatic
        fun idiomaEspanol() {
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                val ctx = InstrumentationRegistry.getInstrumentation().targetContext
                ctx.getSystemService(android.app.LocaleManager::class.java).applicationLocales =
                    android.os.LocaleList.forLanguageTags("es-419")
            }
        }
    }

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val targetContext get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun arrancaYMuestraLaMarca() {
        // Pantalla inicial: Biblioteca. Se toleran ES o EN según el idioma aplicado en el dispositivo.
        compose.waitForIdle()
        val title = listOf("Biblioteca", "Library").firstOrNull { compose.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() }
        org.junit.Assert.assertNotNull("se muestra la Biblioteca", title)
        Thread.sleep(1_000)
        Evidence.screenshot("01_biblioteca_inicio")
        compose.onAllNodesWithText(if (title == "Biblioteca") "Narración" else "Narration").onFirst().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("KB-PLAYBOOK").assertExists()
        Thread.sleep(1_000)
        Evidence.screenshot("02_narracion")
    }

    @Test
    fun informaMotoresYVocesDelSistema(): Unit = runBlocking {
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
        Evidence.text("tts_report.txt", report)
    }
}
