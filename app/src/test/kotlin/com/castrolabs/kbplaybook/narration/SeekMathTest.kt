package com.castrolabs.kbplaybook.narration

import org.junit.Assert.assertEquals
import org.junit.Test

class SeekMathTest {
    private val lengths = listOf(100, 300, 100, 500) // total 1000

    @Test
    fun fraccionAFragmento() {
        assertEquals(0, SeekMath.segmentAt(0f, lengths))
        assertEquals(0, SeekMath.segmentAt(0.099f, lengths))
        assertEquals(1, SeekMath.segmentAt(0.1f, lengths))
        assertEquals(2, SeekMath.segmentAt(0.45f, lengths))
        assertEquals(3, SeekMath.segmentAt(0.5f, lengths))
        assertEquals(3, SeekMath.segmentAt(1f, lengths))
        assertEquals(3, SeekMath.segmentAt(7f, lengths)) // fuera de rango: se acota
        assertEquals(0, SeekMath.segmentAt(0.5f, emptyList()))
    }

    @Test
    fun fragmentoAFraccionEsInversa() {
        assertEquals(0f, SeekMath.fractionOfSegment(0, lengths), 1e-6f)
        assertEquals(0.4f, SeekMath.fractionOfSegment(2, lengths), 1e-6f)
        lengths.indices.forEach { i -> assertEquals(i, SeekMath.segmentAt(SeekMath.fractionOfSegment(i, lengths), lengths)) }
    }

    @Test
    fun audiolibroDeUnArchivo() {
        assertEquals(0 to 30_000L, SeekMath.locate(0.5f, listOf(60_000L), 60_000L))
        assertEquals(0 to 59_999L, SeekMath.locate(1f, listOf(60_000L), 60_000L))
    }

    @Test
    fun audiolibroDeVariosArchivosConDuracionesDesconocidas() {
        // Duraciones reales 10 s y 30 s; la segunda todavía no la informó el reproductor.
        assertEquals(1 to 10_000L, SeekMath.locate(0.5f, listOf(10_000L, null), 40_000L))
        assertEquals(0 to 5_000L, SeekMath.locate(0.125f, listOf(10_000L, null), 40_000L))
        // Sin ninguna conocida: se reparte el total a partes iguales.
        assertEquals(2 to 0L, SeekMath.locate(0.5f, listOf(null, null, null, null), 40_000L))
    }
}
