package com.castrolabs.kbplaybook.core.database

import org.json.JSONArray
import org.json.JSONObject

/** Serializa el filtro de una lista inteligente. Campos desconocidos se ignoran (compatibilidad hacia adelante). */
object LibraryQueryJson {
    fun write(q: LibraryQuery): String = JSONObject().apply {
        put("v", 1)
        if (q.search.isNotBlank()) put("search", q.search)
        if (q.states.isNotEmpty()) put("states", JSONArray(q.states.map { it.name }))
        if (q.favoritesOnly) put("favoritesOnly", true)
        q.language?.let { put("language", it) }
        q.genre?.let { put("genre", it) }
        q.author?.let { put("author", it) }
        q.format?.let { put("format", it) }
        q.tag?.let { put("tag", it) }
        q.collectionId?.let { put("collectionId", it) }
        if (q.minRating > 0) put("minRating", q.minRating)
        q.maxDurationMs?.let { put("maxDurationMs", it) }
        put("sort", q.sort.name); put("descending", q.descending)
    }.toString()

    fun read(json: String): LibraryQuery {
        val o = JSONObject(json)
        val states = o.optJSONArray("states")?.let { a -> (0 until a.length()).mapNotNull { runCatching { ReadingState.valueOf(a.getString(it)) }.getOrNull() }.toSet() } ?: emptySet()
        return LibraryQuery(
            search = o.optString("search", ""),
            states = states,
            favoritesOnly = o.optBoolean("favoritesOnly", false),
            language = o.optString("language").ifEmpty { null },
            genre = o.optString("genre").ifEmpty { null },
            author = o.optString("author").ifEmpty { null },
            format = o.optString("format").ifEmpty { null },
            tag = o.optString("tag").ifEmpty { null },
            collectionId = if (o.has("collectionId")) o.getLong("collectionId") else null,
            minRating = o.optInt("minRating", 0),
            maxDurationMs = if (o.has("maxDurationMs")) o.getLong("maxDurationMs") else null,
            sort = runCatching { SortField.valueOf(o.getString("sort")) }.getOrDefault(SortField.ADDED),
            descending = o.optBoolean("descending", true),
        )
    }
}
