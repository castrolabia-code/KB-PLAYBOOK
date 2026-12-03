package com.castrolabs.kbplaybook.narration

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class PronunciationStoreTest {
    private class Recorder : SegmentSynthesizer {
        override val voiceKey = "v"
        override val modelVersion = "m1"
        var last = ""
        override suspend fun synthesize(text: String, target: File, trailingSilenceMs: Int): Result<Long> { last = text; return Result.success(0) }
    }

    @Test
    fun guardaRecargaYBorraReglas() {
        val f = File(Files.createTempDirectory("pd").toFile(), "pronunciation.tsv")
        val s = PronunciationStore(f)
        assertTrue(s.put("Cap.", "capítulo"))
        assertTrue(s.put("cap.", "capítulo número")) // reemplaza la misma palabra
        assertTrue(s.put("Sr.", "señor"))
        assertFalse(s.put("  ", "nada"))
        val again = PronunciationStore(f)
        assertEquals(2, again.dictionary.value.entries.size)
        assertEquals("El señor leyó el capítulo número 2.", again.dictionary.value.apply("El Sr. leyó el Cap. 2."))
        again.remove("SR.")
        assertEquals(1, PronunciationStore(f).dictionary.value.entries.size)
    }

    @Test
    fun elEnvoltorioAplicaReglasYCambiaLaClave(): Unit = runBlocking {
        val f = File(Files.createTempDirectory("pd").toFile(), "pronunciation.tsv")
        val s = PronunciationStore(f)
        val inner = Recorder()
        assertSame(inner, PronouncingSynthesizer.wrap(inner, s.dictionary.value)) // sin reglas: mismas claves de caché
        s.put("pág.", "página")
        val w1 = PronouncingSynthesizer.wrap(inner, s.dictionary.value)
        w1.synthesize("Ver pág. 4", File("x"), 0)
        assertEquals("Ver página 4", inner.last)
        s.put("pág.", "páginas")
        assertNotEquals(w1.modelVersion, PronouncingSynthesizer.wrap(inner, s.dictionary.value).modelVersion)
    }
}
