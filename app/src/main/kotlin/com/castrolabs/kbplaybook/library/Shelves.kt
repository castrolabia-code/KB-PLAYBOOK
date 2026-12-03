package com.castrolabs.kbplaybook.library

import com.castrolabs.kbplaybook.core.database.BookEntity
import com.castrolabs.kbplaybook.core.database.ReadingState
import java.text.Normalizer

/** Cómo se agrupan los estantes virtuales. */
enum class ShelfGroup { AUTHOR, GENRE, STATE, LANGUAGE }

/** Un estante: nombre y libros (en el orden elegido por el usuario). */
data class Shelf(val title: String, val books: List<BookEntity>)

/**
 * Agrupa libros en estantes (puro, probado en JVM). Los estantes se ordenan alfabéticamente sin distinguir acentos;
 * el estante de "sin dato" va al final. Dentro de cada estante se respeta el orden recibido.
 */
object Shelves {
    fun group(books: List<BookEntity>, by: ShelfGroup, unknown: String, stateLabel: (ReadingState) -> String = { it.name }): List<Shelf> {
        val groups = LinkedHashMap<String, MutableList<BookEntity>>()
        books.forEach { b ->
            val key = when (by) {
                ShelfGroup.AUTHOR -> b.authors.split('\u001F').firstOrNull { it.isNotBlank() }?.trim()
                ShelfGroup.GENRE -> b.genre?.trim()?.takeIf { it.isNotEmpty() }
                ShelfGroup.LANGUAGE -> b.language?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
                ShelfGroup.STATE -> stateLabel(b.readingState)
            } ?: unknown
            groups.getOrPut(key) { mutableListOf() } += b
        }
        val order = if (by == ShelfGroup.STATE) {
            // Escuchando, pendientes, terminados: el orden natural de lectura.
            val rank = ReadingState.entries.associate { stateLabel(it) to listOf(ReadingState.LISTENING, ReadingState.PENDING, ReadingState.FINISHED).indexOf(it).let { i -> if (i < 0) 9 else i } }
            compareBy<String> { rank[it] ?: 9 }
        } else {
            compareBy<String>({ it == unknown }, { fold(it) })
        }
        return groups.entries.sortedWith(compareBy(order) { it.key }).map { Shelf(it.key, it.value) }
    }

    private fun fold(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()
}
