package com.castrolabs.kbplaybook.core.audio

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** El archivo no es un audio que se pueda leer (formato no admitido o dañado). */
class UnsupportedAudioException(message: String) : Exception(message)

/**
 * Preparación de una grabación externa (por ejemplo, hecha con un micrófono de estudio) para usarla como muestra
 * de KB My Voice: mono, remuestreo de calidad, nivel parejo y elección del tramo con más voz.
 * Todo es JVM puro y está cubierto por pruebas con señales sintéticas.
 */
object VoiceSampleImport {
    /** Lo máximo que se lee de un archivo: alcanza de sobra para elegir el mejor tramo y acota la memoria. */
    const val MAX_SOURCE_SECONDS = 120

    /** Nivel de pico al que se lleva la muestra (−3 dBFS): deja margen y evita que una toma baja falle por "baja". */
    const val TARGET_PEAK = 0.708f

    /** Promedia los canales de un PCM intercalado. */
    fun toMono(interleaved: FloatArray, channels: Int): FloatArray {
        require(channels >= 1)
        if (channels == 1) return interleaved
        val frames = interleaved.size / channels
        return FloatArray(frames) { f ->
            var s = 0f
            for (c in 0 until channels) s += interleaved[f * channels + c]
            s / channels
        }
    }

    /**
     * Remuestreo con sinc enventanado (Blackman). Al bajar de frecuencia filtra por encima de la nueva mitad de banda,
     * así no aparecen silbidos ni distorsión de aliasing al pasar de 44,1/48 kHz a 24 kHz.
     */
    fun resample(input: FloatArray, from: Int, to: Int, halfTaps: Int = 24): FloatArray {
        require(from > 0 && to > 0)
        if (from == to || input.isEmpty()) return input.copyOf()
        val outLen = (input.size.toLong() * to / from).toInt()
        val ratio = from.toDouble() / to
        val cutoff = min(1.0, to.toDouble() / from) * 0.97 // un poco por debajo de Nyquist
        val radius = halfTaps / cutoff
        val out = FloatArray(outLen)
        for (n in 0 until outLen) {
            val center = n * ratio
            val first = max(0, floor(center - radius).toInt() + 1)
            val last = min(input.size - 1, floor(center + radius).toInt())
            var acc = 0.0
            var norm = 0.0
            for (k in first..last) {
                val x = k - center
                val w = window(x / radius)
                val h = cutoff * sinc(cutoff * x) * w
                acc += input[k] * h
                norm += h
            }
            out[n] = if (norm > 1e-9) (acc / norm).toFloat() else 0f
        }
        return out
    }

    private fun sinc(x: Double): Double = if (abs(x) < 1e-9) 1.0 else sin(PI * x) / (PI * x)

    /** Ventana de Blackman en [-1, 1]. */
    private fun window(t: Double): Double {
        if (abs(t) >= 1.0) return 0.0
        val u = (t + 1) / 2
        return 0.42 - 0.5 * cos(2 * PI * u) + 0.08 * cos(4 * PI * u)
    }

    /** Quita la componente continua (algunas interfaces de audio la agregan). */
    fun removeDc(samples: FloatArray): FloatArray {
        if (samples.isEmpty()) return samples
        val mean = samples.fold(0.0) { a, s -> a + s } / samples.size
        return FloatArray(samples.size) { (samples[it] - mean).toFloat() }
    }

    /** Lleva el pico a [TARGET_PEAK]. Solo amplifica hasta +30 dB: no inventa voz donde hay silencio. */
    fun normalizePeak(samples: FloatArray): FloatArray {
        var peak = 0f
        for (s in samples) peak = max(peak, abs(s))
        if (peak < 1e-4f) return samples.copyOf()
        val gain = min(TARGET_PEAK / peak, 31.6f)
        return FloatArray(samples.size) { samples[it] * gain }
    }

