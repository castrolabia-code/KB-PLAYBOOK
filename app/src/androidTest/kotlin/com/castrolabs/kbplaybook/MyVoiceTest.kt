package com.castrolabs.kbplaybook

import android.Manifest
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.castrolabs.kbplaybook.core.audio.VoiceSampleCheck
import com.castrolabs.kbplaybook.myvoice.MyVoiceStore
import com.castrolabs.kbplaybook.myvoice.MyVoiceViewModel
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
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
        compose.onNodeWithTag("myvoice_consent").performScrollTo().performClick()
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

    /** "Voz" sintética: sílabas de tono con pausas, con [lead] segundos de silencio delante. Nunca una voz real. */
    private fun syllables(rate: Int, seconds: Double, amp: Float, lead: Double) = FloatArray(((seconds + lead) * rate).toInt()) { i ->
        val t = i.toDouble() / rate - lead
        if (t < 0) 0f else if ((t % 0.3) < 0.2) amp * sin(2 * PI * 180 * t).toFloat() * sin(PI * (t % 0.3) / 0.2).toFloat() else 0f
    }

    /** WAV estéreo de 24 bits a 48 kHz, como el de una interfaz de estudio. */
    private fun studioWav(file: File, mono: FloatArray) {
        val rate = 48_000
        val data = ByteBuffer.allocate(mono.size * 6).order(ByteOrder.LITTLE_ENDIAN)
        for (s in mono) repeat(2) { val v = (s * 8388607).toInt(); data.put(v.toByte()); data.put((v shr 8).toByte()); data.put((v shr 16).toByte()) }
        val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        h.put("RIFF".toByteArray()).putInt(36 + data.capacity()).put("WAVE".toByteArray()).put("fmt ".toByteArray()).putInt(16)
            .putShort(1).putShort(2).putInt(rate).putInt(rate * 6).putShort(6).putShort(24).put("data".toByteArray()).putInt(data.capacity())
        file.outputStream().use { it.write(h.array()); it.write(data.array()) }
    }

    /** M4A (AAC) codificado en el propio dispositivo, para probar el camino de MediaCodec (el mismo que MP3). */
    private fun encodeM4a(file: File, mono: FloatArray, rate: Int) {
        val fmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, rate, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
        }
        val enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        enc.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); enc.start()
        val mux = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var track = -1; var pos = 0; var inDone = false; val info = MediaCodec.BufferInfo()
        while (true) {
            if (!inDone) {
                val i = enc.dequeueInputBuffer(10_000)
                if (i >= 0) {
                    val buf = enc.getInputBuffer(i)!!.order(ByteOrder.LITTLE_ENDIAN)
                    val n = minOf(buf.capacity() / 2, 4096, mono.size - pos)
                    if (n <= 0) { enc.queueInputBuffer(i, 0, 0, pos * 1_000_000L / rate, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inDone = true }
                    else {
                        for (k in 0 until n) buf.putShort((mono[pos + k] * 32767).toInt().toShort())
                        enc.queueInputBuffer(i, 0, n * 2, pos * 1_000_000L / rate, 0); pos += n
                    }
                }
            }
            val o = enc.dequeueOutputBuffer(info, 10_000)
            if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { track = mux.addTrack(enc.outputFormat); mux.start() }
            else if (o >= 0) {
                if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) mux.writeSampleData(track, enc.getOutputBuffer(o)!!, info)
                enc.releaseOutputBuffer(o, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
            }
        }
        enc.stop(); enc.release(); mux.stop(); mux.release()
    }

    private fun importAndWait(vm: MyVoiceViewModel, file: File): com.castrolabs.kbplaybook.myvoice.MyVoiceUi {
        compose.runOnIdle { vm.setConsent(true); vm.importFile(Uri.fromFile(file)) }
        compose.waitUntil(30_000) { vm.ui.value.report != null || vm.ui.value.error != null }
        return vm.ui.value
    }

    @Test
    fun subeUnaGrabacionDeEstudioYLaGuarda() {
        openVoiceLab()
        val dir = File(ctx.cacheDir, "myvoice-import-test").apply { deleteRecursively(); mkdirs() }
        val vm = MyVoiceViewModel(ctx.applicationContext as android.app.Application)
        // WAV de estudio: 6 s de silencio, 14 s de "voz" baja (-26 dBFS); se elige el tramo con voz y se sube el nivel.
        val wav = File(dir, "toma_estudio.wav").also { studioWav(it, syllables(48_000, 14.0, 0.05f, lead = 6.0)) }
        val a = importAndWait(vm, wav)
        assertNull("error ${a.error}", a.error)
        assertTrue("informe ${a.report}", a.canSave && a.pendingFromFile)
        assertTrue("empieza en ${a.importStartSecond}", a.importStartSecond >= 5.0)
        // M4A: pasa por los decodificadores de Android (el mismo camino que MP3, FLAC u OGG).
        vm.discard()
        val m4a = File(dir, "toma.m4a").also { encodeM4a(it, syllables(44_100, 13.0, 0.3f, lead = 1.0), 44_100) }
        val b = importAndWait(vm, m4a)
        assertNull("error ${b.error}", b.error)
        assertTrue("informe ${b.report}", b.canSave)
        // Un archivo que no es audio se rechaza con un mensaje claro y sin guardar nada.
        vm.discard()
        val junk = File(dir, "no_es_audio.mp3").apply { writeText("esto no es audio") }
        val c = importAndWait(vm, junk)
        assertTrue(c.error == str(R.string.myvoice_upload_unsupported))
        assertNull(graph.myVoice.profile())
        // Guardar el WAV: queda el perfil con exactamente 10 s.
        compose.runOnIdle { vm.importFile(Uri.fromFile(wav)) }
        compose.waitUntil(30_000) { vm.ui.value.canSave }
        compose.runOnIdle { vm.save() }
        compose.waitUntil(10_000) { graph.myVoice.profile() != null }
        assertTrue(com.castrolabs.kbplaybook.engine.cache.WavWriter.durationMs(graph.myVoice.referenceFile) == 10_000L)
        Evidence.text(
            "myvoice_subida.txt",
            "wav_24bit_estereo_48k: inicio=${a.importStartSecond}s snr=${a.report?.snrDb?.toInt()}dB apta=${a.canSave}\n" +
                "m4a_aac_44k: inicio=${b.importStartSecond}s snr=${b.report?.snrDb?.toInt()}dB apta=${b.canSave}\n" +
                "archivo_no_audio: rechazado=${c.error != null}\nguardado_10s=ok\n",
        )
        dir.deleteRecursively()
    }

    @Test
    fun guiaPasoAPaso() {
        openVoiceLab()
        compose.onNodeWithTag("myvoice_step1").performScrollTo()
        // Antes del permiso, grabar y subir están deshabilitados.
        compose.onNodeWithTag("myvoice_upload").assertIsNotEnabled()
        compose.onNodeWithTag("myvoice_consent").performClick()
        compose.onNodeWithTag("myvoice_upload").assertIsEnabled()
        compose.onNodeWithTag("myvoice_record").assertIsEnabled()
        compose.onNodeWithTag("myvoice_tips").performScrollTo().performClick()
        compose.waitUntil(5_000) { shown(str(R.string.myvoice_tips_hide)) }
        listOf(1, 2, 3, 4).forEach { compose.onNodeWithTag("myvoice_step$it").assertExists() }
        compose.onNodeWithTag("myvoice_step2").performScrollTo()
        Evidence.screenshot("11_myvoice_guia")
    }

    @Test
    fun borraElPerfilDesdeLaInterfaz() {
        // Perfil sintético (tono con pausas), nunca una voz real.
        val sr = MyVoiceStore.SAMPLE_RATE
        val s = FloatArray(sr * 12) { i -> val t = i.toDouble() / sr; if ((t % 0.3) < 0.2) 0.3f * sin(2 * PI * 180 * t).toFloat() else 0f }
        graph.myVoice.save(s, sr, VoiceSampleCheck.analyze(s, sr), consentAtMs = 1, nowMs = System.currentTimeMillis())
        openVoiceLab()
        compose.waitUntil(10_000) { shown(str(R.string.myvoice_delete)) }
        // El botón queda al final de la guía: primero se desplaza hasta él.
        compose.onAllNodesWithText(str(R.string.myvoice_delete)).onFirst().performScrollTo().performClick()
        compose.waitUntil(5_000) { shown(str(R.string.myvoice_delete_title)) }
        Evidence.screenshot("10_myvoice_borrar")
        // El botón de confirmación del diálogo es el último "Borrar mi voz".
        compose.onAllNodesWithText(str(R.string.myvoice_delete)).let { it[it.fetchSemanticsNodes().size - 1] }.performClick()
        compose.waitUntil(10_000) { graph.myVoice.profile() == null && !graph.myVoice.referenceFile.exists() }
        compose.waitUntil(5_000) { shown(str(R.string.myvoice_record)) }
    }
}
