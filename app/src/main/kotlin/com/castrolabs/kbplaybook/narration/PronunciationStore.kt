package com.castrolabs.kbplaybook.narration

import com.castrolabs.kbplaybook.engine.text.PronunciationDictionary
import com.castrolabs.kbplaybook.engine.text.PronunciationEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/** Diccionario de pronunciación del usuario, guardado como TSV (palabra, cómo se lee) en el almacenamiento privado. */
class PronunciationStore(private val file: File) {
    private val _dictionary = MutableStateFlow(load())
    val dictionary: StateFlow<PronunciationDictionary> = _dictionary.asStateFlow()

    private fun load(): PronunciationDictionary {
        if (!file.isFile) return PronunciationDictionary.EMPTY
        val entries = file.readLines().mapNotNull { line ->
            val i = line.indexOf('\t')
            if (i <= 0) null else PronunciationEntry(line.substring(0, i), line.substring(i + 1))
        }
        return PronunciationDictionary(entries)
    }

    @Synchronized
    private fun save(entries: List<PronunciationEntry>) {
        val d = PronunciationDictionary(entries)
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(d.entries.joinToString("") { "${it.word}\t${it.sayAs}\n" })
        check(tmp.renameTo(file) || (file.delete() && tmp.renameTo(file))) { "No se pudo guardar el diccionario" }
        _dictionary.value = d
    }

    /** Agrega o reemplaza la regla de [word]. Devuelve falso si la regla no es válida o se llegó al máximo. */
    fun put(word: String, sayAs: String): Boolean {
        val w = PronunciationDictionary.clean(word)
        val s = PronunciationDictionary.clean(sayAs)
        if (w.isEmpty() || w.length > PronunciationDictionary.MAX_LEN || s.length > PronunciationDictionary.MAX_LEN) return false
        val current = _dictionary.value.entries.filterNot { it.word.equals(w, ignoreCase = true) }
        if (current.size >= PronunciationDictionary.MAX_ENTRIES) return false
        save(current + PronunciationEntry(w, s))
        return true
    }

    fun remove(word: String) = save(_dictionary.value.entries.filterNot { it.word.equals(word, ignoreCase = true) })
}

/**
 * Aplica el diccionario antes de sintetizar. La versión del diccionario entra en la clave de caché: al cambiar una regla,
 * los segmentos se vuelven a generar. Sin reglas devuelve el sintetizador original (mismas claves que antes).
 */
class PronouncingSynthesizer private constructor(
    private val inner: SegmentSynthesizer,
    private val dictionary: PronunciationDictionary,
) : SegmentSynthesizer {
    override val voiceKey = inner.voiceKey
    override val modelVersion = inner.modelVersion + "+pd:" + dictionary.version
    override suspend fun synthesize(text: String, target: File, trailingSilenceMs: Int): Result<Long> =
        inner.synthesize(dictionary.apply(text), target, trailingSilenceMs)
    override fun cacheSuffix(text: String): String = inner.cacheSuffix(dictionary.apply(text))

    companion object {
        fun wrap(inner: SegmentSynthesizer, dictionary: PronunciationDictionary): SegmentSynthesizer =
            if (dictionary.isEmpty) inner else PronouncingSynthesizer(inner, dictionary)
    }
}

/**
 * KB Smart Pronunciation (Fase 9.1): normaliza números, fechas, unidades, abreviaturas, etc. antes de sintetizar, con
 * cualquier motor. El texto mostrado no cambia. Si un segmento cambia, su clave de caché lleva la versión de las reglas
 * y la huella de las opciones; si no cambia, la clave es la de siempre (el audio ya preparado sigue valiendo).
 */
class NormalizingSynthesizer private constructor(
    private val inner: SegmentSynthesizer,
    private val normalizer: com.castrolabs.kbplaybook.engine.text.SpeechNormalizer,
) : SegmentSynthesizer {
    override val voiceKey = inner.voiceKey
    override val modelVersion = inner.modelVersion
    override suspend fun synthesize(text: String, target: File, trailingSilenceMs: Int): Result<Long> =
        inner.synthesize(normalizer.normalize(text).text, target, trailingSilenceMs)

    override fun cacheSuffix(text: String): String {
        val r = normalizer.normalize(text)
        val own = if (r.changed) "kn${com.castrolabs.kbplaybook.engine.text.SpeechNormalizer.VERSION}.${normalizer.options.fingerprint}" else ""
        val rest = inner.cacheSuffix(r.text)
        return listOf(own, rest).filter { it.isNotEmpty() }.joinToString(";")
    }

    companion object {
        /** Sin reglas activas devuelve el sintetizador original. */
        fun wrap(inner: SegmentSynthesizer, options: com.castrolabs.kbplaybook.engine.text.NormalizerOptions): SegmentSynthesizer =
            if (options.enabled.isEmpty()) inner else NormalizingSynthesizer(inner, com.castrolabs.kbplaybook.engine.text.SpeechNormalizer(options))
    }
}

/** Opciones de KB Smart Pronunciation guardadas en el teléfono (reglas activas, separador decimal, "$"). */
class NormalizerSettings(context: android.content.Context) {
    private val prefs = context.getSharedPreferences("kb_smart_pronunciation", android.content.Context.MODE_PRIVATE)
    private val _options = kotlinx.coroutines.flow.MutableStateFlow(load())
    val options: kotlinx.coroutines.flow.StateFlow<com.castrolabs.kbplaybook.engine.text.NormalizerOptions> = _options

    private fun load(): com.castrolabs.kbplaybook.engine.text.NormalizerOptions {
        val d = com.castrolabs.kbplaybook.engine.text.NormalizerOptions()
        val disabled = prefs.getStringSet("disabled", emptySet()).orEmpty()
        return d.copy(
            enabled = com.castrolabs.kbplaybook.engine.text.NormRule.entries.filter { it.name !in disabled }.toSet(),
            decimalStyle = runCatching { com.castrolabs.kbplaybook.engine.text.DecimalStyle.valueOf(prefs.getString("decimal", d.decimalStyle.name)!!) }.getOrDefault(d.decimalStyle),
            dollar = runCatching { com.castrolabs.kbplaybook.engine.text.DollarReading.valueOf(prefs.getString("dollar", d.dollar.name)!!) }.getOrDefault(d.dollar),
            firstOfMonthOrdinal = prefs.getBoolean("first_ordinal", d.firstOfMonthOrdinal),
        )
    }

    fun update(f: (com.castrolabs.kbplaybook.engine.text.NormalizerOptions) -> com.castrolabs.kbplaybook.engine.text.NormalizerOptions) {
        val o = f(_options.value)
        prefs.edit()
            .putStringSet("disabled", com.castrolabs.kbplaybook.engine.text.NormRule.entries.filter { it !in o.enabled }.map { it.name }.toSet())
            .putString("decimal", o.decimalStyle.name).putString("dollar", o.dollar.name).putBoolean("first_ordinal", o.firstOfMonthOrdinal)
            .apply()
        _options.value = o
    }

    fun reset() = update { com.castrolabs.kbplaybook.engine.text.NormalizerOptions() }
}
