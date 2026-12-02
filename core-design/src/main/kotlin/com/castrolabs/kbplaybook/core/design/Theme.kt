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

/** Temas disponibles. El tema personalizado se agrega en la fase 4. */
enum class KbThemeMode { PREMIUM_BLACK_GOLD, DARK, LIGHT, SEPIA, FOLLOW_SYSTEM }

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

fun colorSchemeFor(mode: KbThemeMode, systemDark: Boolean): ColorScheme = when (mode) {
    KbThemeMode.PREMIUM_BLACK_GOLD -> PremiumScheme
    KbThemeMode.DARK -> DarkScheme
    KbThemeMode.LIGHT -> LightScheme
    KbThemeMode.SEPIA -> SepiaScheme
    KbThemeMode.FOLLOW_SYSTEM -> if (systemDark) DarkScheme else LightScheme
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
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalReduceMotion provides reduceMotion) {
        MaterialTheme(
            colorScheme = colorSchemeFor(mode, isSystemInDarkTheme()),
            typography = KbTypography,
            shapes = KbShapes,
            content = content,
        )
    }
}
