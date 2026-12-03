package com.castrolabs.kbplaybook.engine.voicepack

/** Arquitectura del modelo dentro del paquete. */
enum class ModelFamily {
    VITS_PIPER,
    KOKORO,

    /** Supertonic 3: multi-voz y multilingüe, sin espeak-ng (fonemización propia por caracteres). */
    SUPERTONIC,

    /** Pocket TTS (Kyutai): clona una voz a partir de una grabación de referencia (KB My Voice, D-030). */
    POCKET,
}

/** Situación de la licencia para uso comercial, verificada en la fuente primaria. */
enum class CommercialUse {
    /** La licencia del modelo y de sus datos permite uso comercial. */
    ALLOWED,
    /** Permitido con condiciones (atribución, compartir igual). */
    CONDITIONAL,
    /** Hay restricciones no comerciales en la cadena (datos o modelo base). */
    RESTRICTED,
    /** No se pudo verificar la cadena completa. */
    UNVERIFIED,
}

/**
 * Paquete descargable (unidad de descarga). Un paquete puede contener varias voces (Kokoro).
 * Las URL y los SHA-256 se verificaron al agregar el paquete; ver MODEL_LICENSES.md.
 */
data class VoicePack(
    val id: String,
    val family: ModelFamily,
    val url: String,
    val sha256: String,
    val sizeBytes: Long,
    /** Carpeta raíz dentro del .tar.bz2. */
    val rootDir: String,
    val modelFile: String,
    val tokensFile: String = "tokens.txt",
    val dataDir: String = "espeak-ng-data",
    /** Solo Kokoro: tabla de estilos de voz. */
    val voicesFile: String? = null,
    val sampleRate: Int,
    val license: String,
    val licenseSource: String,
    val commercialUse: CommercialUse,
    val attribution: String,
    /** Versión del modelo: forma parte de la clave de caché. */
    val modelVersion: String,
    /** RAM aproximada en uso, en MB (orientativa; se mide en PERFORMANCE_REPORT). */
    val approxRamMb: Int,
)

enum class VoiceGender { FEMALE, MALE, UNSPECIFIED }

/** Voz seleccionable por el usuario: paquete + hablante. */
data class NeuralVoice(
    val id: String,
    val packId: String,
    val displayName: String,
    val languageTag: String,
    val accentLabel: String,
    val gender: VoiceGender,
    val speakerId: Int = 0,
    /** Idioma que el modelo debe usar (Kokoro y Supertonic). */
    val modelLang: String? = null,
    /** Solo Pocket: WAV de referencia (la grabación del usuario, guardada en el teléfono). */
    val referenceAudio: String? = null,
    /** Huella de la grabación: entra en la clave de caché para no reutilizar audio de una grabación anterior. */
    val referenceFingerprint: String? = null,
)

/** Catálogo integrado. Solo contiene paquetes reales, con URL, hash y licencia verificados. */
object VoiceCatalog {
    private const val BASE = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/"

    private const val PIPER_LESSAC_NOTE =
        "Ajustada a partir de la voz Piper en_US lessac, entrenada con el corpus Lessac/Blizzard 2013, " +
            "cuya licencia restringe el uso a investigación no comercial."

