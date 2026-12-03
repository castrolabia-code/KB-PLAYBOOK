package com.castrolabs.kbplaybook.service

import androidx.media3.common.Player
import org.junit.Assert.assertTrue
import org.junit.Test

/** El comportamiento en un reproductor real lo cubre MediaSessionTest en el emulador. */
class CommandsListenerTest {
    @Test
    fun reenviaTodosLosAvisosDelReproductor() {
        val missing = Player.Listener::class.java.methods.filter { m ->
            runCatching { CommandsListener::class.java.getDeclaredMethod(m.name, *m.parameterTypes) }.isFailure
        }.map { it.name }
        assertTrue("métodos sin reenviar: $missing", missing.isEmpty())
    }
}
