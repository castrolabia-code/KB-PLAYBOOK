package com.castrolabs.kbplaybook.narration

import android.content.Context
import androidx.core.content.edit
import com.castrolabs.kbplaybook.engine.voicepack.VoiceCatalog

enum class VoiceSource { NEURAL, SYSTEM }

/** Voz global elegida en Voice Lab (los libros pueden tener su propia voz). */
class VoiceSettings(context: Context) {
    private val p = context.getSharedPreferences("kb_lab", Context.MODE_PRIVATE)
    var source: VoiceSource
        get() = runCatching { VoiceSource.valueOf(p.getString("source", "NEURAL")!!) }.getOrDefault(VoiceSource.NEURAL)
        set(v) = p.edit { putString("source", v.name) }
    var neuralVoiceId: String?
        get() = p.getString("neural_voice", VoiceCatalog.DEFAULT_VOICE_ID)
        set(v) = p.edit { putString("neural_voice", v) }
    var systemEngine: String?
        get() = p.getString("system_engine", null)
        set(v) = p.edit { putString("system_engine", v) }
    var systemVoiceId: String?
        get() = p.getString("system_voice", null)
        set(v) = p.edit { putString("system_voice", v) }
    /** Voz para los diálogos (del mismo paquete que la del narrador); null = la misma voz para todo. */
    var dialogueVoiceId: String?
        get() = p.getString("dialogue_voice", null)
        set(v) = p.edit { putString("dialogue_voice", v) }
    /** Alternativa de bajo consumo elegida por el usuario (Fase 9.1). Solo se sugiere; nunca se cambia sola. */
    var lowPowerVoiceId: String?
        get() = p.getString("low_power_voice", null)
        set(v) = p.edit { putString("low_power_voice", v) }
    var pitch: Float
        get() = p.getFloat("pitch", 1f)
        set(v) = p.edit { putFloat("pitch", v) }
}
