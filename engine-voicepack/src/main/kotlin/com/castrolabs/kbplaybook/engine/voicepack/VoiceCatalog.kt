package com.castrolabs.kbplaybook.engine.voicepack

/** Arquitectura del modelo dentro del paquete. */
enum class ModelFamily { VITS_PIPER, KOKORO }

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

enum class VoiceGender { FEMALE, MALE }

/** Voz seleccionable por el usuario: paquete + hablante. */
data class NeuralVoice(
    val id: String,
    val packId: String,
    val displayName: String,
    val languageTag: String,
    val accentLabel: String,
    val gender: VoiceGender,
    val speakerId: Int = 0,
    /** Idioma que el fonemizador debe usar (solo Kokoro). */
    val kokoroLang: String? = null,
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
    )

    val voices: List<NeuralVoice> = listOf(
        NeuralVoice("daniela", "piper-es_AR-daniela-high", "Daniela", "es-AR", "Argentina", VoiceGender.FEMALE),
        NeuralVoice("claude", "piper-es_MX-claude-high", "Claude", "es-MX", "México", VoiceGender.FEMALE),
        NeuralVoice("ald", "piper-es_MX-ald-medium", "Ald", "es-MX", "México", VoiceGender.MALE),
        NeuralVoice("davefx", "piper-es_ES-davefx-medium", "Davefx", "es-ES", "España", VoiceGender.MALE),
        NeuralVoice("kokoro-dora", "kokoro-int8-multi-lang-v1_0", "Dora", "es", "Español neutro", VoiceGender.FEMALE, 28, "es"),
        NeuralVoice("kokoro-alex", "kokoro-int8-multi-lang-v1_0", "Alex", "es", "Español neutro", VoiceGender.MALE, 29, "es"),
        NeuralVoice("kokoro-santa", "kokoro-int8-multi-lang-v1_0", "Santa", "es", "Español neutro", VoiceGender.MALE, 53, "es"),
    )

    fun pack(id: String): VoicePack? = packs.firstOrNull { it.id == id }
    fun voice(id: String): NeuralVoice? = voices.firstOrNull { it.id == id }
}