    val packs: List<VoicePack> = listOf(
        VoicePack(
            id = "piper-es_AR-daniela-high",
            family = ModelFamily.VITS_PIPER,
            url = BASE + "vits-piper-es_AR-daniela-high.tar.bz2",
            sha256 = "71cbf6b7f646ab74f3c51336151abef41e6c54467ac929ffdb19ed706a07dd7b",
            sizeBytes = 115_562_134,
            rootDir = "vits-piper-es_AR-daniela-high",
            modelFile = "es_AR-daniela-high.onnx",
            sampleRate = 22_050,
            license = "Datos: CC BY-SA 4.0 (OpenSLR 61). $PIPER_LESSAC_NOTE",
            licenseSource = "MODEL_CARD del paquete",
            commercialUse = CommercialUse.RESTRICTED,
            attribution = "Voz Daniela (Piper), datos OpenSLR 61, entrenada por larcanio.",
            modelVersion = "sherpa-tts-models/71cbf6b7",
            approxRamMb = 250,
        ),
        VoicePack(
            id = "piper-es_MX-claude-high",
            family = ModelFamily.VITS_PIPER,
            url = BASE + "vits-piper-es_MX-claude-high.tar.bz2",
            sha256 = "ec33fb689c248fe64810aab564cba97babf0f506672cfd404928d46e751a4721",
            sizeBytes = 67_207_890,
            rootDir = "vits-piper-es_MX-claude-high",
            modelFile = "es_MX-claude-high.onnx",
            sampleRate = 22_050,
            license = "Datos: Apache-2.0 (HirCoir/Piper-TTS-Spanish). Modelo base no documentado en la ficha.",
            licenseSource = "MODEL_CARD del paquete",
            commercialUse = CommercialUse.UNVERIFIED,
            attribution = "Voz Claude (Piper), datos de HirCoir.",
            modelVersion = "sherpa-tts-models/ec33fb68",
            approxRamMb = 150,
        ),
        VoicePack(
            id = "piper-es_MX-ald-medium",
            family = ModelFamily.VITS_PIPER,
            url = BASE + "vits-piper-es_MX-ald-medium.tar.bz2",
            sha256 = "c60cf7bc853eb01a875fba0756523fecf9d9f46c763b19785d223fc981fb4fb6",
            sizeBytes = 67_196_497,
            rootDir = "vits-piper-es_MX-ald-medium",
            modelFile = "es_MX-ald-medium.onnx",
            sampleRate = 22_050,
            license = "Datos: Unlicense. Ajustada desde davefx, a su vez derivada de lessac. $PIPER_LESSAC_NOTE",
            licenseSource = "MODEL_CARD del paquete",
            commercialUse = CommercialUse.RESTRICTED,
            attribution = "Voz Ald (Piper), datos de rmcpantoja.",
            modelVersion = "sherpa-tts-models/c60cf7bc",
            approxRamMb = 150,
        ),
        VoicePack(
            id = "piper-es_ES-davefx-medium",
            family = ModelFamily.VITS_PIPER,
            url = BASE + "vits-piper-es_ES-davefx-medium.tar.bz2",
            sha256 = "a3f6beb54a9cb893279f72978a22f807a4d9fc9c7848157b524d5cc7b7f58b22",
            sizeBytes = 67_184_952,
            rootDir = "vits-piper-es_ES-davefx-medium",
            modelFile = "es_ES-davefx-medium.onnx",
            sampleRate = 22_050,
            license = "Datos: CC0 (NabuCasa voice-datasets). $PIPER_LESSAC_NOTE",
            licenseSource = "MODEL_CARD del paquete",
            commercialUse = CommercialUse.RESTRICTED,
            attribution = "Voz Davefx (Piper), datos de NabuCasa.",
            modelVersion = "sherpa-tts-models/a3f6beb5",
            approxRamMb = 150,
        ),
        VoicePack(
            id = "piper-es_ES-miro-high",
            family = ModelFamily.VITS_PIPER,
            url = BASE + "vits-piper-es_ES-miro-high.tar.bz2",
            sha256 = "15c7593c9e6eed29b48df983708672091c6ce3556485f351c2eb917cf3e5c2db",
            sizeBytes = 67_162_898,
            rootDir = "vits-piper-es_ES-miro-high",
            modelFile = "es_ES-miro-high.onnx",
            sampleRate = 22_050,
            license = "CC BY-NC-SA 4.0 (no comercial). Datos sintéticos Jarbas/tts-train-synthetic-miro_es-ES; base OpenVoiceOS pt-PT miro.",
            licenseSource = "README del paquete",
            commercialUse = CommercialUse.RESTRICTED,
            attribution = "Voz Miro de OpenVoiceOS (CC BY-NC-SA 4.0).",
            modelVersion = "sherpa-tts-models/15c7593c",
            approxRamMb = 150,
        ),
        VoicePack(
            id = "supertonic-3-int8",
            family = ModelFamily.SUPERTONIC,
            url = BASE + "sherpa-onnx-supertonic-3-tts-int8-2026-05-11.tar.bz2",
            sha256 = "82fa96f91c4ef8abaae3a14a3f4153facf88bed821d1f7331cec2700f432c427",
            sizeBytes = 128_774_318,
            rootDir = "sherpa-onnx-supertonic-3-tts-int8-2026-05-11",
            modelFile = "text_encoder.int8.onnx",
            tokensFile = "unicode_indexer.bin",
            dataDir = "",
            voicesFile = "voice.bin",
            sampleRate = 44_100,
            license = "Modelo: OpenRAIL-M (Supertone Inc.); código: MIT. Permite uso comercial con restricciones de uso responsable.",
            licenseSource = "README y LICENSE del paquete; ficha de Supertone/supertonic-3",
            commercialUse = CommercialUse.CONDITIONAL,
            attribution = "Supertonic 3 de Supertone Inc. (OpenRAIL-M); conversión de k2-fsa/sherpa-onnx.",
            modelVersion = "sherpa-tts-models/82fa96f9",
            approxRamMb = 300,
        ),
        VoicePack(
            id = "kokoro-int8-multi-lang-v1_0",
            family = ModelFamily.KOKORO,
            url = BASE + "kokoro-int8-multi-lang-v1_0.tar.bz2",
            sha256 = "72c347230107ef8a31098ec4d468a605244beef5f1ed00db97efa13518800653",
            sizeBytes = 132_353_410,
            rootDir = "kokoro-int8-multi-lang-v1_0",
            modelFile = "model.int8.onnx",
            voicesFile = "voices.bin",
            sampleRate = 24_000,
            license = "Apache-2.0 (pesos de Kokoro-82M y paquete de sherpa-onnx)",
            licenseSource = "LICENSE del paquete y ficha de hexgrad/Kokoro-82M",
            commercialUse = CommercialUse.ALLOWED,
            attribution = "Kokoro-82M de hexgrad; conversión ONNX de k2-fsa/sherpa-onnx.",
            modelVersion = "sherpa-tts-models/72c34723",
            approxRamMb = 350,
        ),
        // KB My Voice: Pocket TTS español convertido en CI (myvoice-export, ejecución 47077606946).
        // Sin URL: la publicación está pendiente del propietario (D-030); por ahora solo se instala desde un archivo,
        // que se verifica contra este SHA-256 antes de extraerlo.
        VoicePack(
            id = "kb-myvoice-es",
            family = ModelFamily.POCKET,
            url = "",
            sha256 = "a007360835a59257e9898a8a583975ecc729e9b09357375267aff91661152a8c",
            sizeBytes = 80_821_164,
            rootDir = "kb-myvoice-es",
            modelFile = "lm_main.int8.onnx",
            tokensFile = "vocab.json",
            sampleRate = 24_000,
            license = "CC-BY-4.0 (pesos de Kyutai Pocket TTS, español)",
            licenseSource = "Ficha de kyutai/pocket-tts; README del paquete",
            commercialUse = CommercialUse.CONDITIONAL,
            attribution = "Pocket TTS de Kyutai (CC-BY-4.0); conversión ONNX con pocket-tts-onnx-export (MIT).",
            modelVersion = "kb-myvoice-es/a0073608",
            approxRamMb = 400,
        ),
    )

