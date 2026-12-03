package com.castrolabs.kbplaybook

import android.content.pm.ActivityInfo
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.assertTextContains
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Fase 9, estabilidad: girar la pantalla y recrear la Activity (lo mismo que pasa al cambiar idioma, tema o
 * tamaño de letra) no cierra la app ni pierde la sección abierta ni lo escrito en la búsqueda.
 */
@RunWith(AndroidJUnit4::class)
class StabilityTest {
    @get:org.junit.Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun text(es: String, en: String) =
        if (compose.onAllNodesWithText(es).fetchSemanticsNodes().isNotEmpty()) es else en

    private fun recreate() {
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
    }

    private fun rotate(orientation: Int) {
        compose.activityRule.scenario.onActivity { it.requestedOrientation = orientation }
        Thread.sleep(1500)
        compose.waitForIdle()
    }

    @Test
    fun rotarYRecrearConservaSeccionYBusqueda() {
        compose.waitForIdle()
        compose.onAllNodesWithText(text("Biblioteca", "Library")).onFirst().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("library_search").performTextInput("estabilidad")

        rotate(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE)
        compose.onNodeWithTag("library_search").assertTextContains("estabilidad")
        Evidence.screenshot("estabilidad_horizontal")
        rotate(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT)
        compose.onNodeWithTag("library_search").assertTextContains("estabilidad")

        recreate()
        compose.onNodeWithTag("library_search").assertExists()

        compose.onAllNodesWithText(text("Ajustes", "Settings")).onFirst().performClick()
        recreate()
        compose.waitUntil("sección Ajustes tras recrear", 10_000) { compose.onAllNodes(androidx.compose.ui.test.hasTestTag("lang_system")).fetchSemanticsNodes().isNotEmpty() }
        compose.activityRule.scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
        Evidence.text("estabilidad.txt", "rotacion=ok recreacion=ok busqueda_conservada=ok api=${android.os.Build.VERSION.SDK_INT}")
    }
}
