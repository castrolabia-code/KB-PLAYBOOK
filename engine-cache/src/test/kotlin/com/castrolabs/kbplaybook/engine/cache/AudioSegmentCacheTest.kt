package com.castrolabs.kbplaybook.engine.cache

import com.castrolabs.kbplaybook.core.model.TextPosition
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AudioSegmentCacheTest {
    private val root: File = Files.createTempDirectory("kbcache").toFile()

    private fun key(book: String = "libro-1", seg: Int = 0, voice: String = "voz-a", params: String = "r1.0") =
        AudioCacheKey(book, AudioCacheKey.textHash("texto $seg"), voice, "m1", params, TextPosition(0, seg))

    private fun writeBytes(n: Int): (File) -> Unit = { it.writeBytes(ByteArray(n) { 1 }) }

    @Test
    fun cambioDeVozOParametrosProduceOtraClave() {
        assertNotEquals(key().fileName(), key(voice = "voz-b").fileName())
        assertNotEquals(key().fileName(), key(params = "r1.5").fileName())
        assertNotEquals(key(seg = 0).fileName(), key(seg = 1).fileName())
        assertEquals(key().fileName(), key().fileName())
    }

    @Test
    fun putYGetAtomicos() {
        val cache = AudioSegmentCache(root, 10_000)
        assertNull(cache.get(key()))
        cache.put(key(), writeBytes(100))
        assertNotNull(cache.get(key()))
        assertTrue(root.walkTopDown().none { it.name.endsWith(".tmp") })
    }

    @Test
    fun productorFallidoNoDejaArchivoValido() {
        val cache = AudioSegmentCache(root, 10_000)
        runCatching { cache.put(key()) { it.writeBytes(ByteArray(10)); error("corte a mitad de síntesis") } }
        assertNull(cache.get(key()))
        assertTrue(root.walkTopDown().none { it.name.endsWith(".tmp") })
    }

    @Test
    fun respetaLimiteLiberandoLoMasViejoYProtegeLibrosFijados() {
        val cache = AudioSegmentCache(root, 1_000)
        cache.pin("fijado")
        cache.put(key(book = "fijado", seg = 0), writeBytes(400))
        val viejo = cache.put(key(book = "otro", seg = 1), writeBytes(400))
        viejo.setLastModified(System.currentTimeMillis() - 60_000)
        cache.put(key(book = "otro", seg = 2), writeBytes(400)) // total 1200 > 1000
        assertTrue(cache.sizeBytes() <= 1_000)
        assertNull(cache.get(key(book = "otro", seg = 1)), "se libera el más viejo")
        assertNotNull(cache.get(key(book = "fijado", seg = 0)), "el libro fijado se conserva")
    }

    @Test
    fun limpiarNoTocaArchivosFueraDeLaCache() {
        val original = File(root.parentFile, "original-${System.nanoTime()}.epub").apply { writeText("libro") }
        val cache = AudioSegmentCache(File(root, "audio"), 10_000)
        cache.put(key(), writeBytes(100))
        cache.clearAll()
        cache.clearBook("../../")
        assertTrue(original.exists(), "nunca se borran originales")
        assertEquals(0, cache.sizeBytes())
        original.delete()
    }

    @Test
    fun idDeLibroMaliciosoNoEscapaDelDirectorio() {
        val cache = AudioSegmentCache(root, 10_000)
        val f = cache.fileFor(key(book = "../../etc/passwd"))
        assertTrue(f.canonicalPath.startsWith(root.canonicalPath))
        assertFalse(f.path.contains(".."))
    }
}

class AudioSegmentCacheCommitTest {
    @Test
    fun commitPublicaYDescartaTemporalesVacios() {
        val root = Files.createTempDirectory("kbcache2").toFile()
        val cache = AudioSegmentCache(root, 10_000)
        val k = AudioCacheKey("b", "h", "v", "m", "p", TextPosition(0, 0))
        val empty = cache.tempFileFor(k).apply { writeBytes(ByteArray(0)) }
        runCatching { cache.commit(k, empty) }
        assertNull(cache.get(k))
        val tmp = cache.tempFileFor(k).apply { writeBytes(ByteArray(10)) }
        cache.commit(k, tmp)
        assertNotNull(cache.get(k))
        assertFalse(tmp.exists())
    }
}
