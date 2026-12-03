package com.castrolabs.kbplaybook

import com.castrolabs.kbplaybook.extras.VoiceCommand
import com.castrolabs.kbplaybook.extras.VoiceCommandParser.parse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class VoiceCommandParserTest {
    @Test fun basicas() {
        assertEquals(VoiceCommand.Pause, parse("Pausa"))
        assertEquals(VoiceCommand.Pause, parse("pausar la lectura"))
        assertEquals(VoiceCommand.Play, parse("Continuar"))
        assertEquals(VoiceCommand.Play, parse("dale"))
        assertEquals(VoiceCommand.NextChapter, parse("Siguiente capítulo"))
        assertEquals(VoiceCommand.PreviousChapter, parse("capítulo anterior"))
        assertEquals(VoiceCommand.Bookmark, parse("agregar un marcador"))
        assertEquals(VoiceCommand.WhereAmI, parse("¿Dónde estoy?"))
    }

    @Test fun conNumeros() {
        assertEquals(VoiceCommand.Rewind(30), parse("retroceder treinta segundos"))
        assertEquals(VoiceCommand.Rewind(15), parse("volver 15 segundos"))
        assertEquals(VoiceCommand.Rewind(120), parse("retroceder dos minutos"))
        assertEquals(VoiceCommand.Forward(30), parse("adelantar"))
        assertEquals(VoiceCommand.GoToChapter(7), parse("ir al capítulo 7"))
        assertEquals(VoiceCommand.GoToChapter(3), parse("capítulo tres"))
        assertEquals(VoiceCommand.Speed(1.5f), parse("velocidad 1,5"))
        assertEquals(VoiceCommand.Speed(1.5f), parse("velocidad uno coma cinco"))
        assertEquals(VoiceCommand.SleepMinutes(45), parse("temporizador de cuarenta y cinco minutos"))
        assertEquals(VoiceCommand.SleepMinutes(60), parse("apagar en una hora"))
        assertEquals(VoiceCommand.SleepEndOfChapter, parse("dormir al terminar el capítulo"))
        assertEquals(VoiceCommand.CancelSleep, parse("cancelar temporizador"))
    }

    @Test fun ingles() {
        assertEquals(VoiceCommand.Pause, parse("pause"))
        assertEquals(VoiceCommand.NextChapter, parse("next chapter"))
        assertEquals(VoiceCommand.Rewind(10), parse("rewind 10 seconds"))
        assertEquals(VoiceCommand.Speed(2f), parse("speed 2"))
    }

    @Test fun desconocidasYAlternativas() {
        assertNull(parse("qué lindo día"))
        assertNull(parse(""))
        assertEquals(VoiceCommand.Pause, com.castrolabs.kbplaybook.extras.VoiceCommandParser.parse(listOf("qué lindo", "pausa")))
        assertNull(parse("velocidad 9")) // fuera de rango
    }
}
