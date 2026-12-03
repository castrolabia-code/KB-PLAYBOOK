package com.castrolabs.kbplaybook.core.database

import androidx.sqlite.db.SimpleSQLiteQuery

enum class SortField(val sql: String) {
    TITLE("b.title_sort"), AUTHOR("b.author_sort"), ADDED("b.added_at"), LAST_PLAYED("b.last_played_at"),
    PROGRESS("b.progress"), DURATION("b.estimated_duration_ms"), YEAR("b.year"), GENRE("b.genre"), LANGUAGE("b.language"),
}

/** Consulta de biblioteca: búsqueda + filtros combinables + orden. Siempre con parámetros enlazados. */
data class LibraryQuery(
    val search: String = "",
    val states: Set<ReadingState> = emptySet(),
    val favoritesOnly: Boolean = false,
    val language: String? = null,
    val genre: String? = null,
    val author: String? = null,
    val format: String? = null,
    val tag: String? = null,
    val collectionId: Long? = null,
    val minRating: Int = 0,
    val addedAfter: Long? = null,
    val maxDurationMs: Long? = null,
    val sort: SortField = SortField.ADDED,
    val descending: Boolean = true,
) {
    fun toSql(limit: Int? = null): SimpleSQLiteQuery {
        val where = mutableListOf<String>()
        val args = mutableListOf<Any>()
        val terms = ftsTerms(search)
        if (terms != null) {
            where += "b.rowid IN (SELECT rowid FROM books_fts WHERE books_fts MATCH ?)"
            args += terms
        }
        if (states.isNotEmpty()) {
            where += "b.reading_state IN (${states.joinToString(",") { "?" }})"
            args.addAll(states.map { it.name })
        }
        if (favoritesOnly) where += "b.favorite = 1"
        language?.let { where += "b.language LIKE ?"; args += "$it%" }
        genre?.let { where += "b.genre = ?"; args += it }
        author?.let { where += "b.authors LIKE ?"; args += "%$it%" }
        format?.let { where += "b.format = ?"; args += it }
        if (minRating > 0) { where += "b.rating >= ?"; args += minRating }
        addedAfter?.let { where += "b.added_at >= ?"; args += it }
        maxDurationMs?.let { where += "b.estimated_duration_ms <= ?"; args += it }
        tag?.let {
            where += "b.id IN (SELECT bt.book_id FROM book_tags bt JOIN tags t ON t.id = bt.tag_id WHERE t.name = ?)"
            args += it
        }
        collectionId?.let { where += "b.id IN (SELECT book_id FROM book_collections WHERE collection_id = ?)"; args += it }
        val order = buildString {
            append(sort.sql)
            // Los nulos (p. ej. nunca reproducido) van siempre al final.
            if (sort == SortField.LAST_PLAYED || sort == SortField.YEAR || sort == SortField.GENRE || sort == SortField.LANGUAGE) {
                append(" IS NULL, ").append(sort.sql)
            }
            append(if (descending) " DESC" else " ASC")
            append(", b.title_sort ASC")
        }
        val sql = "SELECT b.* FROM books b" + (if (where.isEmpty()) "" else " WHERE " + where.joinToString(" AND ")) + " ORDER BY $order" +
            (if (limit != null) " LIMIT ${limit.coerceAtLeast(1)}" else "")
        return SimpleSQLiteQuery(sql, args.toTypedArray())
    }

    companion object {
        /** Convierte el texto del usuario en una consulta FTS segura: cada palabra como prefijo ("ciud*"). */
        fun ftsTerms(input: String): String? {
            val words = input.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotBlank() }.take(8)
            if (words.isEmpty()) return null
            return words.joinToString(" ") { "$it*" }
        }
    }
}
