package com.castrolabs.kbplaybook

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.castrolabs.kbplaybook.narration.AudioBookController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

/** Audiolibro de varias partes (archivos M4A reales generados con el códec AAC del sistema). */
@RunWith(AndroidJUnit4::class)
class AudioBookTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val graph get() = (ctx.applicationContext as KbApp).graph

    /** Codifica [seconds] de un tono suave en AAC y lo guarda en MP4 (.m4a). */
    private fun makeM4a(name: String, seconds: Int, freq: Double): File {
        val out = File(ctx.cacheDir, name)
        val rate = 44_100
        val fmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, rate, 1).apply {
            setInteger(MediaFormat.KEY_BIT_RATE, 64_000)
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        codec.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
        val muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var track = -1
        val totalSamples = rate * seconds
        var fed = 0
        var inputDone = false
        val info = MediaCodec.BufferInfo()
        while (true) {
            if (!inputDone) {
                val i = codec.dequeueInputBuffer(10_000)
                if (i >= 0) {
                    val buf = codec.getInputBuffer(i)!!
                    val n = minOf(buf.capacity() / 2, totalSamples - fed)
                    for (k in 0 until n) buf.putShort((sin(2 * PI * freq * (fed + k) / rate) * 3000).toInt().toShort())
                    val pts = fed * 1_000_000L / rate
                    fed += n
                    if (fed >= totalSamples) { codec.queueInputBuffer(i, 0, n * 2, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inputDone = true }
                    else codec.queueInputBuffer(i, 0, n * 2, pts, 0)
                }
            }
            val o = codec.dequeueOutputBuffer(info, 10_000)
            when {
                o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> { track = muxer.addTrack(codec.outputFormat); muxer.start() }
                o >= 0 -> {
                    if (info.size > 0 && track >= 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) muxer.writeSampleData(track, codec.getOutputBuffer(o)!!, info)
                    codec.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
        }
        codec.stop(); codec.release(); muxer.stop(); muxer.release()
        return out
    }

    @Test
    fun carpetaDeAudioEsUnLibroConCapitulosYSeReproduce(): Unit = runBlocking {
        val parts = listOf(makeM4a("Parte 2.m4a", 2, 440.0), makeM4a("Parte 10.m4a", 2, 660.0))
        val book = graph.library.importAudioGroup(parts.map { Uri.fromFile(it) }, "Audiolibro sintético", mode = com.castrolabs.kbplaybook.core.database.StorageMode.MANAGED_COPY)
        val stored = graph.library.stored(book.id)!!
        assertEquals(2, stored.audioChapters.size)
        assertTrue("duración real ~4 s: ${stored.durationMs}", (stored.durationMs ?: 0) in 3_500..4_500)
        assertEquals("M4B", book.format)

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        var saved: Triple<Int, Int, Long>? = null
        try {
            val c = withContext(Dispatchers.Main) {
                AudioBookController(ctx, scope).apply {
                    onPositionSaved = { _, ch, file, ms, _ -> saved = Triple(ch, file, ms) }
                    start(book.id, stored.sources, stored.audioChapters, 0, 0, 0, startChapter = 1)
                }
            }
            withTimeout(15_000) { c.state.first { it.playing } }
            assertEquals(1, c.state.value.currentIndex)
            withTimeout(15_000) { c.state.first { it.finished } }
            withContext(Dispatchers.Main) { c.release() }
            assertEquals("se guardó la posición en el segundo archivo", 1, saved?.second)
            Evidence.text("audiobook_report.txt", "capitulos=${stored.audioChapters.size} duracion_ms=${stored.durationMs} ultima_posicion=$saved\n")
        } finally {
            scope.cancel()
            graph.library.remove(listOf(book.id))
        }
    }

    @Test
    fun ordenNaturalDeArchivos() {
        val names = listOf("Parte 10.mp3", "Parte 2.mp3", "Parte 1.mp3")
        assertEquals(listOf("Parte 1.mp3", "Parte 2.mp3", "Parte 10.mp3"), names.sortedWith(com.castrolabs.kbplaybook.library.FolderScanner.NaturalOrder))
    }
}
