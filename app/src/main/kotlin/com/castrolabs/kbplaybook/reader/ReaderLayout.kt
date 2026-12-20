package com.castrolabs.kbplaybook.reader

import androidx.compose.ui.graphics.Color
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
data class ReaderColors(val background: Color, val text: Color, val muted: Color, val accent: Color, val highlights: List<Color>)

fun readerColors(theme: ReaderTheme): ReaderColors = when (theme) {
    ReaderTheme.DAY -> ReaderColors(Color(0xFFFFFFFF), Color(0xFF1B1B1B), Color(0xFF6B6B6B), Color(0xFF1565C0),
        listOf(Color(0x66FFD54F), Color(0x5581C784), Color(0x5564B5F6), Color(0x55F48FB1)))
    ReaderTheme.SEPIA -> ReaderColors(Color(0xFFF4ECD8), Color(0xFF4A3B2A), Color(0xFF7D6B55), Color(0xFF8D5524),
        listOf(Color(0x77FFD54F), Color(0x6681C784), Color(0x6664B5F6), Color(0x66F48FB1)))
    ReaderTheme.NIGHT -> ReaderColors(Color(0xFF0E0E0E), Color(0xFFD6D3CC), Color(0xFF8E8B85), Color(0xFF90CAF9),
        listOf(Color(0x66B8962E), Color(0x664E8A52), Color(0x664A7FB0), Color(0x66A8577A)))
}

/** Estilos del texto del lector. Los mismos se usan para medir y para dibujar, así las páginas coinciden. */
class ReaderStyles(prefs: ReaderPrefs, colors: ReaderColors) {
    private val family: FontFamily = when (prefs.font) {
        ReaderFont.SERIF -> FontFamily.Serif
        ReaderFont.SANS -> Body
        ReaderFont.CLASSIC -> Display
    }
    // La tipografía clásica (Cormorant) es de ojo chico: se compensa para que el mismo número se vea parecido.
    private val size = prefs.fontSizeSp * if (prefs.font == ReaderFont.CLASSIC) 1.15f else 1f

    val paragraph = TextStyle(
        fontFamily = family, fontSize = size.sp, lineHeight = (size * prefs.lineSpacing).sp, color = colors.text,
        textAlign = if (prefs.justify) TextAlign.Justify else TextAlign.Start,
        textIndent = TextIndent(firstLine = 1.4.em),
        lineBreak = LineBreak.Simple, hyphens = Hyphens.None,
        fontWeight = if (prefs.font == ReaderFont.CLASSIC) FontWeight.Medium else FontWeight.Normal,
    )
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
