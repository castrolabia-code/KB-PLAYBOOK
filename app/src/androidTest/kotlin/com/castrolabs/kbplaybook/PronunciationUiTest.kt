package com.castrolabs.kbplaybook

import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Voice Lab → Pronunciación: crear una regla desde la interfaz, verla aplicada y quitarla. */
@RunWith(AndroidJUnit4::class)
class PronunciationUiTest {
    @get:org.junit.Rule
    val compose = createAndroidComposeRule<MainActivity>()
    private val graph get() = (InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as KbApp).graph
    private fun str(id: Int) = compose.activity.getString(id)

    @After
    fun cleanup() { graph.pronunciation.remove("Cap.") }

    @Test
    fun creaYQuitaUnaRegla() {
        graph.pronunciation.remove("Cap.")
        compose.onAllNodesWithText(str(R.string.nav_voices)).onFirst().performClick()
        compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasTestTag("pronunciation"))
        compose.onNode(hasSetTextAction() and hasText(str(R.string.pron_word))).performTextInput("Cap.")
        compose.onNode(hasSetTextAction() and hasText(str(R.string.pron_say_as))).performTextInput("capítulo")
        compose.onAllNodesWithText(str(R.string.pron_add)).onFirst().performClick()
        compose.waitUntil(5_000) { graph.pronunciation.dictionary.value.entries.any { it.word == "Cap." } }
        assertEquals("Leé el capítulo 3.", graph.pronunciation.dictionary.value.apply("Leé el Cap. 3."))
        compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Cap.  →  capítulo"))
        Evidence.screenshot("11_pronunciacion")
        compose.onAllNodesWithText(str(R.string.pron_remove)).onFirst().performClick()
        compose.waitUntil(5_000) { graph.pronunciation.dictionary.value.isEmpty }
    }
}
