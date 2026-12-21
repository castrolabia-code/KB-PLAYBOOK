package com.castrolabs.kbplaybook

import android.app.Application
import android.content.Context
import kotlinx.coroutines.launch
import androidx.core.content.edit
import com.castrolabs.kbplaybook.engine.tts.neural.SherpaOnnxEngine
import com.castrolabs.kbplaybook.engine.cache.AudioSegmentCache
import com.castrolabs.kbplaybook.engine.voicepack.VoicePackInstaller
import com.castrolabs.kbplaybook.narration.PositionStore
import java.io.File

/** Contenedor de dependencias de la app (sin framework de inyección en esta etapa). */
class KbApp : Application() {
    lateinit var graph: AppGraph
        private set

    /** Android 10–12: el idioma elegido en Ajustes también vale para notificaciones y Android Auto. */
    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(com.castrolabs.kbplaybook.settings.AppLanguage.wrap(base))
    }

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
    }
}

class AppGraph(app: Application) {
    val voiceInstaller = VoicePackInstaller(
        voicesRoot = File(app.filesDir, "voices"),
        downloadsDir = File(app.cacheDir, "voice-downloads"),
    )
    val audioCache = AudioSegmentCache(File(app.filesDir, "audio-cache"), maxBytes = DEFAULT_CACHE_BYTES)
    val positions = PositionStore(app)
    val books = com.castrolabs.kbplaybook.library.BookStore(app)
    val database = com.castrolabs.kbplaybook.core.database.KbDatabase.create(app)
    val library = com.castrolabs.kbplaybook.library.LibraryRepository(database, books)
    val playlists = com.castrolabs.kbplaybook.extras.Playlists(database)
    val readerPrefs = com.castrolabs.kbplaybook.reader.ReaderPrefsStore(app)
    val backups = com.castrolabs.kbplaybook.extras.BackupManager(app, database, com.castrolabs.kbplaybook.BuildConfig.VERSION_NAME)

