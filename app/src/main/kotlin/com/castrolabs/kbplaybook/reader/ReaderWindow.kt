package com.castrolabs.kbplaybook.reader

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.view.KeyEvent
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import java.util.Date

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Teclas de volumen para pasar páginas. La actividad las consulta antes de que suban o bajen el volumen; solo se
 * capturan mientras el lector está abierto y la opción está activa.
 */
object ReaderKeys {
    /** Recibe +1 (siguiente) o −1 (anterior); devuelve true si consumió la tecla. */
    @Volatile var handler: ((Int) -> Boolean)? = null

    fun dispatch(event: KeyEvent): Boolean {
        val h = handler ?: return false
        val delta = when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_DOWN -> 1
            KeyEvent.KEYCODE_VOLUME_UP -> -1
            else -> return false
        }
        // Se consume también la tecla al soltarla, para que el volumen no cambie.
        return if (event.action == KeyEvent.ACTION_DOWN) h(delta) else true
    }
}

/** Mientras el lector está abierto: brillo propio, orientación elegida y pantalla encendida. Al cerrar, se restauran. */
@Composable
fun ReaderWindowEffects(prefs: ReaderPrefs) {
    val activity = LocalContext.current.findActivity() ?: return
    DisposableEffect(prefs.brightness) {
        val w = activity.window
        val before = w.attributes.screenBrightness
        w.attributes = w.attributes.apply {
            screenBrightness = if (prefs.brightness < 0f) WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE else prefs.brightness
        }
        onDispose { w.attributes = w.attributes.apply { screenBrightness = before } }
    }
    DisposableEffect(prefs.orientation) {
        val before = activity.requestedOrientation
        activity.requestedOrientation = when (prefs.orientation) {
            ReaderOrientation.AUTO -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            ReaderOrientation.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            ReaderOrientation.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        onDispose { activity.requestedOrientation = before }
    }
}

/** Registra las teclas de volumen mientras [enabled]; [turn] pasa de página. */
@Composable
fun VolumeKeysEffect(enabled: Boolean, turn: (Int) -> Boolean) {
    DisposableEffect(enabled, turn) {
        if (enabled) ReaderKeys.handler = turn
        onDispose { if (ReaderKeys.handler === turn) ReaderKeys.handler = null }
    }
}

/** Hora actual para el pie de página (se actualiza cada 20 s). */
@Composable
fun clockText(): String {
    val ctx = LocalContext.current
    val fmt = android.text.format.DateFormat.getTimeFormat(ctx)
    val t by produceState(fmt.format(Date())) {
        while (true) { value = fmt.format(Date()); delay(20_000) }
    }
    return t
}
