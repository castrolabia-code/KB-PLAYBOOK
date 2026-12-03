package com.castrolabs.kbplaybook.settings

import android.content.Context
import androidx.core.content.edit
import com.castrolabs.kbplaybook.core.design.KbThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class VisualizerStyle { WAVEFORM, SPECTRUM, BARS, CIRCULAR, RING, MINIMAL, OFF }

/** Modos de escucha del reproductor (§14). */
enum class ListeningMode { NORMAL, DRIVE, WALK, SLEEP, STUDY, IMMERSIVE }

/** Preferencias de la app. Valores por defecto pensados para la mayoría; todo es configurable en Ajustes. */
data class Settings(
    val theme: KbThemeMode = KbThemeMode.PREMIUM_BLACK_GOLD,
    /** Tema personalizado: color de acento ARGB y fondo oscuro o claro. */
    val customAccent: Long = 0xFFC9A45C,
    val customDark: Boolean = true,
    /** Fondos del reproductor derivados de la portada (con contraste garantizado). */
    val dynamicCoverBackground: Boolean = true,
    val reduceMotion: Boolean = false,
    val rewindSeconds: Int = 15,
    val forwardSeconds: Int = 30,
    val resumeRewindSeconds: Int = 3,
    val playbackSpeed: Float = 1.0f,
    val visualizer: VisualizerStyle = VisualizerStyle.SPECTRUM,
    val visualizerIntensity: Float = 1f,
    val visualizerSensitivity: Float = 1f,
    /** 0 = rápido, 0.9 = muy suave. */
    val visualizerSmoothing: Float = 0.6f,
    /** Color del visualizador; 0 = color de acento del tema. */
    val visualizerColor: Long = 0,
    val paragraphPauseMs: Int = 450,
    val sleepFadeOut: Boolean = true,
    /** Límite de la caché de audio, en MB. */
    val cacheLimitMb: Int = 1024,
    val listeningMode: ListeningMode = ListeningMode.NORMAL,
    /** Modo Auto: mantener la pantalla encendida (teléfono en soporte). */
    val driveKeepScreenOn: Boolean = true,
    /** Modo Caminata: reanudar al reconectar auriculares o Bluetooth. */
    val walkAutoResume: Boolean = true,
    /** Modo Descanso: atenuación de la pantalla (0 = sin atenuar, 0.9 = casi negra). */
    val sleepDim: Float = 0.7f,
    /** Sonido ambiental (nombre de AmbientKind) o vacío = desactivado (predeterminado, §17). */
    val ambient: String = "",
    val ambientVolume: Float = 0.3f,
    /** Permite usar el reconocimiento de voz en línea del sistema cuando el del teléfono no está disponible. */
    val voiceOnlineAllowed: Boolean = false,
    /** Perfil de rendimiento (§25): automático según el teléfono. */
    val performance: PerformanceProfile = PerformanceProfile.AUTO,
)

class AppSettings(context: Context) {
    private val p = context.getSharedPreferences("kb_settings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<Settings> = _state.asStateFlow()
    val value: Settings get() = _state.value

    private fun read(): Settings {
        val d = Settings()
        return Settings(
            theme = runCatching { KbThemeMode.valueOf(p.getString("theme", d.theme.name)!!) }.getOrDefault(d.theme),
            customAccent = p.getLong("customAccent", d.customAccent),
            customDark = p.getBoolean("customDark", d.customDark),
            dynamicCoverBackground = p.getBoolean("dynamicBg", d.dynamicCoverBackground),
            reduceMotion = p.getBoolean("reduceMotion", d.reduceMotion),
            rewindSeconds = p.getInt("rewind", d.rewindSeconds),
            forwardSeconds = p.getInt("forward", d.forwardSeconds),
            resumeRewindSeconds = p.getInt("resumeRewind", d.resumeRewindSeconds),
            playbackSpeed = p.getFloat("speed", d.playbackSpeed),
            visualizer = runCatching { VisualizerStyle.valueOf(p.getString("viz", d.visualizer.name)!!) }.getOrDefault(d.visualizer),
            visualizerIntensity = p.getFloat("vizIntensity", d.visualizerIntensity),
            visualizerSensitivity = p.getFloat("vizSensitivity", d.visualizerSensitivity),
            visualizerSmoothing = p.getFloat("vizSmoothing", d.visualizerSmoothing),
            visualizerColor = p.getLong("vizColor", d.visualizerColor),
            paragraphPauseMs = p.getInt("paragraphPause", d.paragraphPauseMs),
            sleepFadeOut = p.getBoolean("sleepFade", d.sleepFadeOut),
            cacheLimitMb = p.getInt("cacheMb", d.cacheLimitMb),
            listeningMode = runCatching { ListeningMode.valueOf(p.getString("mode", d.listeningMode.name)!!) }.getOrDefault(d.listeningMode),
            driveKeepScreenOn = p.getBoolean("driveScreenOn", d.driveKeepScreenOn),
            walkAutoResume = p.getBoolean("walkResume", d.walkAutoResume),
            sleepDim = p.getFloat("sleepDim", d.sleepDim),
            ambient = p.getString("ambient", d.ambient).orEmpty(),
            ambientVolume = p.getFloat("ambientVol", d.ambientVolume),
            voiceOnlineAllowed = p.getBoolean("voiceOnline", d.voiceOnlineAllowed),
            performance = runCatching { PerformanceProfile.valueOf(p.getString("perf", d.performance.name)!!) }.getOrDefault(d.performance),
        )
    }

    /** Vuelve a leer las preferencias (tras restaurar un respaldo). */
    fun reload() { _state.value = read() }

    fun update(f: (Settings) -> Settings) {
        val s = f(_state.value).let {
            it.copy(
                rewindSeconds = it.rewindSeconds.coerceIn(5, 60),
                forwardSeconds = it.forwardSeconds.coerceIn(5, 120),
                resumeRewindSeconds = it.resumeRewindSeconds.coerceIn(0, 30),
                playbackSpeed = it.playbackSpeed.coerceIn(0.5f, 3f),
                cacheLimitMb = it.cacheLimitMb.coerceIn(128, 16_384),
                paragraphPauseMs = it.paragraphPauseMs.coerceIn(0, 2_000),
            )
        }
        _state.value = s
        p.edit {
            putString("theme", s.theme.name); putLong("customAccent", s.customAccent); putBoolean("customDark", s.customDark)
            putBoolean("dynamicBg", s.dynamicCoverBackground); putBoolean("reduceMotion", s.reduceMotion)
            putInt("rewind", s.rewindSeconds); putInt("forward", s.forwardSeconds); putInt("resumeRewind", s.resumeRewindSeconds)
            putFloat("speed", s.playbackSpeed); putString("viz", s.visualizer.name)
            putFloat("vizIntensity", s.visualizerIntensity); putFloat("vizSensitivity", s.visualizerSensitivity)
            putFloat("vizSmoothing", s.visualizerSmoothing); putLong("vizColor", s.visualizerColor)
            putInt("paragraphPause", s.paragraphPauseMs); putBoolean("sleepFade", s.sleepFadeOut); putInt("cacheMb", s.cacheLimitMb)
            putString("mode", s.listeningMode.name); putBoolean("driveScreenOn", s.driveKeepScreenOn)
            putBoolean("walkResume", s.walkAutoResume); putFloat("sleepDim", s.sleepDim.coerceIn(0f, 0.9f))
            putString("ambient", s.ambient); putFloat("ambientVol", s.ambientVolume.coerceIn(0f, 1f))
            putBoolean("voiceOnline", s.voiceOnlineAllowed); putString("perf", s.performance.name)
        }
    }
}