    /** Ámbito de la aplicación para trabajos que no dependen de una pantalla (importaciones). */
    val appScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main)
    val settings = com.castrolabs.kbplaybook.settings.AppSettings(app)
    val voiceSettings = com.castrolabs.kbplaybook.narration.VoiceSettings(app)
    val playback by lazy { com.castrolabs.kbplaybook.narration.PlaybackManager(app, this, appScope) }
    val coverSettings = com.castrolabs.kbplaybook.covers.CoverSettings(app)
    val coverFinder = com.castrolabs.kbplaybook.covers.CoverFinder(database, com.castrolabs.kbplaybook.covers.CoverStorage(app))
    val importer = com.castrolabs.kbplaybook.library.ImportManager(appScope, library) { bookId ->
        // Modo automático al importar: solo con consentimiento y sin bloquear la importación.
        if (coverSettings.autoOnImport) appScope.launch { coverFinder.auto(bookId, coverSettings.autoAssignHigh) }
    }

    /** Diccionario de pronunciación del usuario (Voice Lab); se aplica a toda síntesis. */
    val pronunciation = com.castrolabs.kbplaybook.narration.PronunciationStore(File(app.filesDir, "pronunciation.tsv"))

    /** KB Smart Pronunciation: reglas de números, fechas, unidades y abreviaturas (Fase 9.1). */
    val normalizerSettings = com.castrolabs.kbplaybook.narration.NormalizerSettings(app)

    /**
     * Antes de sintetizar: primero el diccionario del usuario (sus reglas mandan) y luego el normalizador de números.
     * Todas las voces del catálogo son en español; el normalizador es independiente del motor.
     */
    fun pronounce(s: com.castrolabs.kbplaybook.narration.SegmentSynthesizer) =
        com.castrolabs.kbplaybook.narration.PronouncingSynthesizer.wrap(
            com.castrolabs.kbplaybook.narration.NormalizingSynthesizer.wrap(s, normalizerSettings.options.value),
            pronunciation.dictionary.value,
        )

    /**
     * Sintetizador neuronal completo para [voice]: diccionario de pronunciación y, si hay una voz de diálogos del mismo
     * paquete, narrador y diálogos con voces distintas. Lo usan la narración, el modo preparado y la exportación.
     */
    fun neuralSynth(voice: com.castrolabs.kbplaybook.engine.voicepack.NeuralVoice): com.castrolabs.kbplaybook.narration.SegmentSynthesizer {
        val base = pronounce(com.castrolabs.kbplaybook.narration.NeuralSynthesizer(neural, voice))
        val d = dialogueVoiceFor(voice) ?: return base
        return com.castrolabs.kbplaybook.narration.DialogueSynthesizer(base, pronounce(com.castrolabs.kbplaybook.narration.NeuralSynthesizer(neural, d)))
    }

    fun dialogueVoiceFor(voice: com.castrolabs.kbplaybook.engine.voicepack.NeuralVoice) =
        voiceSettings.dialogueVoiceId?.let(com.castrolabs.kbplaybook.engine.voicepack.VoiceCatalog::voice)
            ?.takeIf { it.packId == voice.packId && it.id != voice.id }

    /** Motor neuronal compartido: un único modelo cargado en memoria para toda la app. */
    val neural = SherpaOnnxEngine(voiceInstaller, runtimeDir = File(app.noBackupFilesDir, "onnx"))

    /** KB My Voice: grabación de referencia privada; su voz se resuelve como una voz más del catálogo. */
    val myVoice = com.castrolabs.kbplaybook.myvoice.MyVoiceStore(File(app.filesDir, "myvoice")).also { store ->
        com.castrolabs.kbplaybook.engine.voicepack.VoiceCatalog.localVoices = { listOfNotNull(store.voice()) }
    }

    private val pinPrefs = app.getSharedPreferences("kb_cache_pins", Context.MODE_PRIVATE)

    /** Datos del teléfono para el perfil automático. */
    private val device: Triple<Long, Int, Boolean> = run {
        val am = app.getSystemService(android.app.ActivityManager::class.java)
        val mi = android.app.ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        Triple(mi.totalMem / (1024 * 1024), Runtime.getRuntime().availableProcessors(), am.isLowRamDevice)
    }

    /** Perfil de rendimiento efectivo (§25): se recalcula al cambiarlo en Ajustes. */
    val performance: kotlinx.coroutines.flow.StateFlow<com.castrolabs.kbplaybook.settings.PerformancePlan> =
        kotlinx.coroutines.flow.MutableStateFlow(planFor(settings.value.performance)).also { flow ->
            appScope.launch { settings.state.collect { flow.value = planFor(it.performance) } }
        }

    fun planFor(p: com.castrolabs.kbplaybook.settings.PerformanceProfile) =
        com.castrolabs.kbplaybook.settings.PerformancePlan.resolve(p, device.first, device.second, device.third)

    /** Temperatura del teléfono según Android (Fase 9.1). */
    val thermal = com.castrolabs.kbplaybook.narration.ThermalMonitor(app)

    /** Gobernador de la inferencia neuronal: hilos según temperatura, narración primero, descansos. */
    val inference = com.castrolabs.kbplaybook.narration.InferenceGovernor(thermal, { performance.value.synthesisThreads }) { threads, spinning ->
        neural.setRuntime(threads, spinning)
    }

    /** Voice Lab: resultados de la prueba local de eficiencia y valoraciones del usuario. */
    val voiceBench = com.castrolabs.kbplaybook.narration.VoiceBenchStore(app)
    val benchmark by lazy {
        com.castrolabs.kbplaybook.narration.VoiceBenchmark(app, neural, voiceInstaller, thermal) { inference.beforeSynthesis() }
    }

    init {
        // Hilos iniciales para toda síntesis (también exportación y vista previa); el gobernador los ajusta luego.
        appScope.launch {
            performance.collect {
                neural.setRuntime(com.castrolabs.kbplaybook.narration.SynthesisPolicy.threads(it.synthesisThreads, thermal.level.value), false)
            }
        }
        pinPrefs.getStringSet("pinned", emptySet()).orEmpty().forEach(audioCache::pin)
    }

    /** Conserva el audio de un libro frente a la limpieza automática (modo preparado). */
    fun pinBook(bookId: String, pinned: Boolean) {
        if (pinned) audioCache.pin(bookId) else audioCache.unpin(bookId)
        pinPrefs.edit { putStringSet("pinned", audioCache.pinnedBooks) }
    }

    companion object {
        const val DEFAULT_CACHE_BYTES = 1024L * 1024 * 1024 // 1 GiB, configurable en Ajustes (fase 4)
    }
}
