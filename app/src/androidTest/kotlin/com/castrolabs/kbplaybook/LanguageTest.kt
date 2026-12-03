package com.castrolabs.kbplaybook

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.castrolabs.kbplaybook.settings.AppLanguage
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** El selector de idioma de Ajustes cambia la interfaz a portugués e inglés en la app real. */
@RunWith(AndroidJUnit4::class)
class LanguageTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext

    /** Idioma que tenía la app antes de la prueba (para no dejar efectos en las pruebas siguientes). */
    private val before: android.os.LocaleList? =
        if (android.os.Build.VERSION.SDK_INT >= 33) ctx.getSystemService(android.app.LocaleManager::class.java).applicationLocales else null

    @After
    fun restaurar() {
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            ctx.getSystemService(android.app.LocaleManager::class.java).applicationLocales = before ?: android.os.LocaleList.getEmptyLocaleList()
        } else {
            AppLanguage.set(ctx, "")
        }
        // El cambio recrea la Activity: se espera a que termine antes de pasar a la prueba siguiente.
        Thread.sleep(2500)
        compose.waitForIdle()
    }

    private fun waitText(text: String) =
        compose.waitUntil("aparece \"$text\"", 15_000) { compose.onAllNodesWithText(text, ignoreCase = true).fetchSemanticsNodes().isNotEmpty() }

    private fun pick(tag: String) {
        compose.waitUntil("aparece $tag", 15_000) { compose.onAllNodes(androidx.compose.ui.test.hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag(tag).performClick()
    }

    @Test
    fun cambiaAPortuguesEInglesDesdeAjustes() {
        compose.waitForIdle()
        val settings = if (compose.onAllNodesWithText("Ajustes").fetchSemanticsNodes().isNotEmpty()) "Ajustes" else "Settings"
        compose.onAllNodesWithText(settings).onFirst().performClick()

        pick("lang_pt")
        waitText("Idioma do app")
        waitText("Início")
        Evidence.screenshot("idioma_pt")

        pick("lang_en")
        waitText("App language")
        waitText("Home")
        Evidence.screenshot("idioma_en")

        pick("lang_es")
        waitText("Idioma de la app")
        Evidence.text("idiomas.txt", "pt=ok en=ok es=ok api=${android.os.Build.VERSION.SDK_INT}")
    }
}
