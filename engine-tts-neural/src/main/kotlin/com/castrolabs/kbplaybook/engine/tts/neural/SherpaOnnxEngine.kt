package com.castrolabs.kbplaybook.engine.tts.neural

import com.castrolabs.kbplaybook.core.model.EngineCapabilities
import com.castrolabs.kbplaybook.core.model.EngineKind
import com.castrolabs.kbplaybook.core.model.VoiceDescriptor
import com.castrolabs.kbplaybook.engine.cache.PauseShaper
import com.castrolabs.kbplaybook.engine.cache.WavWriter
import com.castrolabs.kbplaybook.engine.tts.NarrationEvent
import com.castrolabs.kbplaybook.engine.tts.SpeakRequest
import com.castrolabs.kbplaybook.engine.tts.SynthesisParams
import com.castrolabs.kbplaybook.engine.tts.TtsEngine
import com.castrolabs.kbplaybook.engine.voicepack.ModelFamily
import com.castrolabs.kbplaybook.engine.voicepack.NeuralVoice
import com.castrolabs.kbplaybook.engine.voicepack.VoiceCatalog
import com.castrolabs.kbplaybook.engine.voicepack.VoicePack
import com.castrolabs.kbplaybook.engine.voicepack.VoicePackInstaller
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsKokoroModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsPocketModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsSupertonicModelConfig
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Resultado medido de una síntesis: base de las métricas de RTF del informe de rendimiento.
 * [cpuMs] es el tiempo de CPU de todo el proceso durante la llamada (suma de hilos; incluye el resto de la app),
 * la mejor aproximación local al consumo de energía de la inferencia.
 */
data class SynthesisStats(
    val synthesisMs: Long,
    val audioMs: Long,
    val cpuMs: Long = 0,
    val threads: Int = 0,
    val spinning: Boolean = true,
    /** Tiempo de carga del modelo si esta llamada lo cargó; 0 si ya estaba cargado. */
    val loadMs: Long = 0,
) {
    val rtf: Double get() = if (audioMs == 0L) 0.0 else synthesisMs.toDouble() / audioMs
    /** Segundos de CPU por segundo de audio generado. */
    val cpuPerAudio: Double get() = if (audioMs == 0L) 0.0 else cpuMs.toDouble() / audioMs
}

/**
 * Motor neuronal local basado en sherpa-onnx (VITS/Piper y Kokoro).
 *
 * Sintetiza a PCM en memoria y escribe WAV; la reproducción la hace el reproductor de la app a partir de
 * la caché. No ofrece reproducción directa (`speak` devuelve false): la UI lo sabe por las capacidades.
 */
