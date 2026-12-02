package com.castrolabs.kbplaybook.engine.voicepack

import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Properties

/** Progreso de instalación de un paquete de voz. */
sealed interface InstallProgress {
    data class Downloading(val bytes: Long, val total: Long) : InstallProgress
    data object Verifying : InstallProgress
    data class Extracting(val entries: Int) : InstallProgress
    data class Installed(val dir: File) : InstallProgress
}

class VoicePackException(message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * Descarga, verifica e instala paquetes de voz.
 *
 * Seguridad:
 * - Solo HTTPS y solo URL del catálogo; el SHA-256 se verifica antes de descomprimir.
 * - Extracción con normalización de rutas: rechaza `..`, rutas absolutas y enlaces.
 * - Límites de tamaño descomprimido y de cantidad de entradas (protección ante bombas de compresión).
 * - Nunca se ejecuta código descargado: solo modelos y datos.
 * - Descarga reanudable con `Range` sobre un archivo `.part`.
 */
class VoicePackInstaller(
    private val voicesRoot: File,
    private val downloadsDir: File,
    private val maxExtractedBytes: Long = 2L * 1024 * 1024 * 1024,
    private val maxEntries: Int = 20_000,
    private val openConnection: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
) {
    init {
        voicesRoot.mkdirs(); downloadsDir.mkdirs()
    }

    fun installDir(pack: VoicePack): File = File(voicesRoot, pack.id)

    fun isInstalled(pack: VoicePack): Boolean {
        val marker = File(installDir(pack), MARKER)
        if (!marker.isFile) return false
        val props = Properties().apply { marker.inputStream().use { load(it) } }
        return props.getProperty("sha256") == pack.sha256 && File(installDir(pack), pack.modelFile).isFile
    }

    fun uninstall(pack: VoicePack) {
        installDir(pack).deleteRecursively()
        partFile(pack).delete()
    }

    /** Bytes ya descargados de una descarga interrumpida. */
    fun partialBytes(pack: VoicePack): Long = partFile(pack).let { if (it.isFile) it.length() else 0L }

    /** Instala desde la red. Bloqueante: llamar desde un hilo de E/S. Cancelable con [isCancelled]. */
    fun install(
        pack: VoicePack,
        onProgress: (InstallProgress) -> Unit = {},
        isCancelled: () -> Boolean = { false },
    ): File {
        require(pack.url.startsWith("https://")) { "Solo se permiten descargas HTTPS" }
        if (isInstalled(pack)) return installDir(pack).also { onProgress(InstallProgress.Installed(it)) }
        val archive = download(pack, onProgress, isCancelled)
        return installFromArchive(pack, archive, onProgress, isCancelled).also { archive.delete() }
    }

    /** Instala desde un archivo ya descargado (p. ej. importado por el usuario). Verifica el hash. */
    fun installFromArchive(
        pack: VoicePack,
        archive: File,
        onProgress: (InstallProgress) -> Unit = {},
        isCancelled: () -> Boolean = { false },
    ): File {
        onProgress(InstallProgress.Verifying)
        val actual = sha256(archive)
        if (!actual.equals(pack.sha256, ignoreCase = true)) {
            archive.delete()
            throw VoicePackException("Integridad fallida: SHA-256 esperado ${pack.sha256}, obtenido $actual")
        }
        val staging = File(voicesRoot, ".${pack.id}.staging").apply { deleteRecursively(); mkdirs() }
        try {
            extractTarBz2(archive, staging, onProgress, isCancelled)
            val root = File(staging, pack.rootDir)
            if (!File(root, pack.modelFile).isFile) throw VoicePackException("El paquete no contiene ${pack.modelFile}")
            Properties().apply {
                setProperty("id", pack.id); setProperty("sha256", pack.sha256)
                setProperty("modelVersion", pack.modelVersion)
                File(root, MARKER).outputStream().use { store(it, "KB-PLAYBOOK voice pack") }
            }
            val target = installDir(pack)
            target.deleteRecursively()
            if (!root.renameTo(target)) throw VoicePackException("No se pudo activar el paquete")
            onProgress(InstallProgress.Installed(target))
            return target
        } finally {
            staging.deleteRecursively()
        }
    }

    private fun download(pack: VoicePack, onProgress: (InstallProgress) -> Unit, isCancelled: () -> Boolean): File {
        val part = partFile(pack)
        var attempt = 0
        while (true) {
            try {
                downloadOnce(pack, part, onProgress, isCancelled)
                return part
            } catch (e: IOException) {
                if (isCancelled() || ++attempt >= MAX_ATTEMPTS) throw VoicePackException("Descarga fallida: ${e.message}", e)
                Thread.sleep(1_000L * attempt)
            }
        }
    }

    private fun downloadOnce(pack: VoicePack, part: File, onProgress: (InstallProgress) -> Unit, isCancelled: () -> Boolean) {
        val existing = if (part.isFile) part.length() else 0L
        if (existing == pack.sizeBytes) return
        if (existing > pack.sizeBytes) part.delete()
        var url = URL(pack.url)
        var conn: HttpURLConnection
        var redirects = 0
        while (true) {
            conn = openConnection(url).apply {
                instanceFollowRedirects = false
                connectTimeout = 20_000; readTimeout = 30_000
                setRequestProperty("User-Agent", "KB-PLAYBOOK")
                if (part.isFile && part.length() > 0) setRequestProperty("Range", "bytes=${part.length()}-")
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val loc = conn.getHeaderField("Location") ?: throw IOException("Redirección sin destino")
                val next = URL(url, loc)
                conn.disconnect()
                if (next.protocol != "https") throw IOException("Redirección no segura")
                if (++redirects > 5) throw IOException("Demasiadas redirecciones")
                url = next
                continue
            }
            break
        }
        conn.use { c ->
            val append = c.responseCode == 206
            if (c.responseCode != 200 && !append) throw IOException("HTTP ${c.responseCode}")
            if (!append) part.delete()
            var bytes = if (append) part.length() else 0L
            c.inputStream.use { input ->
                FileOutputStream(part, append).use { out ->
                    val buf = ByteArray(64 * 1024)
                    var lastReport = 0L
                    while (true) {
                        if (isCancelled()) throw VoicePackException("Descarga cancelada")
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        bytes += n
                        if (bytes > pack.sizeBytes) throw VoicePackException("El archivo supera el tamaño esperado")
                        if (bytes - lastReport > 512 * 1024) { onProgress(InstallProgress.Downloading(bytes, pack.sizeBytes)); lastReport = bytes }
                    }
                }
            }
            onProgress(InstallProgress.Downloading(bytes, pack.sizeBytes))
            if (bytes != pack.sizeBytes) throw IOException("Descarga incompleta: $bytes de ${pack.sizeBytes}")
        }
    }

    private inline fun <T> HttpURLConnection.use(block: (HttpURLConnection) -> T): T =
        try { block(this) } finally { disconnect() }

    private fun partFile(pack: VoicePack) = File(downloadsDir, pack.id + ".tar.bz2.part")

    internal fun extractTarBz2(archive: File, dest: File, onProgress: (InstallProgress) -> Unit, isCancelled: () -> Boolean) {
        val destCanonical = dest.canonicalFile
        var total = 0L
        var entries = 0
        TarArchiveInputStream(BZip2CompressorInputStream(BufferedInputStream(FileInputStream(archive), 256 * 1024))).use { tar ->
            while (true) {
                val entry = tar.nextEntry ?: break
                if (isCancelled()) throw VoicePackException("Instalación cancelada")
                if (++entries > maxEntries) throw VoicePackException("Demasiadas entradas en el paquete")
                if (entry.isSymbolicLink || entry.isLink) throw VoicePackException("Enlace no permitido: ${entry.name}")
                val out = safeResolve(destCanonical, entry.name)
                if (entry.isDirectory) { out.mkdirs(); continue }
                if (!entry.isFile) continue
                out.parentFile.mkdirs()
                total += copyLimited(tar, out, maxExtractedBytes - total)
                if (entries % 50 == 0) onProgress(InstallProgress.Extracting(entries))
            }
        }
    }

    private fun copyLimited(input: InputStream, out: File, remaining: Long): Long {
        var written = 0L
        FileOutputStream(out).use { o ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                written += n
                if (written > remaining) throw VoicePackException("El paquete supera el tamaño descomprimido permitido")
                o.write(buf, 0, n)
            }
        }
        return written
    }

    companion object {
        const val MARKER = "kbplaybook-pack.properties"
        private const val MAX_ATTEMPTS = 4

        /** Resuelve [name] dentro de [destCanonical] o falla si intenta salir (path traversal). */
        fun safeResolve(destCanonical: File, name: String): File {
            if (name.startsWith("/") || name.startsWith("\\") || name.contains('\u0000')) {
                throw VoicePackException("Ruta absoluta no permitida: $name")
            }
            val f = File(destCanonical, name).canonicalFile
            if (f != destCanonical && !f.path.startsWith(destCanonical.path + File.separator)) {
                throw VoicePackException("Ruta fuera del destino: $name")
            }
            return f
        }

        fun sha256(file: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { input ->
                val buf = ByteArray(256 * 1024)
                while (true) { val n = input.read(buf); if (n < 0) break; md.update(buf, 0, n) }
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
