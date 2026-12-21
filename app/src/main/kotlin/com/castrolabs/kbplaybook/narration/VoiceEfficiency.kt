package com.castrolabs.kbplaybook.narration

import android.content.Context
import android.os.Build
import android.os.Debug
import com.castrolabs.kbplaybook.engine.cache.WavWriter
import com.castrolabs.kbplaybook.engine.tts.AndroidSystemTtsEngine
import com.castrolabs.kbplaybook.engine.tts.SpeakRequest
import com.castrolabs.kbplaybook.engine.tts.SynthesisParams
import com.castrolabs.kbplaybook.engine.tts.neural.SherpaOnnxEngine
import com.castrolabs.kbplaybook.engine.voicepack.NeuralVoice
import com.castrolabs.kbplaybook.engine.voicepack.VoiceCatalog
import com.castrolabs.kbplaybook.engine.voicepack.VoicePackInstaller
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File

/** Id de la fila del motor de voz de Android en la comparación. */
const val SYSTEM_VOICE_ID = "system"

/**
 * Medición real de una voz en este teléfono (prueba local voluntaria de Voice Lab). Los campos nulos no se pudieron
 * medir (p. ej. la CPU del motor de Android, que corre en otro proceso); nunca se rellenan con estimaciones.
 */
data class VoiceMeasurement(
    val voiceId: String,
    /** Tiempo de síntesis / duración del audio (menor es más rápido; < 1 = más rápido que el tiempo real). */
    val rtf: Double,
    /** Segundos de CPU del proceso por segundo de audio: aproximación local del consumo de energía. */
    val cpuPerAudio: Double?,
    val loadMs: Long?,
    /** Memoria nativa que ocupó el modelo al cargarse (MB). */
    val memoryMb: Int?,
    val sizeMb: Int?,
    val threads: Int?,
    val thermalStart: ThermalLevel,
    val thermalEnd: ThermalLevel,
    val audioMs: Long,
    val measuredAt: Long,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("rtf", rtf); cpuPerAudio?.let { put("cpu", it) }; loadMs?.let { put("load", it) }; memoryMb?.let { put("mem", it) }
        sizeMb?.let { put("size", it) }; threads?.let { put("threads", it) }
        put("t0", thermalStart.name); put("t1", thermalEnd.name); put("audio", audioMs); put("at", measuredAt)
    }

    companion object {
        fun fromJson(id: String, o: JSONObject) = VoiceMeasurement(
            id, o.getDouble("rtf"), o.optDouble("cpu").takeUnless { it.isNaN() }, o.optLong("load", -1).takeIf { it >= 0 },
            o.optInt("mem", -1).takeIf { it >= 0 }, o.optInt("size", -1).takeIf { it >= 0 }, o.optInt("threads", -1).takeIf { it > 0 },
            runCatching { ThermalLevel.valueOf(o.getString("t0")) }.getOrDefault(ThermalLevel.UNKNOWN),
            runCatching { ThermalLevel.valueOf(o.getString("t1")) }.getOrDefault(ThermalLevel.UNKNOWN),
            o.optLong("audio"), o.optLong("at"),
        )
    }
}

/**
 * Categoría de eficiencia. Se calcula **solo** a partir de una medición de este teléfono (y, para "Alta calidad", de la
 * valoración de naturalidad que hace el propio usuario); sin medición no hay categoría. Los umbrales son criterios de
 * la app, no datos del fabricante.
 */
enum class EfficiencyCategory { ENERGY_SAVER, BALANCED, HIGH_QUALITY, INTENSIVE }

object VoiceEfficiency {
    /** Por encima de esto la voz no sigue el ritmo con margen: mejor preparar el audio antes. */
    const val IMMEDIATE_MAX_RTF = 0.7
    const val SAVER_MAX_CPU = 0.3
    const val SAVER_MAX_RTF = 0.35
    const val INTENSIVE_MIN_CPU = 1.2

    fun categorize(m: VoiceMeasurement?, userRating: Int?): EfficiencyCategory? {
        m ?: return null
        // Sin CPU medida (la voz del sistema corre en otro proceso) no hay base para una categoría de consumo.
        val cpu = m.cpuPerAudio ?: return if ((userRating ?: 0) >= 4) EfficiencyCategory.HIGH_QUALITY else null
        return when {
            m.rtf > IMMEDIATE_MAX_RTF || cpu > INTENSIVE_MIN_CPU -> EfficiencyCategory.INTENSIVE
            cpu <= SAVER_MAX_CPU && m.rtf <= SAVER_MAX_RTF -> EfficiencyCategory.ENERGY_SAVER
            (userRating ?: 0) >= 4 -> EfficiencyCategory.HIGH_QUALITY
            else -> EfficiencyCategory.BALANCED
        }
    }