class SherpaOnnxEngine(
    private val installer: VoicePackInstaller,
    numThreads: Int = defaultThreads(),
    /**
     * Carpeta privada donde se escribe la configuración de sesión de ONNX Runtime. Sin ella no se puede
     * desactivar la espera activa de los hilos y se usa la configuración por defecto de sherpa-onnx.
     */
    private val runtimeDir: File? = null,
) : TtsEngine {

    override val engineId = "sherpa-onnx"
    override val kind = EngineKind.LOCAL_NEURAL
    override val capabilities = EngineCapabilities(
        supportsSpeechRate = true,
        supportsPitch = false, // los modelos VITS/Kokoro no exponen tono
        supportsPcmOutput = true,
        supportsSynthesisToFile = true,
        requiresNetwork = false,
    )
    override val events: Flow<NarrationEvent> = emptyFlow()

    private val mutex = Mutex()
    private var loadedPackId: String? = null

    /** Hilos de inferencia (perfil de rendimiento). Un cambio se aplica al cargar el modelo la próxima vez. */
    @Volatile var numThreads: Int = numThreads.coerceIn(1, 8)
        private set

    /**
     * Espera activa de los hilos de ONNX Runtime entre operaciones. sherpa-onnx 1.13.6 no la toca, así que por
     * defecto queda activada: los hilos auxiliares siguen girando (consumiendo CPU) mientras esperan trabajo.
     * Desactivarla solo es posible con [runtimeDir].
     */
    @Volatile var allowSpinning: Boolean = true
        private set

    /** Cambia los hilos; si había un modelo cargado con otro valor, se libera para recargarlo (sin cortar una síntesis). */
    suspend fun setThreads(n: Int) = setRuntime(n, allowSpinning)

    /** Hilos y espera activa. Si cambian, el modelo se libera y se recarga en la próxima síntesis. */
    suspend fun setRuntime(threads: Int, spinning: Boolean) {
        val v = threads.coerceIn(1, 8)
        val spin = spinning || runtimeDir == null
        if (v == numThreads && spin == allowSpinning) return
        mutex.withLock {
            numThreads = v
            allowSpinning = spin
            tts?.release(); tts = null; loadedPackId = null
        }
    }

    /**
     * Proveedor "cpu" o "cpu:<archivo>" con entradas de sesión de ONNX Runtime. sherpa-onnx termina el proceso
     * si el archivo indicado no se puede abrir, así que solo se usa tras escribirlo y comprobar que existe.
     */
    private fun provider(): String {
        if (allowSpinning) return "cpu"
        val dir = runtimeDir ?: return "cpu"
        return runCatching {
            dir.mkdirs()
            val f = File(dir, "ort-session.cfg")
            val content = "SessionConfig.session.intra_op.allow_spinning=0\nSessionConfig.session.inter_op.allow_spinning=0\n"
            if (!f.isFile || f.readText() != content) f.writeText(content)
            check(f.isFile && f.canRead())
            "cpu:" + f.absolutePath
        }.getOrDefault("cpu")
    }
    private var tts: OfflineTts? = null
    private var voice: NeuralVoice? = null

    @Volatile var lastStats: SynthesisStats? = null
        private set

    override suspend fun initialize(): Result<Unit> = Result.success(Unit)

    /** Voces del catálogo cuyo paquete está instalado. */
    override suspend fun voices(): List<VoiceDescriptor> = VoiceCatalog.voices
        .filter { v -> VoiceCatalog.pack(v.packId)?.let(installer::isInstalled) == true }
        .map { it.toDescriptor() }

    override fun selectVoice(voice: VoiceDescriptor): Boolean {
        val v = VoiceCatalog.voice(voice.id) ?: return false
        val pack = VoiceCatalog.pack(v.packId) ?: return false
        if (!installer.isInstalled(pack)) return false
        this.voice = v
        return true
    }

    val selectedVoice: NeuralVoice? get() = voice

    override fun speak(requests: List<SpeakRequest>, params: SynthesisParams, flush: Boolean): Boolean = false

    /** Sintetiza [request] y escribe un WAV mono de 16 bits en [target]. */
    override suspend fun synthesizeToFile(request: SpeakRequest, params: SynthesisParams, target: File): Result<File> =
        synthesizeToFile(request, params, target, trailingSilenceMs = 0)

    suspend fun synthesizeToFile(
        request: SpeakRequest,
        params: SynthesisParams,
        target: File,
        trailingSilenceMs: Int,
    ): Result<File> {
        val v = voice ?: return Result.failure(IllegalStateException("No hay una voz neuronal seleccionada"))
        return synthesizeToFile(v, request, params, target, trailingSilenceMs)
    }

    /**
     * Sintetiza con una voz explícita. Varias fuentes (reproductor y preparación en segundo plano) pueden
     * compartir el motor: las llamadas se serializan y el modelo solo se recarga si cambia el paquete.
     */
    suspend fun synthesizeToFile(
        v: NeuralVoice,
        request: SpeakRequest,
        params: SynthesisParams,
        target: File,
        trailingSilenceMs: Int,
    ): Result<File> = withContext(Dispatchers.Default) {
        runCatching {
            val pack = VoiceCatalog.pack(v.packId) ?: error("Paquete desconocido ${v.packId}")
            check(installer.isInstalled(pack)) { "La voz ${v.id} no está instalada" }
            mutex.withLock {
                val l0 = System.nanoTime()
                val wasLoaded = loadedPackId == v.packId && tts != null
                val engine = ensureLoaded(v)
                val loadMs = if (wasLoaded) 0L else (System.nanoTime() - l0) / 1_000_000
                val cpu0 = android.os.Process.getElapsedCpuTime()
                val t0 = System.nanoTime()
                val speed = params.speechRate.coerceIn(0.5f, 3.0f)
                val audio = when (pack.family) {
                    ModelFamily.SUPERTONIC -> engine.generateWithConfig(
                        if (joinCompoundTens) SupertonicText.prepare(request.text, v.modelLang ?: "es") else request.text,
                        GenerationConfig(
                            sid = v.speakerId, speed = speed, numSteps = SUPERTONIC_STEPS,
                            extra = mapOf("lang" to (v.modelLang ?: "es")) +
                                (supertonicMaxLen?.let { mapOf("max_len" to it.toString()) } ?: emptyMap()),
                        ),
                    )
                    ModelFamily.POCKET -> {
                        val text = PocketText.prepare(request.text)
                        check(text.isNotEmpty()) { "Fragmento sin texto pronunciable" }
                        val (ref, refRate) = reference(v)
                        engine.generateWithConfig(
                            text,
                            GenerationConfig(
                                speed = speed, referenceAudio = ref, referenceSampleRate = refRate,
                                numSteps = POCKET_STEPS, extra = mapOf("temperature" to POCKET_TEMPERATURE),
                            ),
                        )
                    }
                    else -> engine.generate(request.text, v.speakerId, speed)
                }
                val synthMs = (System.nanoTime() - t0) / 1_000_000
                val cpuMs = android.os.Process.getElapsedCpuTime() - cpu0
                val samples = audio.samples.let { raw ->
                    if (pack.family == ModelFamily.SUPERTONIC && shapePauses && raw.isNotEmpty())
                        PauseShaper.shape(raw, audio.sampleRate, keep = PauseShaper.punctuationPauses(request.text)).samples
                    else raw
                }
                check(samples.isNotEmpty()) { "El motor no generó audio" }
                WavWriter.writeMono16(target, samples, audio.sampleRate, trailingSilenceMs)
                lastStats = SynthesisStats(synthMs, samples.size * 1000L / audio.sampleRate, cpuMs, numThreads, allowSpinning, loadMs)
            }
            target
        }
    }

    private var refPath: String? = null
    private var refStamp = 0L
    private var refAudio: Pair<FloatArray, Int>? = null

    /** Grabación de referencia de Pocket, leída una vez y reutilizada mientras el archivo no cambie. */
    private fun reference(v: NeuralVoice): Pair<FloatArray, Int> {
        val f = File(v.referenceAudio ?: error("La voz ${v.id} no tiene grabación de referencia"))
        check(f.isFile) { "La grabación de referencia no existe" }
        val cached = refAudio
        if (cached != null && refPath == f.path && refStamp == f.lastModified()) return cached
        val loaded = WavWriter.readMono16(f)
        refPath = f.path; refStamp = f.lastModified(); refAudio = loaded
        return loaded
    }

    /** Clave de versión del modelo para la caché de audio. */
    /** Grafía simple de los números compuestos para Supertonic (Fase 9.2). Solo las pruebas comparativas la apagan. */
    @Volatile var joinCompoundTens: Boolean = true

    /** Acorta las pausas que Supertonic inventa sin signo en el texto ([PauseShaper]). Solo las pruebas la apagan. */
    @Volatile var shapePauses: Boolean = true

    /** `max_len` de Supertonic ([SupertonicText.MAX_LEN]); null usa el de sherpa-onnx (solo para pruebas comparativas). */
    @Volatile var supertonicMaxLen: Int? = SupertonicText.MAX_LEN

    /** Parte de la clave de caché que depende del texto: solo si los ajustes de Supertonic lo cambian. */
    fun cacheSuffixFor(v: NeuralVoice, text: String): String =
        if (VoiceCatalog.pack(v.packId)?.family == ModelFamily.SUPERTONIC && (
                (joinCompoundTens && SupertonicText.prepare(text, v.modelLang ?: "es") != text) ||
                    (supertonicMaxLen != null && text.length > SupertonicText.DEFAULT_MAX_LEN)
                )
        ) "st${SupertonicText.VERSION}" else ""

    fun modelVersionFor(v: NeuralVoice): String =
        (VoiceCatalog.pack(v.packId)?.modelVersion ?: "desconocido") + (v.referenceFingerprint?.let { "+ref:$it" } ?: "") +
            // Las pausas acortadas cambian todo el audio de Supertonic: se regenera una vez.
            (if (shapePauses && VoiceCatalog.pack(v.packId)?.family == ModelFamily.SUPERTONIC) "+ps1" else "")

    private fun ensureLoaded(v: NeuralVoice): OfflineTts {
        if (loadedPackId == v.packId && tts != null) return tts!!
        tts?.release()
        tts = null
        val pack = VoiceCatalog.pack(v.packId) ?: error("Paquete desconocido ${v.packId}")
        val dir = installer.installDir(pack)
        tts = OfflineTts(null, configFor(pack, v, dir))
        loadedPackId = v.packId
        return tts!!
    }

    private fun configFor(pack: VoicePack, v: NeuralVoice, dir: File): OfflineTtsConfig {
        fun p(name: String) = File(dir, name).absolutePath
        val model = when (pack.family) {
            ModelFamily.VITS_PIPER -> OfflineTtsModelConfig(
                vits = OfflineTtsVitsModelConfig(model = p(pack.modelFile), tokens = p(pack.tokensFile), dataDir = p(pack.dataDir)),
                numThreads = numThreads, debug = false, provider = provider(),
            )
            ModelFamily.KOKORO -> OfflineTtsModelConfig(
                kokoro = OfflineTtsKokoroModelConfig(
                    model = p(pack.modelFile), voices = p(pack.voicesFile ?: "voices.bin"),
                    tokens = p(pack.tokensFile), dataDir = p(pack.dataDir), lang = v.modelLang ?: "",
                ),
                numThreads = numThreads, debug = false, provider = provider(),
            )
            ModelFamily.SUPERTONIC -> OfflineTtsModelConfig(
                supertonic = OfflineTtsSupertonicModelConfig(
                    durationPredictor = p("duration_predictor.int8.onnx"),
                    textEncoder = p("text_encoder.int8.onnx"),
                    vectorEstimator = p("vector_estimator.int8.onnx"),
                    vocoder = p("vocoder.int8.onnx"),
                    ttsJson = p("tts.json"),
                    unicodeIndexer = p("unicode_indexer.bin"),
                    voiceStyle = p(pack.voicesFile ?: "voice.bin"),
                ),
                numThreads = numThreads, debug = false, provider = provider(),
            )
            ModelFamily.POCKET -> OfflineTtsModelConfig(
                pocket = OfflineTtsPocketModelConfig(
                    lmFlow = p("lm_flow.int8.onnx"),
                    lmMain = p("lm_main.int8.onnx"),
                    encoder = p("encoder.onnx"),
                    decoder = p("decoder.int8.onnx"),
                    textConditioner = p("text_conditioner.onnx"),
                    vocabJson = p("vocab.json"),
                    tokenScoresJson = p("token_scores.json"),
                ),
                numThreads = numThreads, debug = false, provider = provider(),
            )
        }
        // maxNumSentences=1: cada llamada recibe ya un segmento preparado por engine-text.
        return OfflineTtsConfig(model = model, maxNumSentences = 1)
    }

    override fun stop() = Unit

    override fun shutdown() {
        // Libera el modelo sin interrumpir una síntesis en curso.
        if (mutex.tryLock()) {
            try { tts?.release(); tts = null; loadedPackId = null } finally { mutex.unlock() }
        }
    }

    companion object {
        /** Pasos de difusión de Supertonic: 5 da buena calidad con RTF ≈ 0,12 en CPU de servidor. */
        const val SUPERTONIC_STEPS = 5

        /** Pocket: 5 pasos de flujo y temperatura 0,7, como el ejemplo oficial de sherpa-onnx. */
        const val POCKET_STEPS = 5
        const val POCKET_TEMPERATURE = "0.7"

        fun defaultThreads(): Int = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4)

        fun NeuralVoice.toDescriptor() = VoiceDescriptor(
            id = id,
            engineId = "sherpa-onnx",
            engineKind = EngineKind.LOCAL_NEURAL,
            displayName = "$displayName · $accentLabel",
            languageTag = languageTag,
            requiresNetwork = false,
            license = VoiceCatalog.pack(packId)?.license,
        )
    }
}
