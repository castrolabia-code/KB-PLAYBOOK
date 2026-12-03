package com.castrolabs.kbplaybook.myvoice

import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * Prepara el archivo del modelo que elige el usuario. Acepta el `.tar.bz2` o el `.zip` que GitHub entrega al bajar
 * el artefacto de CI (que lo contiene). No verifica nada: el instalador comprueba el SHA-256 del catálogo después.
 */
object PackArchive {
    /** Copia el `.tar.bz2` a [dest]. Falla si supera [maxBytes] o si un .zip no contiene ningún `.tar.bz2`. */
    fun extract(input: InputStream, dest: File, maxBytes: Long): Long {
        val buf = BufferedInputStream(input)
        buf.mark(4)
        val head = ByteArray(4).also { var n = 0; while (n < 4) { val r = buf.read(it, n, 4 - n); if (r < 0) break; n += r } }
        buf.reset()
        val isZip = head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte() && head[2] == 3.toByte() && head[3] == 4.toByte()
        if (!isZip) return copy(buf, dest, maxBytes)
        val zip = ZipInputStream(buf)
        while (true) {
            val e = zip.nextEntry ?: throw IOException("El .zip no contiene un paquete .tar.bz2")
            if (!e.isDirectory && e.name.endsWith(".tar.bz2")) return copy(zip, dest, maxBytes)
        }
    }

    private fun copy(input: InputStream, dest: File, maxBytes: Long): Long {
        var total = 0L
        dest.outputStream().use { out ->
            val b = ByteArray(1 shl 16)
            while (true) {
                val r = input.read(b)
                if (r < 0) break
                total += r
                if (total > maxBytes) throw IOException("El archivo es más grande que el paquete esperado")
                out.write(b, 0, r)
            }
        }
        return total
    }
}
