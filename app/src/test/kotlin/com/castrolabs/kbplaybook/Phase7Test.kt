package com.castrolabs.kbplaybook

import com.castrolabs.kbplaybook.extras.BackupCrypto
import com.castrolabs.kbplaybook.narration.StatsSummary
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class BackupCryptoTest {
    private val pass = "contraseña-de-prueba".toCharArray()

    private fun enc(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        // Iteraciones bajas solo para que la prueba sea rápida; la app usa 210 000.
        BackupCrypto.encrypt(out, pass.copyOf(), iterations = 10_000).use { it.write(data) }
        return out.toByteArray()
    }

    private fun dec(bytes: ByteArray, p: CharArray = pass.copyOf()) = BackupCrypto.decrypt(ByteArrayInputStream(bytes), p).readBytes()

    @Test fun idaYVueltaConVariosBloques() {
        val data = Random(7).nextBytes(BackupCrypto.CHUNK * 2 + 12_345)
        assertContentEquals(data, dec(enc(data)))
    }

    @Test fun contenidoVacio() = assertContentEquals(ByteArray(0), dec(enc(ByteArray(0))))

    @Test fun exactamenteUnBloque() {
        val data = Random(3).nextBytes(BackupCrypto.CHUNK)
        assertContentEquals(data, dec(enc(data)))
    }

    @Test fun contrasenaIncorrecta() {
        val e = enc("hola".toByteArray())
        assertFailsWith<BackupCrypto.WrongPasswordException> { dec(e, "otra-clave".toCharArray()) }
    }

    @Test fun byteAlteradoSeDetecta() {
        val e = enc(Random(1).nextBytes(5000))
        e[e.size - 20] = (e[e.size - 20].toInt() xor 1).toByte()
        assertFailsWith<BackupCrypto.WrongPasswordException> { dec(e) }
    }

    @Test fun truncadoSeDetecta() {
        // Se corta justo después del primer bloque completo: falta el bloque marcado como último.
        val e = enc(Random(2).nextBytes(BackupCrypto.CHUNK + 100))
        val firstLen = java.nio.ByteBuffer.wrap(e, 33, 4).int
        val cut = e.copyOf(33 + 4 + firstLen)
        assertFailsWith<BackupCrypto.WrongPasswordException> { dec(cut) }
    }

    @Test fun firmaReconocida() = assertEquals(true, BackupCrypto.isEncrypted(enc(ByteArray(1)).copyOf(4)))
}

class StatsSummaryTest {
    private fun d(s: String) = LocalDate.parse(s).let { it.year * 10_000 + it.monthValue * 100 + it.dayOfMonth }

    @Test fun rachaHoyYMejorRacha() {
        val today = LocalDate.parse("2026-12-03")
        val days = listOf(
            d("2026-11-20") to 60_000L, d("2026-11-21") to 60_000L, d("2026-11-22") to 60_000L, d("2026-11-23") to 60_000L,
            d("2026-12-01") to 120_000L, d("2026-12-02") to 30_000L, d("2026-12-03") to 90_000L,
        )
        val s = StatsSummary.from(days, totalMs = 480_000L, today = today)
        assertEquals(3, s.streakDays)
        assertEquals(4, s.bestStreak)
        assertEquals(90_000L, s.todayMs)
        assertEquals(240_000L, s.weekMs) // 27/11 a 03/12
        assertEquals(14, s.last14.size)
        assertEquals(90_000L, s.last14.last())
    }

    @Test fun rachaSigueSiHoyTodaviaNoEscucho() {
        val s = StatsSummary.from(listOf(d("2026-12-01") to 1L, d("2026-12-02") to 1L), 2L, LocalDate.parse("2026-12-03"))
        assertEquals(2, s.streakDays)
        assertEquals(0L, s.todayMs)
    }

    @Test fun sinDatos() {
        val s = StatsSummary.from(emptyList(), 0L, LocalDate.parse("2026-12-03"))
        assertEquals(0, s.streakDays); assertEquals(0, s.bestStreak)
    }
}
