package com.castrolabs.kbplaybook.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import com.castrolabs.kbplaybook.R
import androidx.compose.ui.semantics.semantics
import com.castrolabs.kbplaybook.core.audio.AudioFrame
import com.castrolabs.kbplaybook.core.audio.PcmRingBuffer
import com.castrolabs.kbplaybook.core.audio.SpectrumAnalyzer
import com.castrolabs.kbplaybook.settings.VisualizerStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Visualizador de audio real: analiza el PCM que se está reproduciendo (vía [PcmRingBuffer]).
 * Si no llega audio (pausa, silencio), las barras caen a cero: nunca se simula movimiento.
 * Solo corre mientras está en pantalla y hay reproducción ([active]); la cadencia depende de [smoothing].
 */
@Composable
fun AudioVisualizer(
    pcm: PcmRingBuffer,
    style: VisualizerStyle,
    active: Boolean,
    color: Color,
    intensity: Float,
    sensitivity: Float,
    smoothing: Float,
    onActiveChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (style == VisualizerStyle.OFF) return
    val analyzer = remember { SpectrumAnalyzer(fftSize = 1024, bandCount = 32, waveformPoints = 64) }
    var frame by remember { mutableStateOf(AudioFrame.silent(32, 64)) }
    // Fase 9.1: con la pantalla apagada o la app en segundo plano la actividad deja de estar "iniciada":
    // se suspende el análisis y también la copia de PCM en el hilo de audio.
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateFlow.collectAsState()
    val running = active && lifecycleState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
    DisposableEffect(running) {
        onActiveChange(running)
        onDispose { onActiveChange(false) }
    }
    LaunchedEffect(running, sensitivity, smoothing) {
        if (!running) { frame = AudioFrame.silent(32, 64); return@LaunchedEffect }
        while (true) {
            withFrameNanos { now ->
                val fresh = now - pcm.lastWriteNanos < 300_000_000L && pcm.lastWriteNanos != 0L
                frame = if (fresh) analyzer.analyze(pcm, sensitivity, smoothing) else decay(frame)
            }
            // Unos 30 cuadros por segundo bastan para el visualizador (la pantalla puede ir a 120 Hz).
            kotlinx.coroutines.delay(FRAME_GAP_MS)
        }
    }
    val vizLabel = stringResource(R.string.a11y_visualizer)
    Canvas(modifier.semantics { contentDescription = vizLabel }) {
        val f = frame
        val k = intensity.coerceIn(0.2f, 2f)
        when (style) {
            VisualizerStyle.SPECTRUM -> {
                val n = f.bands.size
                val gap = size.width / n * 0.25f
                val w = size.width / n - gap
                f.bands.forEachIndexed { i, v ->
                    val h = (v * k).coerceAtMost(1f) * size.height
                    drawRoundRect(color.copy(alpha = 0.35f + 0.65f * v), Offset(i * (w + gap), size.height - h), Size(w, h), CornerRadius(w / 2))
                }
            }
            VisualizerStyle.BARS -> {
                val n = 16
                val w = size.width / (n * 1.6f)
                for (i in 0 until n) {
                    val v = ((f.bands.getOrElse(i * 2) { 0f } + f.bands.getOrElse(i * 2 + 1) { 0f }) / 2 * k).coerceAtMost(1f)
                    val h = v * size.height
                    val x = i * w * 1.6f + w * 0.3f
                    drawRoundRect(color, Offset(x, (size.height - h) / 2), Size(w, h.coerceAtLeast(2f)), CornerRadius(w / 2))
                }
            }
            VisualizerStyle.WAVEFORM -> {
                val path = Path()
                val mid = size.height / 2
                f.waveform.forEachIndexed { i, v ->
                    val x = i * size.width / (f.waveform.size - 1)
                    val y = mid - (v * k).coerceIn(-1f, 1f) * mid * 0.95f
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, color, style = Stroke(width = 3f, cap = StrokeCap.Round))
            }
            VisualizerStyle.CIRCULAR -> {
                val c = Offset(size.width / 2, size.height / 2)
                val base = min(size.width, size.height) * 0.28f
                val n = f.bands.size
                for (i in 0 until n) {
                    val a = 2 * PI * i / n - PI / 2
                    val len = base * 0.15f + base * (f.bands[i] * k).coerceAtMost(1f)
                    val start = Offset(c.x + cos(a).toFloat() * base, c.y + sin(a).toFloat() * base)
                    val end = Offset(c.x + cos(a).toFloat() * (base + len), c.y + sin(a).toFloat() * (base + len))
                    drawLine(color.copy(alpha = 0.5f + f.bands[i] / 2), start, end, strokeWidth = 5f, cap = StrokeCap.Round)
                }
            }
            VisualizerStyle.RING -> {
                val c = Offset(size.width / 2, size.height / 2)
                val r = min(size.width, size.height) * (0.25f + 0.2f * (f.level * k).coerceAtMost(1f))
                drawCircle(color.copy(alpha = 0.15f + 0.3f * f.level), r * 1.25f, c)
                drawCircle(color, r, c, style = Stroke(width = 6f))
            }
            VisualizerStyle.MINIMAL -> {
                val w = size.width * (f.level * k).coerceIn(0.02f, 1f)
                drawRoundRect(color, Offset((size.width - w) / 2, size.height / 2 - 2f), Size(w, 4f), CornerRadius(2f))
            }
            VisualizerStyle.OFF -> Unit
        }
    }
}

private fun decay(f: AudioFrame) = AudioFrame(
    FloatArray(f.waveform.size) { f.waveform[it] * 0.8f },
    FloatArray(f.bands.size) { (f.bands[it] - 0.04f).coerceAtLeast(0f) },
    (f.level - 0.04f).coerceAtLeast(0f),
)

/** Pausa entre cuadros del visualizador (~30 fps con el tiempo de dibujo). */
private const val FRAME_GAP_MS = 28L
