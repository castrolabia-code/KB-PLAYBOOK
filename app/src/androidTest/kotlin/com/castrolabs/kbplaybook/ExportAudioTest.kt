package com.castrolabs.kbplaybook

import android.media.MediaMetadataRetriever
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.castrolabs.kbplaybook.engine.cache.WavWriter
import com.castrolabs.kbplaybook.extras.AacExporter
import com.castrolabs.kbplaybook.extras.AudioTags
import com.castrolabs.kbplaybook.extras.Mp4Tags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

/** Exportación: WAV sintéticos (tonos) → M4A AAC con el codificador del sistema → etiquetas leídas por Android. */
@RunWith(AndroidJUnit4::class)
class ExportAudioTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext

    private fun tone(seconds: Double, freq: Double, rate: Int = 22_050): File {
        val f = File(ctx.cacheDir, "tone-${System.nanoTime()}.wav")
        val x = FloatArray((seconds * rate).toInt()) { (0.3 * sin(2 * PI * freq * it / rate)).toFloat() }
        WavWriter.writeMono16(f, x, rate)
        return f
    }

    @Test
    fun codificaYEtiqueta() {
        val parts = listOf(tone(2.0, 440.0), tone(1.5, 660.0), tone(1.0, 330.0))
        val out = File(ctx.cacheDir, "export-test.m4a").apply { delete() }
        val t0 = System.nanoTime()
        val ms = AacExporter(96_000).encode(parts, out)
        val encodeMs = (System.nanoTime() - t0) / 1_000_000
        assertEquals(4500.0, ms.toDouble(), 30.0)
        val png = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 0x0D, 0x0A, 0x1A, 0x0A)
        val tagged = Mp4Tags.write(out, AudioTags("Capítulo de prueba", "Autora Sintética", "Libro sintético", "Pruebas", "Narrado por voz de prueba", 2, 9, png))
        assertTrue("moov al final del archivo", tagged)
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(out.absolutePath)
            val dur = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
            val title = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            val artist = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
            val album = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
            val track = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
            val mime = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
            Evidence.text(
                "export_report.txt",
                "bytes=${out.length()} duracion_ms=$dur codificacion_ms=$encodeMs mime=$mime titulo=$title artista=$artist album=$album pista=$track\n",
            )
            assertEquals(4500.0, dur.toDouble(), 120.0)
            assertEquals("Capítulo de prueba", title)
            assertEquals("Autora Sintética", artist)
            assertEquals("Libro sintético", album)
            assertTrue(track.orEmpty().startsWith("2"))
        } finally { r.release() }
        assertEquals("Capítulo de prueba", Mp4Tags.readTitle(out))
        parts.forEach { it.delete() }; out.delete()
    }
}
