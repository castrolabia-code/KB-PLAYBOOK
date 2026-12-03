package com.castrolabs.kbplaybook.engine.text

import org.junit.Assert.assertEquals
import org.junit.Test

class DialogueSplitterTest {
    private fun d(t: String) = SpeechSpan(t, true)
    private fun n(t: String) = SpeechSpan(t, false)

    @Test
    fun rayaConIncisoDelNarrador() {
        assertEquals(
            listOf(d("¿Vamos a seguir leyendo?"), n("preguntó Ana, mientras cerraba la ventana."), d("Bueno.")),
            DialogueSplitter.spans(listOf("—¿Vamos a seguir leyendo? —preguntó Ana, mientras cerraba la ventana. —Bueno."), 0),
        )
    }

    @Test
    fun elEstadoSigueEnElSegmentoSiguienteDelParrafo() {
        val p = listOf("—Hola —dijo Ana—.", "¿Vienes mañana?")
        assertEquals(listOf(d("Hola"), n("dijo Ana.")), DialogueSplitter.spans(p, 0))
        assertEquals(listOf(d("¿Vienes mañana?")), DialogueSplitter.spans(p, 1))
    }

    @Test
    fun rayaEnParrafoNarrativoEsInciso() {
        val t = "Ana —la hermana mayor— llegó tarde."
        assertEquals(listOf(n(t)), DialogueSplitter.spans(listOf(t), 0))
    }

    @Test
    fun comillasBalanceadas() {
        assertEquals(
            listOf(n("Ella dijo"), d("ya voy"), n("y salió.")),
            DialogueSplitter.spans(listOf("Ella dijo «ya voy» y salió."), 0),
        )
        assertEquals(listOf(n("Le dijo:"), d("no.")), DialogueSplitter.spans(listOf("Le dijo: “no”."), 0))
        // Sin raya de cierre, lo que sigue al inciso es del narrador.
        assertEquals(listOf(d("Hola"), n("dijo Ana. ¿Todo bien?")), DialogueSplitter.spans(listOf("—Hola —dijo Ana. ¿Todo bien?"), 0))
    }

    @Test
    fun comillasDesbalanceadasORectasNoSeUsan() {
        val a = "Ella dijo «ya voy y salió."
        assertEquals(listOf(n(a)), DialogueSplitter.spans(listOf(a), 0))
        val b = "Ella dijo \"ya voy\" y salió."
        assertEquals(listOf(n(b)), DialogueSplitter.spans(listOf(b), 0))
    }

    @Test
    fun spansForUsaElParrafoDelPlan() {
        val plan = listOf("Narración previa.", "—Hola —dijo—.", "¿Todo bien?", "Otro párrafo.").mapIndexed { i, t ->
            PreparedSegment(com.castrolabs.kbplaybook.core.model.TextPosition(0, i), paragraphIndex = if (i == 0) 0 else if (i < 3) 1 else 2, text = t)
        }
        assertEquals(listOf(d("¿Todo bien?")), DialogueSplitter.spansFor(plan, 2))
        assertEquals(listOf(n("Otro párrafo.")), DialogueSplitter.spansFor(plan, 3))
    }
}
