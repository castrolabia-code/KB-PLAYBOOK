package com.castrolabs.kbplaybook.narration

import android.os.SystemClock
import androidx.media3.common.Player
import com.castrolabs.kbplaybook.core.database.ExtrasDao
import com.castrolabs.kbplaybook.core.database.ListeningSessionEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

/**
 * Mide el tiempo real escuchado (reloj de pared monotónico mientras el reproductor suena) y lo guarda
 * como sesiones por libro y día. Guarda cada minuto mientras suena, para no perder datos si Android cierra la app.
 * No cuenta pausas, búfer ni vistas previas de voces.
 */
class ListeningTracker(
    private val player: Player,
    private val dao: ExtrasDao,
    private val scope: CoroutineScope,
    private val current: () -> NowPlaying,
) {
    private var startedRealtime = 0L
    private var startedWall = 0L
    private var bookId: String? = null
    private var title = ""
    private var kind = "voice"
    private var flusher: Job? = null

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { if (isPlaying) start() else flush(stop = true) }
        })
    }

    private fun start() {
        val n = current()
        val book = n.book ?: return // texto de prueba o vista previa: no cuenta
        bookId = book.id; title = book.title; kind = if (n.isAudioBook) "audio" else "voice"
        startedRealtime = SystemClock.elapsedRealtime(); startedWall = System.currentTimeMillis()
        flusher?.cancel()
        flusher = scope.launch {
            while (isActive) { delay(FLUSH_EVERY_MS); flush(stop = false) }
        }
    }

    private fun flush(stop: Boolean) {
        val id = bookId
        if (id != null && startedRealtime > 0) {
            val ms = SystemClock.elapsedRealtime() - startedRealtime
            if (ms >= MIN_MS) {
                val s = ListeningSessionEntity(bookId = id, bookTitle = title, startedAt = startedWall, durationMs = ms, day = dayOf(startedWall), kind = kind)
                scope.launch { runCatching { dao.insertSession(s) } }
            }
            startedRealtime = SystemClock.elapsedRealtime(); startedWall = System.currentTimeMillis()
        }
        if (stop) { flusher?.cancel(); flusher = null; bookId = null; startedRealtime = 0 }
    }

    companion object {
        const val FLUSH_EVERY_MS = 60_000L
        const val MIN_MS = 2_000L
        fun dayOf(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): Int {
            val d = java.time.Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate()
            return d.year * 10_000 + d.monthValue * 100 + d.dayOfMonth
        }
        fun toDate(day: Int): LocalDate = LocalDate.of(day / 10_000, (day / 100) % 100, day % 100)
    }
}

/** Resumen calculado para la pantalla de estadísticas (puro, probado en JVM). */
data class StatsSummary(
    val todayMs: Long, val weekMs: Long, val totalMs: Long, val streakDays: Int, val bestStreak: Int,
    /** Últimos 14 días, del más antiguo al de hoy (0 si no hubo escucha). */
    val last14: List<Long>,
) {
    companion object {
        fun from(days: List<Pair<Int, Long>>, totalMs: Long, today: LocalDate): StatsSummary {
            val map = days.associate { it.first to it.second }
            fun key(d: LocalDate) = d.year * 10_000 + d.monthValue * 100 + d.dayOfMonth
            val last14 = (13 downTo 0).map { map[key(today.minusDays(it.toLong()))] ?: 0L }
            val week = (6 downTo 0).sumOf { map[key(today.minusDays(it.toLong()))] ?: 0L }
            // Racha: días consecutivos con escucha terminando hoy (o ayer, si hoy todavía no se escuchó).
            var d = if ((map[key(today)] ?: 0L) > 0) today else today.minusDays(1)
            var streak = 0
            while ((map[key(d)] ?: 0L) > 0) { streak++; d = d.minusDays(1) }
            var best = 0; var run = 0; var prev: LocalDate? = null
            for (k in map.keys.filter { (map[it] ?: 0) > 0 }.sorted()) {
                val date = ListeningTracker.toDate(k)
                run = if (prev != null && prev.plusDays(1) == date) run + 1 else 1
                best = maxOf(best, run); prev = date
            }
            return StatsSummary(map[key(today)] ?: 0L, week, totalMs, streak, maxOf(best, streak), last14)
        }
    }
}
