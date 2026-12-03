package com.castrolabs.kbplaybook.core.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Buffer circular de muestras PCM mono (-1..1) que recibe el audio real que se reproduce.
 * Se escribe desde el hilo de audio y se lee desde la UI; la sincronización es mínima y sin asignaciones.
 */
class PcmRingBuffer(capacity: Int = 4096) {
    private val data = FloatArray(capacity)
    private var write = 0
    @Volatile var sampleRate: Int = 44_100
        private set
    @Volatile var lastWriteNanos: Long = 0
        private set

    @Synchronized
    fun write(samples: FloatArray, count: Int, rate: Int) {
        sampleRate = rate
        for (i in 0 until count) { data[write] = samples[i]; write = (write + 1) % data.size }
        lastWriteNanos = System.nanoTime()
    }

    /** Copia las últimas [out].size muestras en orden cronológico. */
    @Synchronized
    fun latest(out: FloatArray) {
        val n = min(out.size, data.size)
        var r = (write - n + data.size) % data.size
        for (i in 0 until n) { out[i] = data[r]; r = (r + 1) % data.size }
    }

    @Synchronized
    fun clear() { data.fill(0f); lastWriteNanos = 0 }
}

/** Resultado del análisis para dibujar: forma de onda, bandas de espectro y nivel general (0..1). */
data class AudioFrame(val waveform: FloatArray, val bands: FloatArray, val level: Float) {
    override fun equals(other: Any?) = other is AudioFrame && waveform.contentEquals(other.waveform) && bands.contentEquals(other.bands) && level == other.level
    override fun hashCode() = 31 * waveform.contentHashCode() + bands.contentHashCode()

    companion object {
        fun silent(bands: Int, points: Int) = AudioFrame(FloatArray(points), FloatArray(bands), 0f)
    }
}

/**
 * Análisis de espectro con FFT radix-2 sobre una ventana de Hann. Las bandas son logarítmicas
 * (60 Hz a 12 kHz), como en los reproductores musicales. Todo se calcula sobre el audio real: si no
 * llega audio, el resultado es silencio (nunca se inventa movimiento).
 */
class SpectrumAnalyzer(private val fftSize: Int = 1024, private val bandCount: Int = 32, private val waveformPoints: Int = 64) {
    init { require(fftSize >= 64 && fftSize and (fftSize - 1) == 0) { "fftSize debe ser potencia de 2" } }

    private val window = FloatArray(fftSize) { (0.5 - 0.5 * cos(2 * PI * it / (fftSize - 1))).toFloat() }
    private val re = FloatArray(fftSize)
    private val im = FloatArray(fftSize)
    private val samples = FloatArray(fftSize)
    private val smoothed = FloatArray(bandCount)

    /**
     * @param sensitivity multiplica la señal antes de la escala logarítmica (0.5..3).
     * @param smoothing 0 = sin suavizado, 0.9 = muy suave (velocidad de animación).
     */
    fun analyze(source: PcmRingBuffer, sensitivity: Float = 1f, smoothing: Float = 0.6f): AudioFrame {
        source.latest(samples)
        return analyze(samples, source.sampleRate, sensitivity, smoothing)
    }

    fun analyze(input: FloatArray, sampleRate: Int, sensitivity: Float = 1f, smoothing: Float = 0.6f): AudioFrame {
        for (i in 0 until fftSize) { re[i] = input.getOrElse(i) { 0f } * window[i]; im[i] = 0f }
        fft(re, im)
        val nyquist = sampleRate / 2f
        val bands = FloatArray(bandCount)
        val minF = 60.0; val maxF = min(12_000.0, nyquist.toDouble())
        for (b in 0 until bandCount) {
            val f0 = minF * (maxF / minF).pow(b.toDouble() / bandCount)
            val f1 = minF * (maxF / minF).pow((b + 1).toDouble() / bandCount)
            val i0 = max(1, (f0 / nyquist * (fftSize / 2)).toInt())
            val i1 = max(i0 + 1, (f1 / nyquist * (fftSize / 2)).toInt()).coerceAtMost(fftSize / 2)
            var sum = 0f
            for (k in i0 until i1) sum += sqrt(re[k] * re[k] + im[k] * im[k])
            val mag = sum / (i1 - i0) / (fftSize / 4f) * sensitivity
            // Escala en dB: -60 dB → 0, 0 dB → 1.
            val db = 20 * log10(max(mag, 1e-6f))
            val v = ((db + 60f) / 60f).coerceIn(0f, 1f)
            smoothed[b] = smoothing * smoothed[b] + (1 - smoothing) * v
            bands[b] = smoothed[b]
        }
        val waveform = FloatArray(waveformPoints) { p ->
            val start = p * input.size / waveformPoints
            val end = (p + 1) * input.size / waveformPoints
            var peak = 0f
            for (i in start until end) { val a = input.getOrElse(i) { 0f }; if (kotlin.math.abs(a) > kotlin.math.abs(peak)) peak = a }
            (peak * sensitivity).coerceIn(-1f, 1f)
        }
        var rms = 0.0
        for (s in input) rms += s * s
        val level = (sqrt(rms / input.size).toFloat() * 3f * sensitivity).coerceIn(0f, 1f)
        return AudioFrame(waveform, bands, level)
    }

    companion object {
        /** FFT iterativa in-place (Cooley-Tukey). */
        fun fft(re: FloatArray, im: FloatArray) {
            val n = re.size
            var j = 0
            for (i in 1 until n) {
                var bit = n shr 1
                while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
                j = j xor bit
                if (i < j) { var t = re[i]; re[i] = re[j]; re[j] = t; t = im[i]; im[i] = im[j]; im[j] = t }
            }
            var len = 2
            while (len <= n) {
                val ang = -2 * PI / len
                val wr = cos(ang).toFloat(); val wi = sin(ang).toFloat()
                var i = 0
                while (i < n) {
                    var cr = 1f; var ci = 0f
                    for (k in 0 until len / 2) {
                        val ur = re[i + k]; val ui = im[i + k]
                        val vr = re[i + k + len / 2] * cr - im[i + k + len / 2] * ci
                        val vi = re[i + k + len / 2] * ci + im[i + k + len / 2] * cr
                        re[i + k] = ur + vr; im[i + k] = ui + vi
                        re[i + k + len / 2] = ur - vr; im[i + k + len / 2] = ui - vi
                        val ncr = cr * wr - ci * wi; ci = cr * wi + ci * wr; cr = ncr
                    }
                    i += len
                }
                len = len shl 1
            }
        }
    }
}

/** Convierte PCM de 16 bits intercalado (cualquier cantidad de canales) a mono flotante. */
object PcmConvert {
    fun int16ToMono(src: java.nio.ByteBuffer, channels: Int, out: FloatArray): Int {
        val b = src.duplicate().order(java.nio.ByteOrder.LITTLE_ENDIAN)
        val frames = min(b.remaining() / (2 * channels), out.size)
        for (f in 0 until frames) {
            var acc = 0f
            for (c in 0 until channels) acc += b.short / 32768f
            out[f] = acc / channels
        }
        return frames
    }
}
