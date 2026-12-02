package com.castrolabs.kbplaybook.engine.documents

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipFile

/**
 * Lectura de ZIP (EPUB, DOCX) con límites de seguridad. Nunca extrae a disco: lee entradas en memoria
 * por nombre, así que no hay riesgo de path traversal; además se rechazan nombres sospechosos.
 */
class SafeZip(file: File, private val limits: Limits = Limits()) : AutoCloseable {

    data class Limits(
        val maxEntries: Int = 10_000,
        val maxEntryBytes: Long = 64L * 1024 * 1024,
        val maxTotalBytes: Long = 512L * 1024 * 1024,
        /** Relación de compresión máxima por entrada (protección ante bombas de compresión). */
        val maxRatio: Long = 200,
    )

    private val zip: ZipFile = try {
        ZipFile(file)
    } catch (e: ZipException) {
        throw DocumentException(DocumentError.CORRUPT, "ZIP dañado: ${e.message}", e)
    }
    private var totalRead = 0L
    private val byName: Map<String, ZipEntry>

    init {
        val entries = zip.entries().asSequence().toList()
        if (entries.size > limits.maxEntries) throw DocumentException(DocumentError.TOO_LARGE, "Demasiadas entradas (${entries.size})")
        byName = entries.associateBy { it.name }
    }

    val names: Set<String> get() = byName.keys

    fun exists(name: String) = byName.containsKey(normalize(name))

    fun readBytes(name: String): ByteArray {
        val n = normalize(name)
        val entry = byName[n] ?: throw DocumentException(DocumentError.CORRUPT, "Falta la entrada $n")
        if (n.contains("..") || n.startsWith("/")) throw DocumentException(DocumentError.CORRUPT, "Nombre de entrada inválido: $n")
        val declared = entry.size
        if (declared > limits.maxEntryBytes) throw DocumentException(DocumentError.TOO_LARGE, "Entrada demasiado grande: $n")
        val bytes = zip.getInputStream(entry).use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(64 * 1024)
            var read = 0L
            while (true) {
                val k = input.read(buf)
                if (k < 0) break
                read += k
                if (read > limits.maxEntryBytes) throw DocumentException(DocumentError.TOO_LARGE, "Entrada demasiado grande: $n")
                val compressed = entry.compressedSize.coerceAtLeast(1)
                if (read > 1_000_000 && read / compressed > limits.maxRatio) {
                    throw DocumentException(DocumentError.TOO_LARGE, "Compresión sospechosa en $n")
                }
                out.write(buf, 0, k)
            }
            out.toByteArray()
        }
        totalRead += bytes.size
        if (totalRead > limits.maxTotalBytes) throw DocumentException(DocumentError.TOO_LARGE, "El documento supera el tamaño permitido")
        return bytes
    }

    fun readText(name: String): String = String(readBytes(name), Charsets.UTF_8).removePrefix("﻿")

    override fun close() = zip.close()

    companion object {
        /** Resuelve [href] (posiblemente relativo y con %XX) respecto de la carpeta de [base]. */
        fun resolve(base: String, href: String): String {
            val clean = java.net.URLDecoder.decode(href.substringBefore('#').replace("+", "%2B"), "UTF-8")
            val dir = base.substringBeforeLast('/', "")
            val parts = (if (dir.isEmpty()) clean else "$dir/$clean").split('/')
            val stack = ArrayDeque<String>()
            for (p in parts) when (p) {
                "", "." -> Unit
                ".." -> if (stack.isNotEmpty()) stack.removeLast()
                else -> stack.addLast(p)
            }
            return stack.joinToString("/")
        }

        fun normalize(name: String) = name.removePrefix("./")
    }
}
