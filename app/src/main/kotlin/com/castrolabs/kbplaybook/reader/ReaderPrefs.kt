package com.castrolabs.kbplaybook.reader

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ReaderTheme { DAY, SEPIA, NIGHT }
enum class ReaderFont { SERIF, SANS, CLASSIC }

/** Ajustes del lector: se guardan en el teléfono y entran en los respaldos (`kb_reader`). */
data class ReaderPrefs(
    val fontSizeSp: Int = 19,
    val lineSpacing: Float = 1.5f,
    val marginDp: Int = 24,
    val theme: ReaderTheme = ReaderTheme.DAY,
    val font: ReaderFont = ReaderFont.SERIF,
    val justify: Boolean = true,
    val keepScreenOn: Boolean = true,
) {
    companion object {
        const val MIN_SIZE = 13
        const val MAX_SIZE = 34
        val SPACINGS = listOf(1.25f, 1.5f, 1.8f)
        val MARGINS = listOf(12, 24, 40)
    }
}

class ReaderPrefsStore(context: Context) {
    private val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<ReaderPrefs> = _state.asStateFlow()

    private fun read(): ReaderPrefs {
        val d = ReaderPrefs()
        return ReaderPrefs(
            fontSizeSp = p.getInt("size", d.fontSizeSp).coerceIn(ReaderPrefs.MIN_SIZE, ReaderPrefs.MAX_SIZE),
            lineSpacing = p.getFloat("spacing", d.lineSpacing),
            marginDp = p.getInt("margin", d.marginDp),
            theme = runCatching { ReaderTheme.valueOf(p.getString("theme", d.theme.name)!!) }.getOrDefault(d.theme),
            font = runCatching { ReaderFont.valueOf(p.getString("font", d.font.name)!!) }.getOrDefault(d.font),
            justify = p.getBoolean("justify", d.justify),
            keepScreenOn = p.getBoolean("screenOn", d.keepScreenOn),
        )
    }

    fun update(f: (ReaderPrefs) -> ReaderPrefs) {
        val n = f(_state.value).let { it.copy(fontSizeSp = it.fontSizeSp.coerceIn(ReaderPrefs.MIN_SIZE, ReaderPrefs.MAX_SIZE)) }
        p.edit().putInt("size", n.fontSizeSp).putFloat("spacing", n.lineSpacing).putInt("margin", n.marginDp)
            .putString("theme", n.theme.name).putString("font", n.font.name).putBoolean("justify", n.justify)
            .putBoolean("screenOn", n.keepScreenOn).apply()
        _state.value = n
    }

    companion object { const val PREFS = "kb_reader" }
}
