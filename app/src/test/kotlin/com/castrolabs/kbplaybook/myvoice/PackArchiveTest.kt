package com.castrolabs.kbplaybook.myvoice

import org.junit.Assert.assertArrayEquals
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Contenido sintético: solo se comprueba que el paquete se copia o se saca del .zip sin cambios. */
class PackArchiveTest {
    private val payload = ByteArray(200_000) { (it * 31 % 251).toByte() }

    private fun zip(vararg entries: Pair<String, ByteArray>) = ByteArrayOutputStream().also { bo ->
        ZipOutputStream(bo).use { z -> entries.forEach { (n, b) -> z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() } }
    }.toByteArray()

    private fun tmp() = Files.createTempFile("pack", ".tar.bz2").toFile()

    @Test
    fun copiaElTarBz2Directo() {
        val out = tmp()
        PackArchive.extract(payload.inputStream(), out, 1_000_000)
        assertArrayEquals(payload, out.readBytes())
    }

    @Test
    fun sacaElPaqueteDelZipDeGithub() {
        val out = tmp()
        val z = zip("kb-myvoice-es.tar.bz2.sha256" to "abc".toByteArray(), "kb-myvoice-es.tar.bz2" to payload)
        PackArchive.extract(z.inputStream(), out, 1_000_000)
        assertArrayEquals(payload, out.readBytes())
    }

    @Test(expected = IOException::class)
    fun zipSinPaqueteFalla() {
        PackArchive.extract(zip("otro.txt" to payload).inputStream(), tmp(), 1_000_000)
    }

    @Test(expected = IOException::class)
    fun archivoDemasiadoGrandeFalla() {
        PackArchive.extract(payload.inputStream(), tmp(), 1_000)
    }
}
