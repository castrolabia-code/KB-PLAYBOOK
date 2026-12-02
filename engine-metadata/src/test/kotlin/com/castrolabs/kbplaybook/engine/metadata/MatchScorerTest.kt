package com.castrolabs.kbplaybook.engine.metadata

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MatchScorerTest {
    private fun cand(title: String, authors: List<String>, isbns: List<String> = emptyList(), langs: List<String> = emptyList(), cover: Boolean = true) =
        CatalogCandidate("test", title, title, authors = authors, isbns = isbns, languages = langs,
            coverUrl = if (cover) "https://x/c.jpg" else null, attribution = "Test", coverStorable = true)

    @Test
    fun isbnIdenticoEsAltaConfianzaAunEnFormato10() {
        val local = LocalBookInfo("Algo distinto", isbn = "84-376-0494-X")
        val s = MatchScorer.rank(local, listOf(cand("Otro título", listOf("Otro"), isbns = listOf("9788437604947")))).first()
        assertEquals(Confidence.HIGH, s.confidence)
    }

    @Test
    fun tituloYAutorConAcentosYArticulos() {
        val local = LocalBookInfo("La ciudad de los prodigios", listOf("Eduardo Mendoza"), language = "es")
        val good = cand("Ciudad de los Prodigios", listOf("Mendoza, Eduardo"), langs = listOf("spa"))
        val bad = cand("Prodigios del mar", listOf("John Smith"), langs = listOf("eng"))
        val ranked = MatchScorer.rank(local, listOf(bad, good))
        assertEquals(good, ranked.first().candidate)
        assertEquals(Confidence.HIGH, ranked.first().confidence)
        assertEquals(Confidence.LOW, ranked.last().confidence)
    }

    @Test
    fun mismoTituloOtroAutorEsDudoso() {
        val local = LocalBookInfo("El viaje", listOf("Ana Pérez"))
        val s = MatchScorer.rank(local, listOf(cand("El viaje", listOf("Carlos Ruiz")))).first()
        assertEquals(Confidence.MEDIUM, s.confidence)
    }

    @Test
    fun subtituloSeConsidera() {
        assertTrue(MatchScorer.titleSimilarity("Sapiens: de animales a dioses", "Sapiens", "De animales a dioses") > 0.85)
    }

    @Test
    fun isbn10a13() {
        assertEquals("9788437604947", MatchScorer.toIsbn13("843760494X"))
        assertEquals(null, MatchScorer.toIsbn13("123"))
    }

    @Test
    fun tituloDesdeNombreDeArchivo() {
        assertEquals("Mendoza - La ciudad de los prodigios", MatchScorer.titleFromFileName("Mendoza_-_La_ciudad_de_los_prodigios.epub"))
    }
}
