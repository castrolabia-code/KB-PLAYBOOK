package com.castrolabs.kbplaybook.narration

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceEfficiencyTest {
    private fun m(id: String, rtf: Double, cpu: Double?, mem: Int? = 100, size: Int? = 60) =
        VoiceMeasurement(id, rtf, cpu, 1_000, mem, size, 2, ThermalLevel.NORMAL, ThermalLevel.NORMAL, 15_000, 0)

    @Test
    fun sinMedicionNoHayCategoria() {
        assertNull(VoiceEfficiency.categorize(null, 5))
        assertNull(VoiceEfficiency.immediateOk(null))
    }

    @Test
    fun categoriasSegunLoMedido() {
        assertEquals(EfficiencyCategory.ENERGY_SAVER, VoiceEfficiency.categorize(m("a", 0.2, 0.25), null))
        assertEquals(EfficiencyCategory.INTENSIVE, VoiceEfficiency.categorize(m("b", 0.9, 0.5), 5))
        assertEquals(EfficiencyCategory.INTENSIVE, VoiceEfficiency.categorize(m("c", 0.4, 1.5), null))
        // "Alta calidad" solo con la valoración del usuario, nunca inventada.
        assertEquals(EfficiencyCategory.HIGH_QUALITY, VoiceEfficiency.categorize(m("d", 0.4, 0.6), 4))
        assertEquals(EfficiencyCategory.BALANCED, VoiceEfficiency.categorize(m("d", 0.4, 0.6), null))
        // Motor de Android: su CPU no se puede medir desde la app, así que no recibe categoría de consumo.
        assertNull(VoiceEfficiency.categorize(m(SYSTEM_VOICE_ID, 0.1, null), null))
        assertEquals(EfficiencyCategory.HIGH_QUALITY, VoiceEfficiency.categorize(m(SYSTEM_VOICE_ID, 0.1, null), 5))
    }

    @Test
    fun compatibilidad() {
        assertEquals(true, VoiceEfficiency.immediateOk(m("a", 0.5, 0.4)))
        assertEquals(false, VoiceEfficiency.immediateOk(m("a", 0.8, 0.4)))
        assertEquals(false, VoiceEfficiency.prepareOk(SYSTEM_VOICE_ID))
        assertEquals(true, VoiceEfficiency.prepareOk("supertonic-m1"))
    }

    @Test
    fun ordenConLoNoMedidoAlFinal() {
        val ids = listOf("x", "a", "b", "c")
        val bench = mapOf("a" to m("a", 0.3, 0.9, mem = 300), "b" to m("b", 0.2, 0.2, mem = 50), "c" to m("c", 0.5, 0.5, mem = 120))
        assertEquals(listOf("b", "c", "a", "x"), VoiceEfficiency.sort(ids, VoiceEfficiency.Sort.EFFICIENCY, { it }, { it }, bench, emptyMap()))
        assertEquals(listOf("b", "c", "a", "x"), VoiceEfficiency.sort(ids, VoiceEfficiency.Sort.RESOURCES, { it }, { it }, bench, emptyMap()))
        assertEquals(listOf("c", "a", "x", "b"), VoiceEfficiency.sort(ids, VoiceEfficiency.Sort.NATURALNESS, { it }, { it }, bench, mapOf("c" to 5, "a" to 3)))
    }
}