    /** Apta para narración inmediata en este teléfono según lo medido (null = sin medir). */
    fun immediateOk(m: VoiceMeasurement?): Boolean? = m?.let { it.rtf <= IMMEDIATE_MAX_RTF }

    /** El modo preparado genera audio con voces neuronales; el motor de Android no se puede preparar. */
    fun prepareOk(voiceId: String): Boolean = voiceId != SYSTEM_VOICE_ID

    enum class Sort { EFFICIENCY, NATURALNESS, LANGUAGE, RESOURCES }

    /** Orden estable: lo no medido (o sin valoración) va al final. */
    fun <T> sort(items: List<T>, sort: Sort, id: (T) -> String, accent: (T) -> String, bench: Map<String, VoiceMeasurement>, ratings: Map<String, Int>): List<T> =
        when (sort) {
            Sort.EFFICIENCY -> items.sortedWith(compareBy<T> { bench[id(it)]?.let { m -> m.cpuPerAudio ?: m.rtf } ?: Double.MAX_VALUE })
            Sort.NATURALNESS -> items.sortedWith(compareByDescending<T> { ratings[id(it)] ?: 0 })
            Sort.LANGUAGE -> items.sortedWith(compareBy(accent))
            Sort.RESOURCES -> items.sortedWith(compareBy<T> { bench[id(it)]?.let { m -> (m.memoryMb ?: 0) + (m.sizeMb ?: 0) } ?: Int.MAX_VALUE })
        }
}

/** Resultados de la prueba local y valoraciones de naturalidad del usuario, guardados en el teléfono. */
class VoiceBenchStore(context: Context) {
    private val prefs = context.getSharedPreferences("kb_voice_bench", Context.MODE_PRIVATE)
    private val _results = MutableStateFlow(load())
    val results: StateFlow<Map<String, VoiceMeasurement>> = _results.asStateFlow()
    private val _ratings = MutableStateFlow(loadRatings())
    val ratings: StateFlow<Map<String, Int>> = _ratings.asStateFlow()

    private fun load(): Map<String, VoiceMeasurement> = runCatching {
        val o = JSONObject(prefs.getString("results", "{}")!!)
        o.keys().asSequence().associateWith { VoiceMeasurement.fromJson(it, o.getJSONObject(it)) }
    }.getOrDefault(emptyMap())

    private fun loadRatings(): Map<String, Int> = runCatching {
        val o = JSONObject(prefs.getString("ratings", "{}")!!)
        o.keys().asSequence().associateWith { o.getInt(it).coerceIn(1, 5) }
    }.getOrDefault(emptyMap())

    fun put(m: VoiceMeasurement) {
        val all = _results.value + (m.voiceId to m)
        prefs.edit().putString("results", JSONObject().apply { all.forEach { (k, v) -> put(k, v.toJson()) } }.toString()).apply()
        _results.value = all
    }

    fun rate(voiceId: String, stars: Int?) {
        val all = if (stars == null) _ratings.value - voiceId else _ratings.value + (voiceId to stars.coerceIn(1, 5))
        prefs.edit().putString("ratings", JSONObject(all.mapValues { it.value }).toString()).apply()
        _ratings.value = all
    }

    fun clear() { prefs.edit().remove("results").apply(); _results.value = emptyMap() }
}

/** Estado de la prueba local. */
sealed interface BenchState {
    data object Idle : BenchState
    data class Running(val voiceId: String, val index: Int, val total: Int) : BenchState
    data class Done(val measured: Int, val stoppedByHeat: Boolean, val cancelled: Boolean) : BenchState
}

/**
 * Prueba local voluntaria y acotada: el mismo texto sintético con cada voz instalada (3 frases, ~15 s de audio por voz),
 * con descanso entre voces. Se interrumpe si el teléfono pasa a temperatura MODERADA o más.
 */
