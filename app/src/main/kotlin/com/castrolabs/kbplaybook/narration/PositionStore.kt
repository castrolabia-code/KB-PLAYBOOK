package com.castrolabs.kbplaybook.narration

import android.content.Context
import androidx.core.content.edit
import com.castrolabs.kbplaybook.core.model.TextPosition

/** Posición guardada: textual (canónica) más el desplazamiento dentro del audio del segmento. */
data class SavedPosition(val position: TextPosition, val offsetInSegmentMs: Long, val textVersion: String)

/**
 * Persistencia de la posición de lectura por libro. En la fase 3 se migra a Room junto con la biblioteca;
 * el formato (capítulo, segmento, desplazamiento) no cambia.
 */
class PositionStore(context: Context) {
    private val prefs = context.getSharedPreferences("kb_positions", Context.MODE_PRIVATE)

    fun save(bookId: String, saved: SavedPosition) {
        prefs.edit {
            putString(bookId, listOf(
                saved.position.chapterIndex, saved.position.segmentIndex, saved.position.charOffset,
                saved.offsetInSegmentMs, saved.textVersion,
            ).joinToString("|"))
        }
    }

    fun load(bookId: String): SavedPosition? {
        val parts = prefs.getString(bookId, null)?.split("|") ?: return null
        if (parts.size != 5) return null
        return runCatching {
            SavedPosition(
                TextPosition(parts[0].toInt(), parts[1].toInt(), parts[2].toInt()),
                parts[3].toLong(),
                parts[4],
            )
        }.getOrNull()
    }

    fun clear(bookId: String) = prefs.edit { remove(bookId) }
}
