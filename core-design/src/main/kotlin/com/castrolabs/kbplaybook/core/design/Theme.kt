package com.castrolabs.kbplaybook.core.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color

/** Temas disponibles. */
enum class KbThemeMode { PREMIUM_BLACK_GOLD, DARK, LIGHT, SEPIA, CUSTOM, FOLLOW_SYSTEM }

private val PremiumScheme = darkColorScheme(
    primary = KbPalette.Gold,
    onPrimary = KbPalette.DeepBlack,
    primaryContainer = KbPalette.GraphiteRaised,
    onPrimaryContainer = KbPalette.Champagne,
    secondary = KbPalette.Champagne,
    onSecondary = KbPalette.DeepBlack,
    secondaryContainer = KbPalette.GraphiteRaised,
    onSecondaryContainer = KbPalette.Champagne,
    background = KbPalette.DeepBlack,
    onBackground = KbPalette.Ivory,
    surface = KbPalette.Graphite,
    onSurface = KbPalette.Ivory,
    surfaceVariant = KbPalette.GraphiteRaised,
    onSurfaceVariant = KbPalette.Champagne,
    outline = KbPalette.SecondaryGray,
    error = KbPalette.ErrorSoft,
)

private val DarkScheme = darkColorScheme(
    primary = KbPalette.Champagne,
    onPrimary = KbPalette.DeepBlack,
    secondary = KbPalette.Gold,
    secondaryContainer = KbPalette.DeepBlack,
    onSecondaryContainer = KbPalette.Champagne,
    background = KbPalette.Graphite,
    onBackground = KbPalette.Ivory,
    surface = KbPalette.GraphiteRaised,
    onSurface = KbPalette.Ivory,
    outline = KbPalette.SecondaryGray,
    error = KbPalette.ErrorSoft,
)

private val LightScheme = lightColorScheme(
    primary = KbPalette.GoldDeep,
    onPrimary = KbPalette.Ivory,
    secondary = KbPalette.GoldDeep,
    secondaryContainer = KbPalette.Champagne,
    onSecondaryContainer = KbPalette.DeepBlack,
    background = KbPalette.Ivory,
    onBackground = KbPalette.DeepBlack,
    surface = KbPalette.Ivory,
    onSurface = KbPalette.DeepBlack,
    outline = KbPalette.SecondaryGray,
    error = KbPalette.ErrorDeep,
)

private val SepiaScheme = lightColorScheme(
    primary = KbPalette.GoldDeep,
    onPrimary = KbPalette.SepiaPaper,
    secondary = KbPalette.GoldDeep,
    secondaryContainer = KbPalette.Champagne,
    onSecondaryContainer = KbPalette.SepiaInk,
    background = KbPalette.SepiaPaper,
    onBackground = KbPalette.SepiaInk,
    surface = KbPalette.SepiaPaper,
    onSurface = KbPalette.SepiaInk,
    outline = KbPalette.SecondaryGray,
    error = KbPalette.ErrorDeep,
)

/** Configuración del tema personalizado: acento elegido por el usuario sobre base oscura o clara. */
data class CustomTheme(val accent: Color, val dark: Boolean)

fun colorSchemeFor(mode: KbThemeMode, systemDark: Boolean, custom: CustomTheme? = null): ColorScheme = when (mode) {
    KbThemeMode.PREMIUM_BLACK_GOLD -> PremiumScheme
    KbThemeMode.DARK -> DarkScheme
    KbThemeMode.LIGHT -> LightScheme
    KbThemeMode.SEPIA -> SepiaScheme
    KbThemeMode.CUSTOM -> customScheme(custom ?: CustomTheme(KbPalette.Gold, true))
    KbThemeMode.FOLLOW_SYSTEM -> if (systemDark) DarkScheme else LightScheme
}

/** Esquema personalizado: el acento se ajusta para mantener contraste AA sobre el fondo. */
fun customScheme(c: CustomTheme): ColorScheme {
    val accent = Contrast.ensure(c.accent, if (c.dark) KbPalette.Graphite else KbPalette.Ivory, 4.5)
    val onAccent = if (Contrast.luminance(accent) > 0.4) KbPalette.DeepBlack else KbPalette.Ivory
    return if (c.dark) PremiumScheme.copy(primary = accent, onPrimary = onAccent, secondary = accent, onPrimaryContainer = accent, onSurfaceVariant = accent.copy(alpha = 0.85f))
    else LightScheme.copy(primary = accent, onPrimary = onAccent, secondary = accent)
}

/** Utilidades de contraste WCAG para colores derivados (temas personalizados, fondos de portada). */
object Contrast {
    fun luminance(c: Color): Double {
        fun ch(v: Float) = if (v <= 0.03928f) v / 12.92 else Math.pow(((v + 0.055) / 1.055), 2.4)
        return 0.2126 * ch(c.red) + 0.7152 * ch(c.green) + 0.0722 * ch(c.blue)
    }

    fun ratio(a: Color, b: Color): Double {
        val la = luminance(a); val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    /** Aclara u oscurece [fg] hasta alcanzar [min] de contraste contra [bg]. */
    fun ensure(fg: Color, bg: Color, min: Double): Color {
        var c = fg
        val lighten = luminance(bg) < 0.5
        repeat(20) {
            if (ratio(c, bg) >= min) return c
            c = if (lighten) Color(c.red + (1 - c.red) * 0.15f, c.green + (1 - c.green) * 0.15f, c.blue + (1 - c.blue) * 0.15f)
            else Color(c.red * 0.85f, c.green * 0.85f, c.blue * 0.85f)
        }
        return c
    }
}

private val KbShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/** Preferencia de accesibilidad: reducir o eliminar animaciones. */
val LocalReduceMotion = staticCompositionLocalOf { false }

@Composable
fun KbTheme(
    mode: KbThemeMode = KbThemeMode.PREMIUM_BLACK_GOLD,
    reduceMotion: Boolean = false,
    custom: CustomTheme? = null,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalReduceMotion provides reduceMotion) {
        MaterialTheme(
            colorScheme = colorSchemeFor(mode, isSystemInDarkTheme(), custom),
            typography = KbTypography,
            shapes = KbShapes,
            content = content,
        )
    }
}
