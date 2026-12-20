package com.castrolabs.kbplaybook.core.database

import android.util.Log
import androidx.paging.PagingSource
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Biblioteca sintética de 10 000 libros: tiempos de inserción, búsqueda, filtros, orden y paginación. */
@RunWith(AndroidJUnit4::class)
class LibraryScaleTest {
    private lateinit var db: KbDatabase
    private val dao get() = db.library()
    private val metrics = StringBuilder()

    @Before fun open() { db = KbDatabase.inMemory(InstrumentationRegistry.getInstrumentation().targetContext) }

    @After fun close() {
        Log.i("KbPerf", metrics.toString())
        db.close()
    }

    private inline fun <T> timed(label: String, block: () -> T): T {
        val t0 = System.nanoTime()
        val r = block()
        metrics.appendLine("$label ms=${(System.nanoTime() - t0) / 1_000_000}")
        return r
    }

    private val authors = listOf("Ana Pérez", "Luis Gómez", "María José Núñez", "John Smith", "Élodie Martin", "Carlos Ruiz Zafón Sintético")
    private val genres = listOf("Novela", "Ensayo", "Historia", "Ciencia", "Poesía")
    private val langs = listOf("es", "en", "pt", "fr")

    private fun book(i: Int): BookEntity {
        val title = (if (i % 7 == 0) "El " else "") + "Libro sintético número $i" + if (i % 13 == 0) " de la ciudad" else ""
        val author = authors[i % authors.size]
        return BookEntity(
            id = "%064x".format(i),
            title = title, titleSort = SortKeys.title(title),
            authors = author, authorSort = SortKeys.author(listOf(author)),
            genre = genres[i % genres.size], language = langs[i % langs.size], year = 1900 + i % 125,
            format = if (i % 3 == 0) "PDF" else "EPUB",
            addedAt = 1_700_000_000_000L + i * 1000L,
            estimatedDurationMs = (i % 50 + 1) * 3_600_000L,
            readingState = ReadingState.entries[i % 3], favorite = i % 10 == 0, rating = i % 6,
        )
    }

    @Test
    fun diezMilLibros() = runBlocking {
        val n = 10_000
        timed("insertar_$n") { db.runInTransactionSuspend { dao.insertAll((1..n).map(::book)) } }
        assertEquals(n, dao.count())

        val porTitulo = timed("busqueda_fts_ciudad") { dao.query(LibraryQuery(search = "ciudad").toSql()) }
        assertEquals((1..n).count { it % 13 == 0 }, porTitulo.size)

        // Sin acentos: "nunez" encuentra "Núñez"; prefijo: "elod" encuentra "Élodie".
        val sinAcento = timed("busqueda_fts_sin_acentos") { dao.query(LibraryQuery(search = "nunez").toSql()) }
        assertTrue(sinAcento.isNotEmpty() && sinAcento.all { it.authors.contains("Núñez") })
        assertTrue(dao.query(LibraryQuery(search = "elod").toSql()).isNotEmpty())

        val filtrado = timed("filtro_combinado") {
            dao.query(LibraryQuery(states = setOf(ReadingState.FINISHED), favoritesOnly = true, language = "es", sort = SortField.TITLE, descending = false).toSql())
        }
        assertTrue(filtrado.all { it.readingState == ReadingState.FINISHED && it.favorite && it.language == "es" })
        assertEquals(filtrado.map { it.titleSort }, filtrado.map { it.titleSort }.sorted())

        val porAutor = timed("orden_por_autor") { dao.query(LibraryQuery(sort = SortField.AUTHOR, descending = false).toSql()) }
        assertEquals(n, porAutor.size)
        assertTrue("El artículo inicial no cuenta para ordenar", SortKeys.title("El Libro") == "libro")

        val page = timed("primera_pagina_paging_60") {
            dao.pagingSource(LibraryQuery().toSql()).load(PagingSource.LoadParams.Refresh(null, 60, false))
        }
        assertEquals(60, (page as PagingSource.LoadResult.Page).data.size)

        // Edición masiva, etiquetas y colecciones.
        val ids = (1..500).map { "%064x".format(it) }
        timed("edicion_masiva_500") { dao.setFavorite(ids, true); dao.setState(ids, ReadingState.LISTENING) }
        dao.tagBooks(ids.take(100), "Clásicos")
        assertEquals(100, dao.query(LibraryQuery(tag = "Clásicos").toSql()).size)
        val col = dao.insertCollection(CollectionEntity(name = "Verano", createdAt = 0))
        dao.addToCollection(ids.take(30).mapIndexed { i, id -> BookCollectionCrossRef(col, id, i) })
        assertEquals(30, dao.query(LibraryQuery(collectionId = col).toSql()).size)
        assertEquals(30, dao.observeCollections().first().single().count)

        val stats = dao.observeStats().first()
        assertEquals(n, stats.total)

        // Borrado en cascada: etiquetas y colecciones del libro desaparecen con él.
        dao.delete(ids.take(10))
        assertEquals(90, dao.query(LibraryQuery(tag = "Clásicos").toSql()).size)
        assertEquals(20, dao.query(LibraryQuery(collectionId = col).toSql()).size)
    }