    val voices: List<NeuralVoice> = listOf(
        NeuralVoice("daniela", "piper-es_AR-daniela-high", "Daniela", "es-AR", "Argentina", VoiceGender.FEMALE),
        // Supertonic 3: un paquete, 10 estilos de voz (F1–F5 femeninos, M1–M5 masculinos, según tono medido),
        // español con lang="es". Se usan los nombres del modelo: no se atribuyen acentos que no fueron verificados.
        NeuralVoice("supertonic-f1", "supertonic-3-int8", "Supertonic Femenina F1", "es", "Español", VoiceGender.FEMALE, 0, "es"),
        NeuralVoice("supertonic-f2", "supertonic-3-int8", "Supertonic Femenina F2", "es", "Español", VoiceGender.FEMALE, 1, "es"),
        NeuralVoice("supertonic-f3", "supertonic-3-int8", "Supertonic Femenina F3", "es", "Español", VoiceGender.FEMALE, 2, "es"),
        NeuralVoice("supertonic-f4", "supertonic-3-int8", "Supertonic Femenina F4", "es", "Español", VoiceGender.FEMALE, 3, "es"),
        NeuralVoice("supertonic-f5", "supertonic-3-int8", "Supertonic Femenina F5", "es", "Español", VoiceGender.FEMALE, 4, "es"),
        NeuralVoice("supertonic-m1", "supertonic-3-int8", "Supertonic Masculina M1", "es", "Español", VoiceGender.MALE, 5, "es"),
        NeuralVoice("supertonic-m2", "supertonic-3-int8", "Supertonic Masculina M2", "es", "Español", VoiceGender.MALE, 6, "es"),
        NeuralVoice("supertonic-m3", "supertonic-3-int8", "Supertonic Masculina M3", "es", "Español", VoiceGender.MALE, 7, "es"),
        NeuralVoice("supertonic-m4", "supertonic-3-int8", "Supertonic Masculina M4", "es", "Español", VoiceGender.MALE, 8, "es"),
        NeuralVoice("supertonic-m5", "supertonic-3-int8", "Supertonic Masculina M5", "es", "Español", VoiceGender.MALE, 9, "es"),
        NeuralVoice("claude", "piper-es_MX-claude-high", "Claude", "es-MX", "México", VoiceGender.FEMALE),
        NeuralVoice("ald", "piper-es_MX-ald-medium", "Ald", "es-MX", "México", VoiceGender.MALE),
        NeuralVoice("miro", "piper-es_ES-miro-high", "Miro", "es-ES", "España", VoiceGender.MALE),
        NeuralVoice("davefx", "piper-es_ES-davefx-medium", "Davefx", "es-ES", "España", VoiceGender.MALE),
        NeuralVoice("kokoro-dora", "kokoro-int8-multi-lang-v1_0", "Dora", "es", "Español", VoiceGender.FEMALE, 28, "es"),
        NeuralVoice("kokoro-alex", "kokoro-int8-multi-lang-v1_0", "Alex", "es", "Español", VoiceGender.MALE, 29, "es"),
        NeuralVoice("kokoro-santa", "kokoro-int8-multi-lang-v1_0", "Santa", "es", "Español", VoiceGender.MALE, 53, "es"),
    )

    /** Voz recomendada por defecto (elegida por el propietario por su naturalidad). */
    const val DEFAULT_VOICE_ID = "daniela"

    /**
     * Voces creadas en el teléfono (KB My Voice). La app registra el proveedor al iniciar; no forman parte
     * de [voices] porque dependen de una grabación local.
     */
    @Volatile var localVoices: () -> List<NeuralVoice> = { emptyList() }

    fun pack(id: String): VoicePack? = packs.firstOrNull { it.id == id }
    fun voice(id: String): NeuralVoice? = voices.firstOrNull { it.id == id } ?: localVoices().firstOrNull { it.id == id }
}
