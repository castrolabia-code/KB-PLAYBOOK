package com.castrolabs.kbplaybook.library

import com.castrolabs.kbplaybook.core.database.BookEntity
import com.castrolabs.kbplaybook.core.database.ReadingState
import org.junit.Assert.assertEquals
import org.junit.Test

class ShelvesTest {
    private fun book(id: String, authors: String = "", genre: String? = null, state: ReadingState = ReadingState.PENDING) =
        BookEntity(id = id, title = "Libro $id", titleSort = id, authors = authors, genre = genre, format = "EPUB", addedAt = 0, readingState = state)

    private val books = listOf(
        book("1", "Óscar Sintético\u001FOtro", "Novela"),
        book("2", "ana prueba", null, ReadingState.LISTENING),
        book("3", "", "ensayo", ReadingState.FINISHED),
        book("4", "Óscar Sintético", "Novela", ReadingState.LISTENING),
    )

    @Test
    fun porAutorAlfabeticoSinAcentosYSinDatoAlFinal() {
        val s = Shelves.group(books, ShelfGroup.AUTHOR, "Sin autor")
        assertEquals(listOf("ana prueba", "Óscar Sintético", "Sin autor"), s.map { it.title })
        assertEquals(listOf("1", "4"), s[1].books.map { it.id }) // respeta el orden recibido
    }

    @Test
    fun porGeneroYPorEstado() {
        assertEquals(listOf("ensayo", "Novela", "Sin género"), Shelves.group(books, ShelfGroup.GENRE, "Sin género").map { it.title })
        val byState = Shelves.group(books, ShelfGroup.STATE, "—") { it.name }
        assertEquals(listOf("LISTENING", "PENDING", "FINISHED"), byState.map { it.title })
        assertEquals(2, byState[0].books.size)
    }

    @Test
    fun bibliotecaVacia() = assertEquals(emptyList<Shelf>(), Shelves.group(emptyList(), ShelfGroup.AUTHOR, "x"))
}
