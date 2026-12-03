package com.castrolabs.kbplaybook.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.get
import com.castrolabs.kbplaybook.R
import com.castrolabs.kbplaybook.core.design.Contrast
import com.castrolabs.kbplaybook.core.design.KbPalette
import com.castrolabs.kbplaybook.library.BookCover
import com.castrolabs.kbplaybook.library.authorsOf
import com.castrolabs.kbplaybook.narration.NowPlaying
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Emblema de la marca: oído + libro + play, del logo aportado por el propietario (docs/brand). */
@Composable
fun KbEmblem(size: Dp, modifier: Modifier = Modifier) {
    Image(painterResource(R.drawable.kb_emblem), contentDescription = null, modifier = modifier.size(size))
}

/** Colores del logo (cian del emblema y blanco azulado del nombre). */
internal val LogoCyan = androidx.compose.ui.graphics.Color(0xFF22C3EA)
internal val LogoLight = androidx.compose.ui.graphics.Color(0xFFE4F6FB)

/** Nombre del logo como en el diseño del propietario: Montserrat Bold, «KB» cian y «PLAYBOOK» blanco azulado, con brillo. */
@Composable
fun KbWordmark(fontSize: androidx.compose.ui.unit.TextUnit, modifier: Modifier = Modifier) {
    Text(
        androidx.compose.ui.text.buildAnnotatedString {
            pushStyle(androidx.compose.ui.text.SpanStyle(color = LogoCyan)); append("KB "); pop()
            pushStyle(androidx.compose.ui.text.SpanStyle(color = LogoLight)); append("PLAYBOOK"); pop()
        },
        style = androidx.compose.ui.text.TextStyle(
            fontFamily = com.castrolabs.kbplaybook.core.design.LogoFont,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            fontSize = fontSize,
            letterSpacing = androidx.compose.ui.unit.TextUnit(0.6f, androidx.compose.ui.unit.TextUnitType.Sp),
            shadow = androidx.compose.ui.graphics.Shadow(color = LogoCyan.copy(alpha = 0.6f), blurRadius = 16f),
        ),
        maxLines = 1,
        modifier = modifier.semantics { contentDescription = "KB PLAYBOOK" },
    )
}

/** Logo completo como la imagen del propietario: emblema arriba, nombre y subtítulo centrados debajo. */
@Composable
fun KbStackedLogo(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        KbEmblem(112.dp)
        KbWordmark(30.sp, Modifier.padding(top = 10.dp))
        Text(
            stringResource(R.string.app_subtitle).uppercase(),
            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = androidx.compose.ui.unit.TextUnit(3f, androidx.compose.ui.unit.TextUnitType.Sp)),
            color = LogoCyan.copy(alpha = 0.85f), modifier = Modifier.padding(top = 2.dp),
        )
    }
}

/** Variante horizontal del logo: emblema + nombre + subtítulo. */
@Composable
fun KbHorizontalLogo(modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        KbEmblem(60.dp)
        Column(Modifier.padding(start = 12.dp)) {
            KbWordmark(26.sp)
            Text(stringResource(R.string.app_subtitle).uppercase(), style = MaterialTheme.typography.labelSmall.copy(letterSpacing = androidx.compose.ui.unit.TextUnit(2f, androidx.compose.ui.unit.TextUnitType.Sp)), color = LogoCyan.copy(alpha = 0.85f))
        }
    }
}

/** Botón principal Play/Pausa con icono dibujado. */
@Composable
fun PlayPauseButton(playing: Boolean, size: Dp, enabled: Boolean = true, onClick: () -> Unit) {
    val gold = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onPrimary
    val label = stringResource(if (playing) R.string.lab_pause else R.string.lab_play)
    Box(
        Modifier.size(size).shadow(if (enabled) 8.dp else 0.dp, CircleShape)
            .background(if (enabled) gold else gold.copy(alpha = 0.3f), CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size * 0.38f)) {
            if (playing) {
                val w = this.size.width * 0.3f
                drawRect(ink, topLeft = Offset(this.size.width * 0.12f, 0f), size = Size(w, this.size.height))
                drawRect(ink, topLeft = Offset(this.size.width * 0.58f, 0f), size = Size(w, this.size.height))
            } else {
                val p = Path().apply { moveTo(this@Canvas.size.width * 0.18f, 0f); lineTo(this@Canvas.size.width, this@Canvas.size.height / 2); lineTo(this@Canvas.size.width * 0.18f, this@Canvas.size.height); close() }
                drawPath(p, ink)
            }
        }
    }
}

/** Mini reproductor persistente (visible mientras haya una sesión). */
@Composable
fun MiniPlayer(now: NowPlaying, onOpen: () -> Unit, onToggle: () -> Unit) {
    val book = now.book ?: return
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClickLabel = stringResource(R.string.player_open), onClick = onOpen),
    ) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            BookCover(book, Modifier.width(40.dp).aspectRatio(2f / 3f))
            Column(Modifier.padding(horizontal = 12.dp).weight(1f)) {
                Text(book.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    now.chapterTitles.getOrNull(now.currentChapter) ?: authorsOf(book),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            PlayPauseButton(now.narration.playing, 44.dp, onClick = onToggle)
        }
        val p = if (now.totalMs > 0) (now.elapsedMs.toFloat() / now.totalMs).coerceIn(0f, 1f) else 0f
        LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth().height(2.dp))
    }
}

/**
 * Color dominante de la portada para el fondo del reproductor, oscurecido para garantizar contraste con
 * el texto claro (relación ≥ 7:1 frente al marfil).
 */
@Composable
fun rememberCoverTint(path: String?, enabled: Boolean, fallback: Color): Color {
    val raw by produceState(fallback, path, enabled) {
        value = if (!enabled || path == null) fallback else withContext(Dispatchers.IO) {
            runCatching {
                val bmp = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = 16 }) ?: return@runCatching fallback
                var r = 0L; var g = 0L; var b = 0L; var n = 0L
                for (x in 0 until bmp.width step 2) for (y in 0 until bmp.height step 2) {
                    val c = bmp[x, y]
                    val cr = (c shr 16) and 0xFF; val cg = (c shr 8) and 0xFF; val cb = c and 0xFF
                    val sat = maxOf(cr, cg, cb) - minOf(cr, cg, cb)
                    val w = 1 + sat / 32 // los colores saturados pesan más que los grises
                    r += cr * w; g += cg * w; b += cb * w; n += w
                }
                bmp.recycle()
                Contrast.ensure(Color((r / n).toInt(), (g / n).toInt(), (b / n).toInt()), KbPalette.Ivory, 7.0)
            }.getOrDefault(fallback)
        }
    }
    val animated by animateColorAsState(raw, tween(600), label = "coverTint")
    return animated
}

/** Formato de tiempo h:mm:ss o m:ss. */
fun formatTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

/** Título de sección con estilo de marca. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text.uppercase(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
        action?.invoke()
    }
}

