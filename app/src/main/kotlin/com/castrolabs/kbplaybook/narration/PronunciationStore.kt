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

    companion object {
        fun wrap(inner: SegmentSynthesizer, dictionary: PronunciationDictionary): SegmentSynthesizer =
            if (dictionary.isEmpty) inner else PronouncingSynthesizer(inner, dictionary)
    }
}
