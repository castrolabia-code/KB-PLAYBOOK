package com.castrolabs.kbplaybook.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.tanh

/** Sonidos ambientales (§17), todos generados por síntesis: sin grabaciones de terceros ni bucles con cortes. */
enum class AmbientKind { RAIN, FOREST, OCEAN, WIND, FIREPLACE, RIVER, NIGHT, WHITE_NOISE, PINK_NOISE }

/**
 * Generador procedural continuo (no hay bucle: el sonido nunca se repite ni corta). Mono, valores en [-1, 1].
 * Determinista con la misma semilla (sirve para pruebas). Costo muy bajo: unas pocas operaciones por muestra.
 */
class AmbientGenerator(val kind: AmbientKind, private val sampleRate: Int = 22_050, seed: Long = 1L) {
    private var rnd = seed xor 0x5DEECE66DL
    private fun white(): Float {
        // xorshift64*: rápido y suficiente para ruido.
        rnd = rnd xor (rnd shl 13); rnd = rnd xor (rnd ushr 7); rnd = rnd xor (rnd shl 17)
        return ((rnd ushr 40).toInt() and 0xFFFFFF) / 8_388_608f - 1f
    }
    private fun chance(p: Float) = (white() + 1f) * 0.5f < p

    // Ruido rosa (filtro de Paul Kellet) y marrón (integrado con fuga).
    private var b0 = 0f; private var b1 = 0f; private var b2 = 0f; private var b3 = 0f; private var b4 = 0f; private var b5 = 0f; private var b6 = 0f
    private fun pink(): Float {
        val w = white()
        b0 = 0.99886f * b0 + w * 0.0555179f; b1 = 0.99332f * b1 + w * 0.0750759f; b2 = 0.96900f * b2 + w * 0.1538520f
        b3 = 0.86650f * b3 + w * 0.3104856f; b4 = 0.55000f * b4 + w * 0.5329522f; b5 = -0.7616f * b5 - w * 0.0168980f
        val p = (b0 + b1 + b2 + b3 + b4 + b5 + b6 + w * 0.5362f) * 0.11f
        b6 = w * 0.115926f
        return p
    }
    private var brownS = 0f
    private fun brown(): Float { brownS = (brownS + white() * 0.02f) * 0.998f; return brownS * 3.5f }

    private var t = 0L
    private val dt = 1.0 / sampleRate
    // Filtros de un polo y resonante simple (estado por sonido).
    private var lp = 0f; private var lp2 = 0f; private var hpPrev = 0f; private var hpOut = 0f
    private fun lowpass(x: Float, a: Float): Float { lp += a * (x - lp); return lp }
    private fun highpass(x: Float, a: Float): Float { hpOut = a * (hpOut + x - hpPrev); hpPrev = x; return hpOut }
    private var bpLow = 0f; private var bpBand = 0f
    /** Filtro de variable de estado (pasabanda) con frecuencia variable. */
    private fun bandpass(x: Float, freq: Double, q: Float): Float {
        val f = (2 * sin(PI * freq / sampleRate)).toFloat().coerceAtMost(0.9f)
        bpLow += f * bpBand
        val high = x - bpLow - q * bpBand
        bpBand += f * high
        return bpBand
    }

    // Eventos (gotas, chispas, pájaros, grillos).
    private var evEnv = 0f; private var evDecay = 0.99f; private var evFreq = 0.0; private var evSweep = 0.0; private var evPhase = 0.0
    private var cricketTrain = 0; private var cricketGap = 0; private var cricketPhase = 0.0
    private var gust = 0.5f; private var gustTarget = 0.5f; private var waveRand = 1.0

