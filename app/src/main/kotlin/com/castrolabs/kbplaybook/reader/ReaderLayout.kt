package com.castrolabs.kbplaybook.reader

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.castrolabs.kbplaybook.core.design.Body
import com.castrolabs.kbplaybook.core.design.Display
import com.castrolabs.kbplaybook.engine.text.LineBreaks
import com.castrolabs.kbplaybook.engine.text.TextLayouter

/** Colores de cada fondo del lector. */
data class ReaderColors(val background: Color, val text: Color, val muted: Color, val accent: Color, val highlights: List<Color>) {
    val dark: Boolean get() = background.luminance() < 0.3f
}

private val LIGHT_MARKS = listOf(Color(0x66FFD54F), Color(0x5581C784), Color(0x5564B5F6), Color(0x55F48FB1))
private val PAPER_MARKS = listOf(Color(0x77FFD54F), Color(0x6681C784), Color(0x6664B5F6), Color(0x66F48FB1))
private val DARK_MARKS = listOf(Color(0x66B8962E), Color(0x664E8A52), Color(0x664A7FB0), Color(0x66A8577A))

fun readerColors(theme: ReaderTheme): ReaderColors = when (theme) {
    ReaderTheme.DAY -> ReaderColors(Color(0xFFFFFFFF), Color(0xFF1B1B1B), Color(0xFF6B6B6B), Color(0xFF1565C0), LIGHT_MARKS)
    ReaderTheme.CREAM -> ReaderColors(Color(0xFFFBF7EE), Color(0xFF2B2620), Color(0xFF756D60), Color(0xFF9A6A1F), PAPER_MARKS)
    ReaderTheme.SEPIA -> ReaderColors(Color(0xFFF4ECD8), Color(0xFF4A3B2A), Color(0xFF7D6B55), Color(0xFF8D5524), PAPER_MARKS)
    ReaderTheme.GREEN -> ReaderColors(Color(0xFFE3EEDD), Color(0xFF26331F), Color(0xFF5F6E57), Color(0xFF2E7D32), PAPER_MARKS)
    ReaderTheme.GRAY -> ReaderColors(Color(0xFF3A3F45), Color(0xFFE2E4E6), Color(0xFFA7ADB3), Color(0xFF90CAF9), DARK_MARKS)
    ReaderTheme.NIGHT -> ReaderColors(Color(0xFF0E0E0E), Color(0xFFD6D3CC), Color(0xFF8E8B85), Color(0xFF90CAF9), DARK_MARKS)
    // Noche cálida: texto ámbar suave sobre marrón muy oscuro (menos luz azul).
    ReaderTheme.NIGHT_WARM -> ReaderColors(Color(0xFF1A140E), Color(0xFFE0B98A), Color(0xFF9C8466), Color(0xFFFFB74D), DARK_MARKS)
    // Negro puro: en pantallas OLED los píxeles negros se apagan.
    ReaderTheme.BLACK -> ReaderColors(Color(0xFF000000), Color(0xFFBDBDBD), Color(0xFF7A7A7A), Color(0xFF90CAF9), DARK_MARKS)
}

/** Estilos del texto del lector. Los mismos se usan para medir y para dibujar, así las páginas coinciden. */
class ReaderStyles(prefs: ReaderPrefs, colors: ReaderColors) {
    private val family: FontFamily = when (prefs.font) {
        ReaderFont.SERIF -> FontFamily.Serif
        ReaderFont.SANS -> Body
        ReaderFont.CLASSIC -> Display
        ReaderFont.SYSTEM -> FontFamily.SansSerif
        ReaderFont.MONO -> FontFamily.Monospace
    }
    // La tipografía clásica (Cormorant) es de ojo chico: se compensa para que el mismo número se vea parecido.
    private val size = prefs.fontSizeSp * if (prefs.font == ReaderFont.CLASSIC) 1.15f else 1f

    val paragraph = TextStyle(
        fontFamily = family, fontSize = size.sp, lineHeight = (size * prefs.lineSpacing).sp, color = colors.text,
        textAlign = if (prefs.justify) TextAlign.Justify else TextAlign.Start,
        textIndent = if (prefs.indent) TextIndent(firstLine = 1.4.em) else TextIndent.None,
        letterSpacing = prefs.letterSpacing.em,
        lineBreak = LineBreak.Simple, hyphens = Hyphens.None,
        fontWeight = when {
            prefs.bold -> if (prefs.font == ReaderFont.CLASSIC) FontWeight.Bold else FontWeight.SemiBold
            prefs.font == ReaderFont.CLASSIC -> FontWeight.Medium
            else -> FontWeight.Normal
        },
    )
    /** Espacio entre párrafos en dp (el mismo al paginar y al dibujar). */
    val paragraphGapDp: Float = prefs.fontSizeSp * prefs.paragraphSpacing

    /** Continuación de un párrafo que empezó en la página anterior: sin sangría. */
    val continuation = paragraph.copy(textIndent = TextIndent.None)
    val title = TextStyle(
        fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = (size * 1.45f).sp, lineHeight = (size * 1.8f).sp,
        color = colors.text, textAlign = TextAlign.Center, lineBreak = LineBreak.Simple, hyphens = Hyphens.None,
    )
}

/**
 * Diagramador con el medidor de texto de Compose. Usa un medidor propio (no el de la composición) porque trabaja en
 * segundo plano.
 */
class ComposeTextLayouter(
    private val measurer: TextMeasurer,
    private val styles: ReaderStyles,
    private val widthPx: Int,
    private val titleSpacingPx: Float,
) : TextLayouter {
    override fun lines(text: String, from: Int): LineBreaks {
        val r = measurer.measure(text.substring(from), if (from == 0) styles.paragraph else styles.continuation, constraints = Constraints(maxWidth = widthPx), skipCache = true)
        return LineBreaks(IntArray(r.lineCount) { from + r.getLineEnd(it) }, FloatArray(r.lineCount) { r.getLineBottom(it) })
    }

    override fun titleHeight(title: String): Float =
        measurer.measure(title, styles.title, constraints = Constraints(maxWidth = widthPx), skipCache = true).size.height + titleSpacingPx
}