    /**
     * Inicio (en muestras) del tramo de [seconds] con más voz: cuenta ventanas de 20 ms con energía cercana a la de
     * la voz y avanza de a medio segundo. Si la grabación es más corta que el tramo, devuelve 0.
     */
    fun bestSegmentStart(samples: FloatArray, sampleRate: Int, seconds: Int): Int {
        val len = sampleRate * seconds
        if (samples.size <= len) return 0
        val win = sampleRate / 50
        val levels = DoubleArray(samples.size / win) { w ->
            var sum = 0.0
            for (j in w * win until (w + 1) * win) sum += samples[j].toDouble() * samples[j]
            sqrt(sum / win)
        }
        val sorted = levels.sorted()
        val speech = sorted[((sorted.size - 1) * 0.9).toInt()]
        val threshold = speech * 0.056 // −25 dB respecto de la voz, como en VoiceSampleCheck
        val voiced = IntArray(levels.size + 1)
        for (i in levels.indices) voiced[i + 1] = voiced[i] + if (levels[i] >= threshold && levels[i] > 1e-4) 1 else 0
        val span = len / win
        val step = 25 // 0,5 s
        var best = 0
        var bestCount = -1
        var w = 0
        while (w + span <= levels.size) {
            val c = voiced[w + span] - voiced[w]
            if (c > bestCount) { bestCount = c; best = w }
            w += step
        }
        return best * win
    }

    /** Fundido de [ms] al principio y al final para que el corte no haga "clic". */
    fun fadeEdges(samples: FloatArray, sampleRate: Int, ms: Int = 15): FloatArray {
        val out = samples.copyOf()
        val n = min(out.size / 2, sampleRate * ms / 1000)
        for (i in 0 until n) {
            val g = i.toFloat() / n
            out[i] *= g
            out[out.size - 1 - i] *= g
        }
        return out
    }

    /** Resultado de preparar una grabación externa. */
    class Prepared(
        /** Tramo elegido, mono, a la frecuencia pedida, con nivel ajustado. */
        val samples: FloatArray,
        /** Duración de lo leído del archivo (hasta [MAX_SOURCE_SECONDS]). */
        val sourceSeconds: Double,
        /** Segundo del archivo donde empieza el tramo elegido. */
        val startSecond: Double,
        /** Proporción de muestras saturadas en el tramo original (antes de ajustar el nivel, que la escondería). */
        val clippedRatio: Double,
    ) {
        /** Revisión del tramo, con la saturación medida sobre el original. */
        fun check(sampleRate: Int): VoiceSampleReport {
            val r = VoiceSampleCheck.analyze(samples, sampleRate)
            return if (clippedRatio > VoiceSampleCheck.MAX_CLIPPED_RATIO) r.copy(clippedRatio = clippedRatio, issues = r.issues + VoiceSampleIssue.CLIPPED) else r
        }
    }

    /**
     * Prepara PCM mono ya decodificado: quita continua, remuestrea a [targetRate], elige los mejores [seconds],
     * ajusta el nivel y suaviza los bordes. Si dura menos que [seconds], devuelve todo (la revisión dirá que es corto).
     */
    fun prepare(mono: FloatArray, sourceRate: Int, targetRate: Int, seconds: Int): Prepared {
        val resampled = resample(removeDc(mono), sourceRate, targetRate)
        val start = bestSegmentStart(resampled, targetRate, seconds)
        val end = min(resampled.size, start + targetRate * seconds)
        val raw = resampled.copyOfRange(start, end)
        val clipped = if (raw.isEmpty()) 0.0 else raw.count { abs(it) >= 0.98f }.toDouble() / raw.size
        return Prepared(fadeEdges(normalizePeak(raw), targetRate), mono.size.toDouble() / sourceRate, start.toDouble() / targetRate, clipped)
    }
}

/** PCM decodificado: muestras mono en -1..1 y su frecuencia. */
class DecodedAudio(val mono: FloatArray, val sampleRate: Int, val channels: Int, val truncated: Boolean)

/**
 * Lector de WAV (RIFF) sin dependencias: PCM de 8, 16, 24 y 32 bits, coma flotante de 32 y 64 bits y
 * WAVE_FORMAT_EXTENSIBLE, mono o multicanal. Es el formato habitual de las grabaciones de estudio.
 */
object WavReader {
    private const val PCM = 1
    private const val FLOAT = 3
    private const val EXTENSIBLE = 0xFFFE

    fun isWav(head: ByteArray): Boolean =
        head.size >= 12 && String(head, 0, 4, Charsets.US_ASCII) == "RIFF" && String(head, 8, 4, Charsets.US_ASCII) == "WAVE"

