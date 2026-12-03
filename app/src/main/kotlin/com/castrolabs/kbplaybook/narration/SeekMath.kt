package com.castrolabs.kbplaybook.narration

/**
 * Cálculos puros de la barra de desplazamiento del libro completo (sin Android, probados en JVM).
 * - Narración sintetizada: la posición es proporcional a los caracteres ya leídos (el tiempo se estima igual).
 * - Audiolibro: la posición es tiempo real repartido entre los archivos de audio.
 */
object SeekMath {
    /** Fragmento que contiene la fracción [f] (0..1) del total de caracteres. */
    fun segmentAt(f: Float, lengths: List<Int>): Int {
        if (lengths.isEmpty()) return 0
        val total = lengths.sumOf { it.toLong() }.coerceAtLeast(1)
        val target = (f.coerceIn(0f, 1f) * total).toLong()
        var acc = 0L
        lengths.forEachIndexed { i, len ->
            acc += len
            if (target < acc) return i
        }
        return lengths.lastIndex
    }

    /** Fracción del libro donde empieza el fragmento [index]. */
    fun fractionOfSegment(index: Int, lengths: List<Int>): Float {
        if (lengths.isEmpty()) return 0f
        val total = lengths.sumOf { it.toLong() }.coerceAtLeast(1)
        val before = lengths.take(index.coerceIn(0, lengths.size)).sumOf { it.toLong() }
        return (before.toDouble() / total).toFloat()
    }

    /**
     * Archivo y milisegundo para la fracción [f] de un audiolibro. [durations] tiene la duración de cada archivo
     * (null si todavía no se conoce); las desconocidas se reparten a partes iguales lo que falta de [totalMs].
     */
    fun locate(f: Float, durations: List<Long?>, totalMs: Long): Pair<Int, Long> {
        if (durations.isEmpty()) return 0 to 0L
        val known = durations.filterNotNull().sum()
        val unknown = durations.count { it == null }
        val fill = if (unknown > 0) ((totalMs - known).coerceAtLeast(0) / unknown) else 0L
        val resolved = durations.map { it ?: fill }
        val sum = resolved.sum().coerceAtLeast(1)
        var target = (f.coerceIn(0f, 1f).toDouble() * sum).toLong()
        resolved.forEachIndexed { i, d ->
            if (target < d || i == resolved.lastIndex) return i to target.coerceIn(0, (d - 1).coerceAtLeast(0))
            target -= d
        }
        return resolved.lastIndex to 0L
    }
}
