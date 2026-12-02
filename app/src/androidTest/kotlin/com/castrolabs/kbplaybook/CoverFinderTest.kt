package com.castrolabs.kbplaybook

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.castrolabs.kbplaybook.covers.GoogleBooksClient
import com.castrolabs.kbplaybook.covers.OpenLibraryClient
import com.castrolabs.kbplaybook.engine.metadata.Confidence
import com.castrolabs.kbplaybook.engine.metadata.LocalBookInfo
import com.castrolabs.kbplaybook.engine.metadata.MatchScorer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CoverFinderTest {
    @Test
    fun parseaOpenLibrary() {
        val json = JSONObject("""{"docs":[{"key":"/works/OL1W","title":"La ciudad de los prodigios","author_name":["Eduardo Mendoza"],
            "first_publish_year":1986,"isbn":["8432206342"],"cover_i":12345,"publisher":["Seix Barral"],"language":["spa"],"subject":["Novela"]},
            {"key":"/works/OL2W","title":"Sin portada"}]}""")
        val r = OpenLibraryClient.parse(json)
        assertEquals(2, r.size)
        assertEquals("https://covers.openlibrary.org/b/id/12345-L.jpg", r[0].coverUrl)
        assertTrue(r[0].coverStorable)
        assertEquals(null, r[1].coverUrl)
    }

    @Test
    fun parseaGoogleBooksConHttps() {
        val json = JSONObject("""{"items":[{"id":"abc","volumeInfo":{"title":"El viaje","authors":["Ana Pérez"],"publishedDate":"2001-05-01",
            "industryIdentifiers":[{"type":"ISBN_13","identifier":"9788437604947"}],"imageLinks":{"thumbnail":"http://books.google.com/x.jpg"}}}]}""")
        val r = GoogleBooksClient.parse(json).single()
        assertEquals("https://books.google.com/x.jpg", r.coverUrl)
        assertFalse("Google Books no se guarda automáticamente", r.coverStorable)
        assertEquals(2001, r.year)
    }

    /** Consulta real a Open Library (solo título y autor de un libro de dominio público). Se omite sin red. */
    @Test
    fun consultaRealOpenLibrary() {
        val info = LocalBookInfo("Don Quijote de la Mancha", listOf("Miguel de Cervantes"), language = "es")
        val results = runCatching { OpenLibraryClient().search(info) }
        assumeTrue("sin acceso a openlibrary.org: ${results.exceptionOrNull()?.message}", results.isSuccess)
        val ranked = MatchScorer.rank(info, results.getOrThrow())
        assertTrue("hay resultados", ranked.isNotEmpty())
        assertTrue("el mejor resultado es de confianza media o alta", ranked.first().confidence != Confidence.LOW)
        Evidence.text("cover_live.txt", ranked.take(3).joinToString("\n") { "%.2f %s — %s (%s) cover=%s".format(it.score, it.candidate.title, it.candidate.authors.joinToString(), it.candidate.year, it.candidate.coverUrl != null) })
    }
}
