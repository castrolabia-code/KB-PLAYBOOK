package com.castrolabs.kbplaybook.reader

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Fondos del lector. Los oscuros ([dark]) se usan también para el modo noche automático y para invertir el PDF. */
enum class ReaderTheme(val dark: Boolean) {
    DAY(false), CREAM(false), SEPIA(false), GREEN(false), GRAY(true), NIGHT(true), NIGHT_WARM(true), BLACK(true)
}
enum class ReaderFont { SERIF, SANS, CLASSIC, SYSTEM, MONO }
/** Qué hace tocar el borde izquierdo: volver (como un libro) o avanzar también (lectura con una mano). */
enum class TapMode { BOOK, FORWARD_BOTH, OFF }
enum class ReaderOrientation { AUTO, PORTRAIT, LANDSCAPE }

/** Ajustes del lector: se guardan en el teléfono y entran en los respaldos (`kb_reader`). */
data class ReaderPrefs(
    val fontSizeSp: Int = 19,
    val lineSpacing: Float = 1.5f,
    val marginDp: Int = 24,
    val theme: ReaderTheme = ReaderTheme.DAY,
    val font: ReaderFont = ReaderFont.SERIF,
    val justify: Boolean = true,
    val keepScreenOn: Boolean = true,
    /** Con el teléfono en modo oscuro se usa [nightTheme] en lugar de [theme]. */
    val autoNight: Boolean = false,
    val nightTheme: ReaderTheme = ReaderTheme.NIGHT,
    /** Brillo propio del lector, 0,02 a 1; negativo = el del sistema. */
    val brightness: Float = -1f,
    /** Filtro de luz cálida (ámbar) para leer de noche, 0 a 0,6. */
    val warmth: Float = 0f,
    val bold: Boolean = false,
    /** Espacio entre letras, en em. */
    val letterSpacing: Float = 0f,
    /** Espacio entre párrafos, proporcional al tamaño de letra. */
    val paragraphSpacing: Float = 0.45f,
    val indent: Boolean = true,
    val tapMode: TapMode = TapMode.BOOK,
    val volumeKeys: Boolean = false,
    val animatePages: Boolean = true,
    val showClock: Boolean = true,
    val showProgress: Boolean = true,
    val orientation: ReaderOrientation = ReaderOrientation.AUTO,
    /** En un fondo oscuro, las páginas originales del PDF se ven con los colores invertidos. */
    val invertPdf: Boolean = true,
    /** Los controles quedan siempre a la vista (tocar el centro no los oculta). */
    val pinControls: Boolean = false,
    /** Al ocultar los controles se ocultan también las barras del sistema (pantalla completa). */
    val immersive: Boolean = true,
) {
    /** Fondo que corresponde ahora, según el modo oscuro del teléfono. */
    fun effectiveTheme(systemDark: Boolean): ReaderTheme = if (autoNight && systemDark) nightTheme else theme

    companion object {
        const val MIN_SIZE = 12
        const val MAX_SIZE = 40
        val SPACINGS = listOf(1.25f, 1.5f, 1.8f, 2.1f)
        val MARGINS = listOf(8, 16, 24, 40)
        val LETTER_SPACINGS = listOf(-0.01f, 0f, 0.03f, 0.07f)
        val PARAGRAPH_SPACINGS = listOf(0f, 0.45f, 0.9f, 1.4f)
    }
}

class ReaderPrefsStore(context: Context) {
    private val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<ReaderPrefs> = _state.asStateFlow()

    private inline fun <reified E : Enum<E>> enum(key: String, d: E): E =
        runCatching { enumValueOf<E>(p.getString(key, d.name)!!) }.getOrDefault(d)

    private fun read(): ReaderPrefs {
        val d = ReaderPrefs()
        return ReaderPrefs(
            fontSizeSp = p.getInt("size", d.fontSizeSp),
            lineSpacing = p.getFloat("spacing", d.lineSpacing),
            marginDp = p.getInt("margin", d.marginDp),
            theme = enum("theme", d.theme),
            font = enum("font", d.font),
            justify = p.getBoolean("justify", d.justify),
            keepScreenOn = p.getBoolean("screenOn", d.keepScreenOn),
            autoNight = p.getBoolean("autoNight", d.autoNight),
            nightTheme = enum("nightTheme", d.nightTheme),
            brightness = p.getFloat("brightness", d.brightness),
            warmth = p.getFloat("warmth", d.warmth),
            bold = p.getBoolean("bold", d.bold),
            letterSpacing = p.getFloat("letterSpacing", d.letterSpacing),
            paragraphSpacing = p.getFloat("paragraphSpacing", d.paragraphSpacing),
            indent = p.getBoolean("indent", d.indent),
            tapMode = enum("tapMode", d.tapMode),
            volumeKeys = p.getBoolean("volumeKeys", d.volumeKeys),
            animatePages = p.getBoolean("animatePages", d.animatePages),
            showClock = p.getBoolean("showClock", d.showClock),
            showProgress = p.getBoolean("showProgress", d.showProgress),
            orientation = enum("orientation", d.orientation),
            invertPdf = p.getBoolean("invertPdf", d.invertPdf),
            pinControls = p.getBoolean("pinControls", d.pinControls),
            immersive = p.getBoolean("immersive", d.immersive),
        ).let(::sane)
    }

    /** Valores dentro de rango (por ejemplo, al restaurar un respaldo editado a mano). */
    private fun sane(n: ReaderPrefs) = n.copy(
        fontSizeSp = n.fontSizeSp.coerceIn(ReaderPrefs.MIN_SIZE, ReaderPrefs.MAX_SIZE),
        lineSpacing = n.lineSpacing.coerceIn(1f, 2.5f),
        marginDp = n.marginDp.coerceIn(0, 64),
        brightness = if (n.brightness < 0f) -1f else n.brightness.coerceIn(0.02f, 1f),
        warmth = n.warmth.coerceIn(0f, 0.6f),
        letterSpacing = n.letterSpacing.coerceIn(-0.05f, 0.2f),
        paragraphSpacing = n.paragraphSpacing.coerceIn(0f, 3f),
    )

    fun update(f: (ReaderPrefs) -> ReaderPrefs) {
        val n = sane(f(_state.value))
        p.edit().putInt("size", n.fontSizeSp).putFloat("spacing", n.lineSpacing).putInt("margin", n.marginDp)
            .putString("theme", n.theme.name).putString("font", n.font.name).putBoolean("justify", n.justify)
            .putBoolean("screenOn", n.keepScreenOn).putBoolean("autoNight", n.autoNight).putString("nightTheme", n.nightTheme.name)
            .putFloat("brightness", n.brightness).putFloat("warmth", n.warmth).putBoolean("bold", n.bold)
            .putFloat("letterSpacing", n.letterSpacing).putFloat("paragraphSpacing", n.paragraphSpacing).putBoolean("indent", n.indent)
            .putString("tapMode", n.tapMode.name).putBoolean("volumeKeys", n.volumeKeys).putBoolean("animatePages", n.animatePages)
            .putBoolean("showClock", n.showClock).putBoolean("showProgress", n.showProgress)
            .putString("orientation", n.orientation.name).putBoolean("invertPdf", n.invertPdf)
            .putBoolean("pinControls", n.pinControls).putBoolean("immersive", n.immersive).apply()
        _state.value = n
    }

    /** Vuelve a los valores de fábrica. */
    fun reset() = update { ReaderPrefs() }

    companion object { const val PREFS = "kb_reader" }
}
