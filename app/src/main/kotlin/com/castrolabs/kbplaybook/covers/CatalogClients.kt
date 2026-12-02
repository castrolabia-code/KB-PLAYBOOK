package com.castrolabs.kbplaybook.covers

import com.castrolabs.kbplaybook.BuildConfig
import com.castrolabs.kbplaybook.engine.metadata.CatalogCandidate
import com.castrolabs.kbplaybook.engine.metadata.LocalBookInfo
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Cliente HTTP mínimo: solo HTTPS, tiempos de espera acotados, respuesta limitada y sin datos del usuario en cabeceras. */
internal object Http {
    private const val MAX_JSON_BYTES = 2 * 1024 * 1024

    fun getJson(url: String): JSONObject {
        require(url.startsWith("https://")) { "Solo HTTPS" }
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000; readTimeout = 15_000
            // Identificación genérica de la app, sin datos personales (pedido por Open Library a clientes automáticos).
            setRequestProperty("User-Agent", "KB-PLAYBOOK/${BuildConfig.VERSION_NAME} (Android audiobook app)")
            setRequestProperty("Accept", "application/json")
        }
        try {
            if (conn.responseCode != 200) throw IOException("HTTP ${conn.responseCode}")
            val bytes = conn.inputStream.use { it.readNBytesCompat(MAX_JSON_BYTES + 1) }
            if (bytes.size > MAX_JSON_BYTES) throw IOException("Respuesta demasiado grande")
            return JSONObject(String(bytes, Charsets.UTF_8))
        } finally {
            conn.disconnect()
        }
    }

    fun encode(s: String): String = URLEncoder.encode(s, "UTF-8")

    private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        while (out.size() < limit) {
            val n = read(buf, 0, minOf(buf.size, limit - out.size()))
            if (n < 0) break
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }
}

interface CatalogClient {
    val id: String
    fun search(info: LocalBookInfo): List<CatalogCandidate>
}

/**
 * Open Library (Internet Archive): datos bajo CC0 y portadas de libre acceso. Permite guardar la
 * portada para verla sin conexión. Se usa en los modos automático, manual y masivo.
 */
class OpenLibraryClient : CatalogClient {
    override val id = "openlibrary"

    override fun search(info: LocalBookInfo): List<CatalogCandidate> {
        val fields = "key,title,subtitle,author_name,first_publish_year,isbn,cover_i,publisher,language,number_of_pages_median,subject"
        val isbn = info.isbn
        val q = when {
            isbn != null -> "isbn=${Http.encode(isbn)}"
            else -> buildString {
                append("title=").append(Http.encode(info.title))
                info.authors.firstOrNull()?.let { append("&author=").append(Http.encode(it)) }
            }
        }
        val json = Http.getJson("https://openlibrary.org/search.json?$q&limit=10&fields=$fields")
        return parse(json)
    }

    companion object {
        fun parse(json: JSONObject): List<CatalogCandidate> {
            val docs = json.optJSONArray("docs") ?: return emptyList()
            return (0 until docs.length()).mapNotNull { i ->
                val d = docs.optJSONObject(i) ?: return@mapNotNull null
                val title = d.optString("title").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val coverId = d.optLong("cover_i", -1)
                CatalogCandidate(
                    source = "openlibrary",
                    sourceId = d.optString("key"),
                    title = title,
                    subtitle = d.optString("subtitle").takeIf { it.isNotBlank() },
                    authors = d.optJSONArray("author_name").strings(),
                    year = d.optInt("first_publish_year", 0).takeIf { it > 0 },
                    publisher = d.optJSONArray("publisher").strings().firstOrNull(),
                    isbns = d.optJSONArray("isbn").strings().take(20),
                    languages = d.optJSONArray("language").strings(),
                    pageCount = d.optInt("number_of_pages_median", 0).takeIf { it > 0 },
                    subjects = d.optJSONArray("subject").strings().take(5),
                    coverUrl = if (coverId > 0) "https://covers.openlibrary.org/b/id/$coverId-L.jpg" else null,
                    attribution = "Open Library (openlibrary.org)",
                    coverStorable = true,
                )
            }
        }
    }
}

/**
 * Google Books: solo en búsqueda manual iniciada por el usuario, mostrando la atribución exigida.
 * Sus términos limitan el almacenamiento de contenido: la imagen se guarda solo si el usuario la elige
 * para su copia personal (ver D-016).
 */
class GoogleBooksClient : CatalogClient {
    override val id = "googlebooks"

    override fun search(info: LocalBookInfo): List<CatalogCandidate> {
        val isbn = info.isbn
        val q = when {
            isbn != null -> "isbn:$isbn"
            else -> "intitle:" + info.title + (info.authors.firstOrNull()?.let { " inauthor:$it" } ?: "")
        }
        return parse(Http.getJson("https://www.googleapis.com/books/v1/volumes?q=${Http.encode(q)}&maxResults=10&printType=books"))
    }

    companion object {
        fun parse(json: JSONObject): List<CatalogCandidate> {
            val items = json.optJSONArray("items") ?: return emptyList()
            return (0 until items.length()).mapNotNull { i ->
                val it = items.optJSONObject(i) ?: return@mapNotNull null
                val v = it.optJSONObject("volumeInfo") ?: return@mapNotNull null
                val title = v.optString("title").takeIf { t -> t.isNotBlank() } ?: return@mapNotNull null
                val ids = v.optJSONArray("industryIdentifiers")
                val isbns = (0 until (ids?.length() ?: 0)).mapNotNull { k -> ids?.optJSONObject(k)?.optString("identifier") }
                val img = v.optJSONObject("imageLinks")?.let { l -> l.optString("thumbnail").ifBlank { l.optString("smallThumbnail") } }
                    ?.takeIf { u -> u.isNotBlank() }?.replace("http://", "https://")
                CatalogCandidate(
                    source = "googlebooks",
                    sourceId = it.optString("id"),
                    title = title,
                    subtitle = v.optString("subtitle").takeIf { s -> s.isNotBlank() },
                    authors = v.optJSONArray("authors").strings(),
                    year = v.optString("publishedDate").take(4).toIntOrNull(),
                    publisher = v.optString("publisher").takeIf { s -> s.isNotBlank() },
                    isbns = isbns,
                    languages = listOfNotNull(v.optString("language").takeIf { s -> s.isNotBlank() }),
                    pageCount = v.optInt("pageCount", 0).takeIf { n -> n > 0 },
                    subjects = v.optJSONArray("categories").strings(),
                    description = v.optString("description").takeIf { s -> s.isNotBlank() },
                    coverUrl = img,
                    attribution = "Google Books",
                    coverStorable = false,
                )
            }
        }
    }
}

private fun JSONArray?.strings(): List<String> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optString(it).takeIf { s -> s.isNotBlank() } }
