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

    /** Lee un WAV PCM mono de 16 bits (el formato que escribe este objeto). Devuelve muestras y frecuencia. */
    fun readMono16(file: File): Pair<FloatArray, Int> {
        val bytes = file.readBytes()
        require(bytes.size >= 44 && String(bytes, 0, 4) == "RIFF" && String(bytes, 8, 4) == "WAVE") { "No es un WAV" }
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var pos = 12
        var sampleRate = 0
        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4)
            val size = bb.getInt(pos + 4)
            val body = pos + 8
            if (id == "fmt ") {
                require(bb.getShort(body).toInt() == 1 && bb.getShort(body + 2).toInt() == 1 && bb.getShort(body + 14).toInt() == 16) {
                    "Solo se admite PCM mono de 16 bits"
                }
                sampleRate = bb.getInt(body + 4)
            } else if (id == "data") {
                require(sampleRate > 0) { "WAV sin formato" }
                val n = minOf(size, bytes.size - body) / 2
                return FloatArray(n) { i -> bb.getShort(body + 2 * i) / 32768f } to sampleRate
            }
            pos = body + size + (size and 1)
        }
        throw IllegalArgumentException("WAV sin datos")
    }

    private fun header(dataBytes: Int, sampleRate: Int): ByteArray =
        ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + dataBytes); put("WAVE".toByteArray())
            put("fmt ".toByteArray()); putInt(16); putShort(1); putShort(1)
            putInt(sampleRate); putInt(sampleRate * 2); putShort(2); putShort(16)
            put("data".toByteArray()); putInt(dataBytes)
        }.array()
}
