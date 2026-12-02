package com.castrolabs.kbplaybook.engine.cache

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/** Escritura de PCM mono de 16 bits en formato WAV (RIFF) sin dependencias. */
object WavWriter {

    /**
     * Escribe [samples] (rango -1..1) en [file]. Agrega [trailingSilenceMs] de silencio al final,
     * útil como pausa natural entre oraciones o párrafos.
     */
    fun writeMono16(file: File, samples: FloatArray, sampleRate: Int, trailingSilenceMs: Int = 0) {
        require(sampleRate in 8_000..96_000) { "sampleRate fuera de rango: $sampleRate" }
        require(trailingSilenceMs >= 0)
        val silence = (sampleRate.toLong() * trailingSilenceMs / 1000).toInt()
        val totalSamples = samples.size + silence
        val dataBytes = totalSamples * 2
        BufferedOutputStream(FileOutputStream(file), 64 * 1024).use { out ->
            out.write(header(dataBytes, sampleRate))
            val buf = ByteBuffer.allocate(8192).order(ByteOrder.LITTLE_ENDIAN)
            fun flushIfFull() { if (buf.remaining() < 2) { out.write(buf.array(), 0, buf.position()); buf.clear() } }
            for (s in samples) {
                val clamped = if (s.isNaN()) 0f else s.coerceIn(-1f, 1f)
                buf.putShort((clamped * 32767f).roundToInt().toShort())
                flushIfFull()
            }
            repeat(silence) { buf.putShort(0); flushIfFull() }
            out.write(buf.array(), 0, buf.position())
        }
    }

    /** Duración en ms de un WAV escrito por este objeto. */
    fun durationMs(file: File): Long {
        val header = ByteArray(44)
        file.inputStream().use { if (it.read(header) != 44) return 0 }
        val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val sampleRate = bb.getInt(24)
        val bytesPerSample = bb.getShort(34) / 8
        val dataBytes = bb.getInt(40)
        if (sampleRate <= 0 || bytesPerSample <= 0) return 0
        return dataBytes.toLong() * 1000 / (sampleRate.toLong() * bytesPerSample)
    }

    private fun header(dataBytes: Int, sampleRate: Int): ByteArray =
        ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + dataBytes); put("WAVE".toByteArray())
            put("fmt ".toByteArray()); putInt(16); putShort(1); putShort(1)
            putInt(sampleRate); putInt(sampleRate * 2); putShort(2); putShort(16)
            put("data".toByteArray()); putInt(dataBytes)
        }.array()
}