    private fun next(): Float {
        val time = t * dt; t++
        val v = when (kind) {
            AmbientKind.WHITE_NOISE -> white() * 0.35f
            AmbientKind.PINK_NOISE -> pink() * 0.9f
            AmbientKind.RAIN -> {
                val hiss = highpass(pink(), 0.97f) * 0.8f
                if (chance(0.0009f)) { evEnv = 0.5f + (white() + 1f) * 0.25f; evDecay = 0.94f }
                evEnv *= evDecay
                hiss + white() * evEnv * 0.35f + lowpass(brown(), 0.05f) * 0.15f
            }
            AmbientKind.OCEAN -> {
                // Olas: envolvente lenta (≈ 9 s) con variación entre olas.
                val phase = (time / 9.0 * waveRand) % 1.0
                if (phase < 0.0005) waveRand = 0.85 + (white() + 1f) * 0.15
                val swell = (0.25 + 0.75 * sin(PI * phase).let { it * it }).toFloat()
                lowpass(pink(), 0.08f + 0.25f * swell) * swell * 1.6f
            }
            AmbientKind.WIND -> {
                if (t % 2205L == 0L) gustTarget = 0.25f + (white() + 1f) * 0.375f
                gust += (gustTarget - gust) * 0.00008f
                bandpass(brown() + white() * 0.15f, 250.0 + 600.0 * gust, 0.35f) * (0.6f + gust) * 1.4f
            }
            AmbientKind.RIVER -> {
                val base = bandpass(pink(), 900.0 + 300.0 * sin(2 * PI * 0.13 * time), 0.6f) * 1.6f
                base * (0.8f + 0.2f * sin(2 * PI * 3.1 * time + sin(2 * PI * 0.7 * time) * 2).toFloat()) + lowpass(brown(), 0.02f) * 0.2f
            }
            AmbientKind.FIREPLACE -> {
                val rumble = lowpass(brown(), 0.03f) * 0.9f
                if (chance(0.0006f)) { evEnv = 0.6f + (white() + 1f) * 0.2f; evDecay = 0.80f + (white() + 1f) * 0.06f }
                evEnv *= evDecay
                rumble + highpass(white(), 0.6f) * evEnv * 0.8f + pink() * 0.05f
            }
            AmbientKind.FOREST -> {
                val air = lowpass(pink(), 0.04f) * 0.5f
                if (evEnv < 0.001f && chance(0.00004f)) { evEnv = 0.25f; evFreq = 2600.0 + (white() + 1f) * 900.0; evSweep = (white() * 3000.0); evPhase = 0.0 }
                var bird = 0f
                if (evEnv > 0.001f) {
                    evFreq += evSweep * dt; evPhase += 2 * PI * evFreq * dt
                    bird = sin(evPhase).toFloat() * evEnv * (0.5f + 0.5f * sin(2 * PI * 28 * time).toFloat())
                    evEnv *= 0.99985f
                }
                air + bird
            }
            AmbientKind.NIGHT -> {
                val dark = lowpass(brown(), 0.02f) * 0.5f + lowpass2(pink(), 0.03f) * 0.2f
                // Grillos: trenes de pulsos a ~4,5 kHz.
                var cricket = 0f
                if (cricketTrain > 0) {
                    cricketPhase += 2 * PI * 4500.0 * dt
                    val inPulse = (t / (sampleRate / 60)) % 2L == 0L
                    if (inPulse) cricket = sin(cricketPhase).toFloat() * 0.06f
                    cricketTrain--
                } else if (cricketGap-- <= 0) {
                    cricketTrain = (sampleRate * (0.15 + (white() + 1f) * 0.1)).toInt()
                    cricketGap = (sampleRate * (0.4 + (white() + 1f) * 0.9)).toInt()
                }
                dark + cricket
            }
        }
        // Limitador suave: nunca supera ±1.
        return tanh(v.toDouble()).toFloat()
    }

    private fun lowpass2(x: Float, a: Float): Float { lp2 += a * (x - lp2); return lp2 }

    /** Nivelación por sonido (medida: todos quedan cerca de −18 dBFS de media, para que cambiar de sonido no sobresalte). */
    private val level = when (kind) {
        AmbientKind.FIREPLACE -> 0.31f; AmbientKind.NIGHT -> 0.5f; AmbientKind.FOREST -> 1.8f; AmbientKind.WIND -> 0.68f
        AmbientKind.OCEAN, AmbientKind.PINK_NOISE, AmbientKind.RIVER -> 0.82f; AmbientKind.WHITE_NOISE -> 0.71f; AmbientKind.RAIN -> 1f
    }

    fun fill(out: FloatArray, gain: Float = 1f) { val g = level * gain; for (i in out.indices) out[i] = (next() * g).coerceIn(-1f, 1f) }

    companion object {
        /** Nivel RMS de un bloque (para pruebas y medidores). */
        fun rms(x: FloatArray): Double = kotlin.math.sqrt(x.sumOf { (it * it).toDouble() } / x.size.coerceAtLeast(1))
        fun peak(x: FloatArray): Float = x.maxOfOrNull { abs(it) } ?: 0f
    }
}