    fun read(input: InputStream, maxSeconds: Int = VoiceSampleImport.MAX_SOURCE_SECONDS): DecodedAudio {
        val din = java.io.DataInputStream(java.io.BufferedInputStream(input, 64 * 1024))
        val riff = ByteArray(12)
        runCatching { din.readFully(riff) }.getOrElse { throw UnsupportedAudioException("WAV incompleto") }
        if (!isWav(riff)) throw UnsupportedAudioException("No es un WAV")
        var format = -1; var channels = 0; var rate = 0; var bits = 0
        while (true) {
            val hdr = ByteArray(8)
            try { din.readFully(hdr) } catch (e: java.io.EOFException) { throw UnsupportedAudioException("WAV sin datos de audio") }
            val id = String(hdr, 0, 4, Charsets.US_ASCII)
            val size = ByteBuffer.wrap(hdr, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
            when (id) {
                "fmt " -> {
                    if (size < 16 || size > 1024) throw UnsupportedAudioException("Cabecera WAV inválida")
                    val body = ByteArray(size.toInt()).also { din.readFully(it) }
                    val bb = ByteBuffer.wrap(body).order(ByteOrder.LITTLE_ENDIAN)
                    format = bb.getShort(0).toInt() and 0xFFFF
                    channels = bb.getShort(2).toInt() and 0xFFFF
                    rate = bb.getInt(4)
                    bits = bb.getShort(14).toInt() and 0xFFFF
                    if (format == EXTENSIBLE && size >= 26) format = bb.getShort(24).toInt() and 0xFFFF
                    if (size % 2 == 1L) din.skipBytes(1)
                }
                "data" -> {
                    if (format < 0) throw UnsupportedAudioException("WAV sin formato")
                    return readData(din, size, format, channels, rate, bits, maxSeconds)
                }
                else -> skipFully(din, size + (size and 1))
            }
        }
    }

    private fun skipFully(din: java.io.DataInputStream, n: Long) {
        var left = n
        while (left > 0) {
            val s = din.skip(left)
            if (s <= 0) { if (din.read() < 0) throw UnsupportedAudioException("WAV sin datos de audio") else left-- } else left -= s
        }
    }

    private fun readData(din: java.io.DataInputStream, size: Long, format: Int, channels: Int, rate: Int, bits: Int, maxSeconds: Int): DecodedAudio {
        if (channels !in 1..8 || rate !in 8_000..384_000) throw UnsupportedAudioException("WAV con $channels canales a $rate Hz")
        val okFormat = (format == PCM && bits in setOf(8, 16, 24, 32)) || (format == FLOAT && bits in setOf(32, 64))
        if (!okFormat) throw UnsupportedAudioException("WAV con codificación no admitida ($format, $bits bits)")
        val bytesPer = bits / 8
        val frameBytes = bytesPer * channels
        // Algunos programas escriben tamaño 0 o 0xFFFFFFFF al grabar en vivo: en ese caso se lee hasta el final.
        val declaredFrames = if (size == 0L || size == 0xFFFFFFFFL) Long.MAX_VALUE else size / frameBytes
        val maxFrames = rate.toLong() * maxSeconds
        val out = FloatArray(min(declaredFrames, maxFrames).toInt())
        val buf = ByteArray(frameBytes * 4096)
        var f = 0
        while (f < out.size) {
            val want = min(out.size - f, 4096) * frameBytes
            var got = 0
            while (got < want) { val r = din.read(buf, got, want - got); if (r < 0) break; got += r }
            val n = got / frameBytes
            if (n == 0) break
            val bb = ByteBuffer.wrap(buf, 0, n * frameBytes).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until n) {
                var s = 0.0
                for (c in 0 until channels) s += sampleAt(bb, format, bits)
                out[f++] = (s / channels).toFloat()
            }
            if (got < want) break
        }
        val truncated = declaredFrames > maxFrames && (declaredFrames != Long.MAX_VALUE || f >= out.size)
        if (f == 0) throw UnsupportedAudioException("WAV sin datos de audio")
        return DecodedAudio(if (f == out.size) out else out.copyOf(f), rate, channels, truncated)
    }

    private fun sampleAt(bb: ByteBuffer, format: Int, bits: Int): Double = when {
        format == FLOAT && bits == 32 -> bb.float.toDouble()
        format == FLOAT -> bb.double
        bits == 8 -> ((bb.get().toInt() and 0xFF) - 128) / 128.0
        bits == 16 -> bb.short / 32768.0
        bits == 24 -> {
            val b0 = bb.get().toInt() and 0xFF
            val b1 = bb.get().toInt() and 0xFF
            val b2 = bb.get().toInt()
            ((b2 shl 16) or (b1 shl 8) or b0) / 8388608.0
        }
        else -> bb.int / 2147483648.0
    }
}
