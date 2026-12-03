package com.castrolabs.kbplaybook.extras

import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cifrado de respaldos con contraseña: PBKDF2-HMAC-SHA256 (210 000 iteraciones, sal de 16 bytes) → clave AES-256;
 * el contenido se cifra en bloques de 1 MiB con AES-GCM (nonce = prefijo aleatorio + número de bloque, y el número
 * y la marca de último bloque como datos autenticados), así se puede restaurar sin cargar todo en memoria y
 * cualquier bloque alterado, reordenado o truncado se detecta.
 *
 * Formato: "KBBK" · versión(1) · sal(16) · prefijo(8) · iteraciones(4) · bloques [longitud(4) · cifrado+tag].
 */
object BackupCrypto {
    val MAGIC = byteArrayOf('K'.code.toByte(), 'B'.code.toByte(), 'B'.code.toByte(), 'K'.code.toByte())
    private const val VERSION: Byte = 1
    private const val ITERATIONS = 210_000
    const val CHUNK = 1 shl 20
    private const val TAG_BITS = 128

    class WrongPasswordException : Exception("contraseña incorrecta o respaldo dañado")

    private fun key(password: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, iterations, 256)
        try {
            return SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
        } finally { spec.clearPassword() }
    }

    private fun nonce(prefix: ByteArray, index: Long): ByteArray = ByteBuffer.allocate(12).put(prefix).putInt(index.toInt()).array()
    private fun aad(index: Long, last: Boolean): ByteArray = ByteBuffer.allocate(9).putLong(index).put(if (last) 1 else 0).array()

    /** Flujo que cifra todo lo que se le escribe. Hay que cerrarlo para escribir el último bloque. */
    fun encrypt(out: OutputStream, password: CharArray, iterations: Int = ITERATIONS): OutputStream {
        val rnd = SecureRandom()
        val salt = ByteArray(16).also(rnd::nextBytes)
        val prefix = ByteArray(8).also(rnd::nextBytes)
        val k = key(password, salt, iterations)
        out.write(MAGIC); out.write(VERSION.toInt()); out.write(salt); out.write(prefix)
        out.write(ByteBuffer.allocate(4).putInt(iterations).array())
        return object : OutputStream() {
            private val buf = ByteArrayOutputStream(CHUNK)
            private var index = 0L
            private var closed = false
            private fun emit(last: Boolean) {
                val c = Cipher.getInstance("AES/GCM/NoPadding")
                c.init(Cipher.ENCRYPT_MODE, k, GCMParameterSpec(TAG_BITS, nonce(prefix, index)))
                c.updateAAD(aad(index, last))
                val enc = c.doFinal(buf.toByteArray())
                out.write(ByteBuffer.allocate(4).putInt(enc.size).array()); out.write(enc)
                buf.reset(); index++
            }
            override fun write(b: Int) { buf.write(b); if (buf.size() >= CHUNK) emit(false) }
            override fun write(b: ByteArray, off: Int, len: Int) {
                var o = off; var l = len
                while (l > 0) {
                    val n = minOf(l, CHUNK - buf.size()); buf.write(b, o, n); o += n; l -= n
                    if (buf.size() >= CHUNK) emit(false)
                }
            }
            override fun close() { if (!closed) { closed = true; emit(true); out.close() } }
        }
    }

    /** true si el flujo empieza con la firma de respaldo cifrado (no consume bytes si se usa con mark/reset). */
    fun isEncrypted(head: ByteArray): Boolean = head.size >= 4 && head.copyOf(4).contentEquals(MAGIC)

    /** Descifra; lanza [WrongPasswordException] si la contraseña no corresponde o el archivo fue alterado. */
    fun decrypt(raw: InputStream, password: CharArray): InputStream {
        val input = if (raw.markSupported()) raw else java.io.BufferedInputStream(raw, 64 * 1024)
        val head = input.readExactly(4 + 1 + 16 + 8 + 4)
        require(isEncrypted(head) && head[4] == VERSION) { "formato de respaldo desconocido" }
        val salt = head.copyOfRange(5, 21); val prefix = head.copyOfRange(21, 29)
        val iterations = ByteBuffer.wrap(head, 29, 4).int
        require(iterations in 10_000..5_000_000) { "parámetros inválidos" }
        val k = key(password, salt, iterations)
        return object : InputStream() {
            private var cur = ByteArray(0); private var pos = 0; private var index = 0L; private var done = false
            private fun next(): Boolean {
                if (done) return false
                val lenBytes = input.readNBytesCompat(4)
                if (lenBytes.size < 4) throw WrongPasswordException() // truncado: falta el bloque final
                val len = ByteBuffer.wrap(lenBytes).int
                if (len !in 16..(CHUNK + 16)) throw WrongPasswordException()
                val enc = input.readExactly(len)
                // El último bloque se reconoce porque no le sigue nada; se prueba primero como intermedio.
                input.mark(1)
                val atEnd = input.read() == -1
                input.reset()
                val c = Cipher.getInstance("AES/GCM/NoPadding")
                c.init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(TAG_BITS, nonce(prefix, index)))
                c.updateAAD(aad(index, atEnd))
                cur = try { c.doFinal(enc) } catch (_: AEADBadTagException) { throw WrongPasswordException() }
                pos = 0; index++; done = atEnd
                return true
            }
            override fun read(): Int { while (pos >= cur.size) if (!next()) return -1; return cur[pos++].toInt() and 0xFF }
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                while (pos >= cur.size) if (!next()) return -1
                val n = minOf(len, cur.size - pos); System.arraycopy(cur, pos, b, off, n); pos += n; return n
            }
            override fun close() = input.close()
        }
    }

    private fun InputStream.readNBytesCompat(n: Int): ByteArray {
        val b = ByteArray(n); var o = 0
        while (o < n) { val r = read(b, o, n - o); if (r < 0) break; o += r }
        return if (o == n) b else b.copyOf(o)
    }
    private fun InputStream.readExactly(n: Int): ByteArray = readNBytesCompat(n).also { if (it.size < n) throw EOFException() }
}
