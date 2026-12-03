package com.castrolabs.kbplaybook

import android.Manifest
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.castrolabs.kbplaybook.core.audio.VoiceSampleCheck
import com.castrolabs.kbplaybook.myvoice.MyVoiceStore
import com.castrolabs.kbplaybook.narration.VoiceSource
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.PI
import kotlin.math.sin

/**
 * KB My Voice en la app real: consentimiento → grabación con el micrófono del emulador → revisión de calidad;
 * y borrado de un perfil (sintético) desde la interfaz.
 */
@RunWith(AndroidJUnit4::class)
class MyVoiceTest {
    @get:org.junit.Rule
    val compose = createAndroidComposeRule<MainActivity>()
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val graph get() = (ctx.applicationContext as KbApp).graph
    private fun str(id: Int, vararg args: Any) = compose.activity.getString(id, *args)

    @Before
    fun setup() {
        InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(ctx.packageName, Manifest.permission.RECORD_AUDIO)
        graph.myVoice.delete()
        graph.voiceSettings.source = VoiceSource.NEURAL
    }

    @After
    fun cleanup() { graph.myVoice.delete() }

    private fun openVoiceLab() {
        compose.waitForIdle()
        compose.onAllNodesWithText(str(R.string.nav_voices)).onFirst().performClick()
        compose.onAllNodesWithText(str(R.string.lab_source_neural)).onFirst().performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText(str(R.string.myvoice_title)).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun shown(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun grabaYRevisaLaMuestra() {
        openVoiceLab()
        // Sin consentimiento, Grabar está deshabilitado: tocarlo no inicia nada.
        compose.onAllNodesWithText(str(R.string.myvoice_record)).onFirst().performClick()
        compose.waitForIdle()
        assertFalse(shown(str(R.string.myvoice_stop)))
        compose.onNode(isToggleable() and hasAnyAncestor(hasTestTag("myvoice"))).performClick()
        compose.onAllNodesWithText(str(R.string.myvoice_record)).onFirst().performClick()
        compose.waitUntil(20_000) { shown(str(R.string.myvoice_stop)) }
        Evidence.screenshot("08_myvoice_grabando")
        compose.onAllNodesWithText(str(R.string.myvoice_stop)).onFirst().performClick()
        val ok = str(R.string.myvoice_check_ok, 0).substringBefore("0").trim()
        val failed = str(R.string.myvoice_check_failed)
        val error = str(R.string.lab_failed, "").trim()
        compose.waitUntil(15_000) { shown(ok) || shown(failed) || shown(error) }
        Evidence.screenshot("09_myvoice_revision")
        val verdict = when { shown(ok) -> "apta"; shown(failed) -> "rechazada"; else -> "error_microfono" }
        Evidence.text("myvoice_report.txt", "revision=$verdict (micrófono virtual del emulador)\n")
        assertTrue("la revisión llega a un veredicto y no a un error", verdict != "error_microfono")
        // Nada se guarda sin tocar Guardar.
        assertNull(graph.myVoice.profile())
    }

    @Test
    fun borraElPerfilDesdeLaInterfaz() {
        // Perfil sintético (tono con pausas), nunca una voz real.
        val sr = MyVoiceStore.SAMPLE_RATE
        val s = FloatArray(sr * 12) { i -> val t = i.toDouble() / sr; if ((t % 0.3) < 0.2) 0.3f * sin(2 * PI * 180 * t).toFloat() else 0f }
        graph.myVoice.save(s, sr, VoiceSampleCheck.analyze(s, sr), consentAtMs = 1, nowMs = System.currentTimeMillis())
        openVoiceLab()
        compose.waitUntil(10_000) { shown(str(R.string.myvoice_delete)) }
        compose.onAllNodesWithText(str(R.string.myvoice_delete)).onFirst().performClick()
        compose.waitUntil(5_000) { shown(str(R.string.myvoice_delete_title)) }
        Evidence.screenshot("10_myvoice_borrar")
        // El botón de confirmación del diálogo es el último "Borrar mi voz".
        compose.onAllNodesWithText(str(R.string.myvoice_delete)).let { it[it.fetchSemanticsNodes().size - 1] }.performClick()
        compose.waitUntil(10_000) { graph.myVoice.profile() == null && !graph.myVoice.referenceFile.exists() }
        compose.waitUntil(5_000) { shown(str(R.string.myvoice_record)) }
    }
}
