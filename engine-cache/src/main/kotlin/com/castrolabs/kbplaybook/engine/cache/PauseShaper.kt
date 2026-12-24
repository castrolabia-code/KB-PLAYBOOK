package com.castrolabs.kbplaybook.engine.cache

/**
 * Acorta las pausas que el modelo de voz inventa donde el texto no tiene signos (Fase 9.2).
 *
 * Supertonic hace, en oraciones largas, silencios de 0,3–0,4 s cada pocas palabras aunque no haya comas (medido en CI:
 * PERFORMANCE_REPORT / TEST_REPORT). Se detectan los silencios internos (entre el primer y el último sonido); se dejan
 * intactos los [keep] más largos, que corresponden a los signos de puntuación del texto, y el resto se acorta a
 * [maxMs], conservando la caída y el ataque del sonido a cada lado. No se toca el silencio inicial ni el final.
 */
object PauseShaper {
    const val WINDOW_MS = 10
    /** Amplitud máxima de una ventana para considerarla silencio. */
    const val THRESHOLD = 0.02f
    /** Silencios más cortos que esto son parte del habla (oclusivas, respiración breve): no se tocan. */
    const val MIN_PAUSE_MS = 220
    /** Duración a la que se acorta una pausa sin signo. */
    const val MAX_MS = 120

    data class Result(val samples: FloatArray, val shortened: Int, val removedMs: Long)

    fun shape(pcm: FloatArray, sampleRate: Int, keep: Int, maxMs: Int = MAX_MS): Result {
        val win = (sampleRate * WINDOW_MS / 1000).coerceAtLeast(1)
        val n = pcm.size / win
        if (n < 3) return Result(pcm, 0, 0)
        val loud = BooleanArray(n) { w ->
            var m = 0f
            for (k in w * win until (w + 1) * win) { val a = kotlin.math.abs(pcm[k]); if (a > m) m = a }
            m >= THRESHOLD
        }
        val first = loud.indexOfFirst { it }
        val last = loud.indexOfLast { it }
        if (first < 0 || last <= first) return Result(pcm, 0, 0)
        // Silencios internos [inicio, fin) en ventanas.
        val runs = mutableListOf<IntRange>()
        var k = first
        while (k <= last) {
            if (!loud[k]) {
                val s = k
                while (k <= last && !loud[k]) k++
                if ((k - s) * WINDOW_MS >= MIN_PAUSE_MS) runs += s until k
            } else k++
        }
        if (runs.size <= keep) return Result(pcm, 0, 0)
        val kept = runs.sortedByDescending { it.last - it.first }.take(keep.coerceAtLeast(0)).toSet()
        val maxWin = (maxMs / WINDOW_MS).coerceAtLeast(2)
        val cut = runs.filter { it !in kept }
        // Para cada pausa a acortar se quitan las ventanas centrales, dejando maxWin/2 a cada lado.
        val drop = BooleanArray(n)
        var removed = 0
        for (r in cut) {
            val len = r.last - r.first + 1
            val excess = len - maxWin
            if (excess <= 0) continue
            val from = r.first + maxWin / 2
            for (w in from until from + excess) drop[w] = true
            removed += excess
        }
        if (removed == 0) return Result(pcm, 0, 0)
        val out = FloatArray(pcm.size - removed * win)
        var o = 0
        for (w in 0 until n) if (!drop[w]) { System.arraycopy(pcm, w * win, out, o, win); o += win }
        val tail = pcm.size - n * win
        if (tail > 0) System.arraycopy(pcm, n * win, out, o, tail)
        return Result(out, cut.size, removed.toLong() * WINDOW_MS)
    }

    /** Signos que justifican una pausa dentro del texto (sin contar el final). */
    fun punctuationPauses(text: String): Int {
        val t = text.trimEnd().trimEnd { it in ".!?…»”\"')]" }
        // Los puntos de abreviaturas y números ("Dr.", "3.5") también cuentan: sobra margen, no falta.
        return t.count { it in ",;:—–()…!?.«»" }
    }
}
