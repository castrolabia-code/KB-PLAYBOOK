package com.castrolabs.kbplaybook.core.model

/** Familia de motor de síntesis. */
enum class EngineKind {
    /** Motor TTS instalado en el sistema Android (API TextToSpeech). */
    ANDROID_SYSTEM,

    /** Motor neuronal local ejecutado dentro de la app o en un motor externo propio. */
    LOCAL_NEURAL,

    /** Servicio online opcional, desactivado por defecto. */
    ONLINE_OPTIONAL,
}

/** Parámetros que un motor realmente soporta. La UI solo habilita estos. */
data class EngineCapabilities(
    val supportsSpeechRate: Boolean,
    val supportsPitch: Boolean,
    val supportsPcmOutput: Boolean,
    val supportsSynthesisToFile: Boolean,
    val requiresNetwork: Boolean,
)

/** Descripción de una voz concreta, tal como la informa el motor. */
data class VoiceDescriptor(
    val id: String,
    val engineId: String,
    val engineKind: EngineKind,
    val displayName: String,
    /** Etiqueta BCP 47, p. ej. "es-AR", "es-419", "en-US". */
    val languageTag: String,
    val requiresNetwork: Boolean,
    /** Licencia SPDX o texto de la licencia conocida; null si la informa el sistema. */
    val license: String? = null,
)
