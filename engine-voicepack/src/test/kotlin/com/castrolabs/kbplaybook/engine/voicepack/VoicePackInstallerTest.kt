package com.castrolabs.kbplaybook.engine.voicepack

import com.sun.net.httpserver.HttpServer
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.URL
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VoicePackInstallerTest {
    private val tmp: File = Files.createTempDirectory("voicepack").toFile()
    private var server: HttpServer? = null

    @AfterTest
    fun cleanup() { server?.stop(0); tmp.deleteRecursively() }

    private fun tarBz2(entries: List<Pair<String, ByteArray?>>, symlink: Pair<String, String>? = null): File {
        val f = File(tmp, "pack-${System.nanoTime()}.tar.bz2")
        TarArchiveOutputStream(BZip2CompressorOutputStream(f.outputStream())).use { tar ->
            tar.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
            for ((name, data) in entries) {
                val e = TarArchiveEntry(name)
                if (data != null) e.size = data.size.toLong()
                tar.putArchiveEntry(e); data?.let { tar.write(it) }; tar.closeArchiveEntry()
            }
            symlink?.let { (name, target) ->
                val e = TarArchiveEntry(name, TarArchiveEntry.LF_SYMLINK); e.linkName = target
                tar.putArchiveEntry(e); tar.closeArchiveEntry()
            }
        }
        return f
    }

    private fun packFor(archive: File, url: String = "https://example.invalid/p.tar.bz2") = VoicePack(
        id = "test-pack", family = ModelFamily.VITS_PIPER, url = url,
        sha256 = VoicePackInstaller.sha256(archive), sizeBytes = archive.length(),
        rootDir = "root", modelFile = "m.onnx", sampleRate = 22_050, license = "test",
        licenseSource = "test", commercialUse = CommercialUse.ALLOWED, attribution = "", modelVersion = "v1", approxRamMb = 1,
    )

    private fun installer() = VoicePackInstaller(File(tmp, "voices"), File(tmp, "dl"))

    @Test
    fun instalaDesdeArchivoVerificado() {
        val archive = tarBz2(listOf("root/" to null, "root/m.onnx" to ByteArray(10), "root/tokens.txt" to "a 1".toByteArray()))
        val pack = packFor(archive)
        val inst = installer()
        val dir = inst.installFromArchive(pack, archive)
        assertTrue(File(dir, "m.onnx").isFile)
        assertTrue(inst.isInstalled(pack))
        inst.uninstall(pack)
        assertFalse(inst.isInstalled(pack))
    }

    @Test
    fun rechazaHashIncorrecto() {
        val archive = tarBz2(listOf("root/m.onnx" to ByteArray(10)))
        val pack = packFor(archive).copy(sha256 = "00".repeat(32))
        assertFailsWith<VoicePackException> { installer().installFromArchive(pack, archive) }
        assertFalse(installer().isInstalled(pack))
    }

    @Test
    fun rechazaPathTraversal() {
        val archive = tarBz2(listOf("root/m.onnx" to ByteArray(1), "root/../../escape.txt" to ByteArray(1)))
        assertFailsWith<VoicePackException> { installer().installFromArchive(packFor(archive), archive) }
        assertFalse(File(tmp, "escape.txt").exists())
    }

    @Test
    fun rechazaEnlacesSimbolicos() {
        val archive = tarBz2(listOf("root/m.onnx" to ByteArray(1)), symlink = "root/link" to "/etc/passwd")
        assertFailsWith<VoicePackException> { installer().installFromArchive(packFor(archive), archive) }
    }

    @Test
    fun limitaTamanoDescomprimido() {
        val archive = tarBz2(listOf("root/m.onnx" to ByteArray(200_000)))
        val inst = VoicePackInstaller(File(tmp, "voices"), File(tmp, "dl"), maxExtractedBytes = 100_000)
        assertFailsWith<VoicePackException> { inst.installFromArchive(packFor(archive), archive) }
    }

    @Test
    fun safeResolveBloqueaRutasAbsolutas() {
        val dest = File(tmp, "d").canonicalFile
        assertFailsWith<VoicePackException> { VoicePackInstaller.safeResolve(dest, "/etc/passwd") }
        assertFailsWith<VoicePackException> { VoicePackInstaller.safeResolve(dest, "a/../../b") }
        assertEquals(File(dest, "a/b").canonicalFile, VoicePackInstaller.safeResolve(dest, "a/./b"))
    }

    @Test
    fun descargaReanudaConRangeTrasCorte() {
        val archive = tarBz2(listOf("root/m.onnx" to ByteArray(300_000) { (it % 251).toByte() }))
        val bytes = archive.readBytes()
        val requests = AtomicInteger()
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/p.tar.bz2") { ex ->
                val n = requests.incrementAndGet()
                val range = ex.requestHeaders.getFirst("Range")
                if (range == null) {
                    // Primera petición: se corta a la mitad.
                    ex.sendResponseHeaders(200, bytes.size.toLong())
                    ex.responseBody.write(bytes, 0, bytes.size / 2)
                    ex.close()
                } else {
                    val start = range.removePrefix("bytes=").removeSuffix("-").toInt()
                    ex.responseHeaders.add("Content-Range", "bytes $start-${bytes.size - 1}/${bytes.size}")
                    ex.sendResponseHeaders(206, (bytes.size - start).toLong())
                    ex.responseBody.write(bytes, start, bytes.size - start)
                    ex.close()
                }
                check(n <= 3)
            }
            start()
        }
        val port = server!!.address.port
        val pack = packFor(archive)
        val inst = VoicePackInstaller(File(tmp, "voices"), File(tmp, "dl")) { url ->
            // La URL del catálogo es HTTPS; en la prueba se redirige al servidor local.
            URL("http://127.0.0.1:$port${url.path}").openConnection() as HttpURLConnection
        }
        inst.install(pack.copy(url = "https://example.invalid/p.tar.bz2"))
        assertTrue(inst.isInstalled(pack))
        assertEquals(2, requests.get(), "una petición cortada y una reanudada")
    }

    @Test
    fun catalogoSinDuplicadosYConPaquetesValidos() {
        assertEquals(VoiceCatalog.packs.size, VoiceCatalog.packs.map { it.id }.toSet().size)
        assertEquals(VoiceCatalog.voices.size, VoiceCatalog.voices.map { it.id }.toSet().size)
        VoiceCatalog.voices.forEach { v -> assertTrue(VoiceCatalog.pack(v.packId) != null, "paquete de ${v.id}") }
        VoiceCatalog.packs.forEach {
            // Sin URL solo los paquetes no publicados, que se instalan desde un archivo (kb-myvoice-es, D-030).
            assertTrue(it.url.startsWith("https://") || (it.url.isEmpty() && it.id == "kb-myvoice-es"))
            assertEquals(64, it.sha256.length)
            assertTrue(it.sizeBytes > 0)
        }
    }
}