class VoiceBenchmark(
    private val context: Context,
    private val engine: SherpaOnnxEngine,
    private val installer: VoicePackInstaller,
    private val thermal: ThermalMonitor?,
    private val prepareEngine: suspend () -> Unit = {},
) {
    private val _state = MutableStateFlow<BenchState>(BenchState.Idle)
    val state: StateFlow<BenchState> = _state.asStateFlow()

    /** Voces instaladas que se pueden medir (una por paquete o todas). */
    fun installedVoices(): List<NeuralVoice> = VoiceCatalog.voices.filter { v -> VoiceCatalog.pack(v.packId)?.let(installer::isInstalled) == true }

    suspend fun run(voiceIds: List<String>, store: VoiceBenchStore, includeSystem: Boolean, isCancelled: () -> Boolean = { false }): BenchState.Done {
        val dir = File(context.cacheDir, "voice-bench").apply { deleteRecursively(); mkdirs() }
        val ids = voiceIds + if (includeSystem) listOf(SYSTEM_VOICE_ID) else emptyList()
        var measured = 0
        try {
            for ((k, id) in ids.withIndex()) {
                if (isCancelled()) return BenchState.Done(measured, false, true).also { _state.value = it }
                val level = thermal?.refresh() ?: ThermalLevel.UNKNOWN
                if (level >= STOP_AT) return BenchState.Done(measured, true, false).also { _state.value = it }
                _state.value = BenchState.Running(id, k, ids.size)
                val m = if (id == SYSTEM_VOICE_ID) measureSystem(dir, level) else VoiceCatalog.voice(id)?.let { measureNeural(it, dir, level, isCancelled) }
                if (m != null) { store.put(m); measured++ }
                delay(REST_BETWEEN_MS)
            }
            return BenchState.Done(measured, false, false).also { _state.value = it }
        } finally {
            dir.deleteRecursively()
        }
    }

    private suspend fun measureNeural(v: NeuralVoice, dir: File, t0: ThermalLevel, isCancelled: () -> Boolean): VoiceMeasurement? {
        val pack = VoiceCatalog.pack(v.packId) ?: return null
        if (!installer.isInstalled(pack)) return null
        prepareEngine()
        engine.shutdown() // medir la carga del modelo desde cero
        System.gc()
        val heap0 = Debug.getNativeHeapAllocatedSize()
        var load: Long? = null; var mem: Int? = null
        var synth = 0L; var audio = 0L; var cpu = 0L
        for ((i, text) in TEXTS.withIndex()) {
            if (isCancelled() || (thermal?.refresh() ?: ThermalLevel.UNKNOWN) >= STOP_AT) return null
            engine.synthesizeToFile(v, SpeakRequest("bench-$i", text), SynthesisParams(), File(dir, "b.wav"), 0).getOrElse { return null }
            val st = engine.lastStats ?: return null
            if (i == 0) {
                load = st.loadMs
                mem = ((Debug.getNativeHeapAllocatedSize() - heap0) / (1024 * 1024)).toInt().takeIf { it > 0 }
            }
            synth += st.synthesisMs; audio += st.audioMs; cpu += st.cpuMs
        }
        if (audio == 0L) return null
        val size = installer.installDir(pack).walkTopDown().filter { it.isFile }.sumOf { it.length() } / (1024 * 1024)
        return VoiceMeasurement(
            v.id, synth.toDouble() / audio, cpu.toDouble() / audio, load, mem, size.toInt(), engine.numThreads,
            t0, thermal?.refresh() ?: ThermalLevel.UNKNOWN, audio, System.currentTimeMillis(),
        )
    }

    /** Motor de Android: se mide velocidad; la CPU y la memoria son de otro proceso y no se pueden medir desde la app. */
    private suspend fun measureSystem(dir: File, t0: ThermalLevel): VoiceMeasurement? {
        val tts = AndroidSystemTtsEngine(context, null)
        return try {
            tts.initialize().getOrElse { return null }
            var synth = 0L; var audio = 0L
            for ((i, text) in TEXTS.withIndex()) {
                val f = File(dir, "s$i.wav")
                val start = System.nanoTime()
                tts.synthesizeToFile(SpeakRequest("sys-$i", text), SynthesisParams(), f).getOrElse { return null }
                synth += (System.nanoTime() - start) / 1_000_000
                audio += runCatching { WavWriter.durationMs(f) }.getOrDefault(0L)
            }
            if (audio == 0L) null else VoiceMeasurement(
                SYSTEM_VOICE_ID, synth.toDouble() / audio, null, null, null, null, null,
                t0, thermal?.refresh() ?: ThermalLevel.UNKNOWN, audio, System.currentTimeMillis(),
            )
        } finally {
            tts.shutdown()
        }
    }

    fun reset() { _state.value = BenchState.Idle }

    companion object {
        val STOP_AT = ThermalLevel.MODERATE
        const val REST_BETWEEN_MS = 2_000L
        /** Texto de prueba sintético, igual para todas las voces. */
        val TEXTS = listOf(
            "La tarde caía lentamente sobre la ciudad, y las luces de los cafés se encendían una a una.",
            "Ana cerró la ventana, tomó el libro de la mesa y buscó la página donde había dejado la lectura.",
            "Afuera, la lluvia empezaba a golpear los vidrios con un ritmo tranquilo y constante.",
        )
        val DEVICE: String get() = "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}"
    }
}