    @Test
    fun consultaFtsEsSegura() = runBlocking {
        // Comillas, paréntesis y asteriscos se descartan; "OR" pasa a minúsculas y deja de ser un operador FTS.
        assertEquals("or*", LibraryQuery.ftsTerms("  \"'*) OR (  "))
        assertEquals(null, LibraryQuery.ftsTerms("  \"'*)  ( -- "))
        assertEquals("drop* table*", LibraryQuery.ftsTerms("DROP TABLE; --"))
        // Ejecutadas de verdad contra SQLite: no deben fallar ni devolver resultados inesperados.
        dao.upsert(book(1))
        assertEquals(0, dao.query(LibraryQuery(search = "\" OR 1=1 --").toSql()).size)
        assertEquals(1, dao.count())
    }

    @Test
    fun progresoMarcaEstado() = runBlocking {
        dao.upsert(book(1))
        val id = "%064x".format(1)
        dao.updateProgress(id, 2, 10, 0.5f, 123)
        assertEquals(ReadingState.LISTENING, dao.book(id)!!.readingState)
        dao.updateProgress(id, 9, 99, 1f, 124)
        assertEquals(ReadingState.FINISHED, dao.book(id)!!.readingState)
    }
}

private suspend fun <T> KbDatabase.runInTransactionSuspend(block: suspend () -> T): T = withTransaction { block() }

/** La migración automática 1 → 2 conserva los datos y agrega pos_offset_ms. */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:org.junit.Rule
    val helper = androidx.room.testing.MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), KbDatabase::class.java)

    @Test
    fun migra1a2() {
        helper.createDatabase("migr.db", 1).apply {
            execSQL("INSERT INTO books (id, title, title_sort, authors, author_sort, chapter_count, total_chars, estimated_duration_ms, format, storage_mode, original_name, text_version, added_at, progress, pos_chapter, pos_segment, reading_state, favorite, rating, locked_fields, missing) VALUES ('a', 'Libro', 'libro', '', '', 1, 10, 1000, 'EPUB', 'MANAGED_COPY', 'x.epub', 'v', 1, 0.5, 0, 3, 'LISTENING', 1, 4, '', 0)")
            close()
        }
        val db = helper.runMigrationsAndValidate("migr.db", 2, true)
        db.query("SELECT title, pos_segment, pos_offset_ms, favorite FROM books WHERE id = 'a'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Libro", c.getString(0)); assertEquals(3, c.getInt(1)); assertEquals(0L, c.getLong(2)); assertEquals(1, c.getInt(3))
        }
    }

    @Test
    fun migra2a3() {
        helper.createDatabase("migr3.db", 2).apply {
            execSQL("INSERT INTO books (id, title, title_sort, authors, author_sort, chapter_count, total_chars, estimated_duration_ms, format, storage_mode, original_name, text_version, added_at, progress, pos_chapter, pos_segment, pos_offset_ms, reading_state, favorite, rating, locked_fields, missing) VALUES ('b', 'Otro', 'otro', '', '', 1, 10, 1000, 'EPUB', 'MANAGED_COPY', 'y.epub', 'v', 1, 0.2, 0, 1, 500, 'LISTENING', 0, 0, '', 0)")
            close()
        }
        val db = helper.runMigrationsAndValidate("migr3.db", 3, true)
        db.query("SELECT pos_offset_ms FROM books WHERE id = 'b'").use { c -> assertTrue(c.moveToFirst()); assertEquals(500L, c.getLong(0)) }
        db.execSQL("INSERT INTO playlists (name, smart_query, created_at) VALUES ('Mañanas', NULL, 1)")
        db.execSQL("INSERT INTO playlist_items (playlist_id, book_id, position) VALUES (1, 'b', 0)")
        db.execSQL("INSERT INTO listening_sessions (book_id, book_title, started_at, duration_ms, day, kind) VALUES ('b', 'Otro', 1, 60000, 20261203, 'voice')")
        db.query("SELECT COUNT(*) FROM playlist_items").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
    }

    /** 3 → 4: tablas del lector (marcas y posición de lectura); los libros siguen intactos y el borrado en cascada vale. */
    @Test
    fun migra3a4() {
        helper.createDatabase("migr4.db", 3).apply {
            execSQL("INSERT INTO books (id, title, title_sort, authors, author_sort, chapter_count, total_chars, estimated_duration_ms, format, storage_mode, original_name, text_version, added_at, progress, pos_chapter, pos_segment, pos_offset_ms, reading_state, favorite, rating, locked_fields, missing) VALUES ('c', 'Tercero', 'tercero', '', '', 1, 10, 1000, 'EPUB', 'MANAGED_COPY', 'z.epub', 'v', 1, 0.2, 0, 1, 0, 'LISTENING', 0, 0, '', 0)")
            close()
        }
        val db = helper.runMigrationsAndValidate("migr4.db", 4, true)
        db.execSQL("PRAGMA foreign_keys = ON")
        db.execSQL("INSERT INTO reader_marks (book_id, kind, chapter, paragraph, start_char, end_char, pdf_page, color, note, excerpt, created_at) VALUES ('c', 'HIGHLIGHT', 0, 2, 5, 40, -1, 1, 'nota', 'texto', 1)")
        db.execSQL("INSERT INTO reading_positions (book_id, chapter, paragraph, char_offset, pdf_page, fraction, pdf_pages_mode, updated_at) VALUES ('c', 0, 2, 5, -1, 0.1, 1, 1)")
        db.query("SELECT title FROM books WHERE id = 'c'").use { c -> assertTrue(c.moveToFirst()); assertEquals("Tercero", c.getString(0)) }
        db.execSQL("DELETE FROM books WHERE id = 'c'")
        db.query("SELECT (SELECT COUNT(*) FROM reader_marks) + (SELECT COUNT(*) FROM reading_positions)").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) }
    }
}
