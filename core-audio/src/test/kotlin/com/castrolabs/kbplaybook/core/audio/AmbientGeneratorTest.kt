package com.castrolabs.kbplaybook.core.audio

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertTrue

class AmbientGeneratorTest {
    private fun render(kind: AmbientKind, seconds: Int = 10, seed: Long = 42L): FloatArray {
        val g = AmbientGenerator(kind, 22_050, seed)
        val out = FloatArray(22_050 * seconds)
        val block = FloatArray(1024)
        var i = 0
        while (i < out.size) { g.fill(block); val n = minOf(block.size, out.size - i); System.arraycopy(block, 0, out, i, n); i += n }
        return out
    }

    @Test fun todosSuenanSinSaturarNiValoresInvalidos() {
        for (k in AmbientKind.entries) {
            val x = render(k)
            assertTrue(x.none { it.isNaN() || it.isInfinite() }, "$k tiene valores inválidos")
            assertTrue(AmbientGenerator.peak(x) <= 1f, "$k supera ±1")
            val rms = AmbientGenerator.rms(x)
            assertTrue(rms in 0.005..0.7, "$k RMS fuera de rango: $rms")
            val mean = x.average()
            assertTrue(kotlin.math.abs(mean) < 0.1, "$k con continua: $mean")
        }
    }

    @Test fun deterministaConLaMismaSemilla() {
        assertContentEquals(render(AmbientKind.RAIN, 1, 7), render(AmbientKind.RAIN, 1, 7))
    }

    @Test fun noSeRepiteEnBucle() {
        // Un bucle grabado se repetiría: aquí el segundo 1 y el segundo 9 son distintos.
        val x = render(AmbientKind.OCEAN, 10)
        val a = x.copyOfRange(22_050, 22_050 * 2); val b = x.copyOfRange(22_050 * 9, 22_050 * 10)
        assertTrue(!a.contentEquals(b))
    }
}

/** Exporta 20 s de cada sonido como WAV si se define KB_AMBIENT_OUT (solo para escucharlos al desarrollar). */
class AmbientSamplesExport {
    @Test fun exportar() {
        val dir = System.getenv("KB_AMBIENT_OUT") ?: return
        java.io.File(dir).mkdirs()
        for (k in AmbientKind.entries) {
            val g = AmbientGenerator(k, 22_050, 2026L)
            val x = FloatArray(22_050 * 20).also { g.fill(it, 0.9f) }
            val pcm = java.nio.ByteBuffer.allocate(x.size * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            x.forEach { pcm.putShort((it * 32767).toInt().toShort()) }
            val h = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            h.put("RIFF".toByteArray()).putInt(36 + pcm.capacity()).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
                .putInt(22_050).putInt(44_100).putShort(2).putShort(16).put("data".toByteArray()).putInt(pcm.capacity())
            java.io.File(dir, "${k.name.lowercase()}.wav").writeBytes(h.array() + pcm.array())
        }
    }
}
