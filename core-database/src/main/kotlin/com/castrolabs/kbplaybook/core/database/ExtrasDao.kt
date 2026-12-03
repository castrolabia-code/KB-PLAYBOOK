package com.castrolabs.kbplaybook.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class DayTotal(val day: Int, val ms: Long)
data class BookTotal(@androidx.room.ColumnInfo(name = "book_id") val bookId: String, val title: String, val ms: Long)
data class PlaylistWithCount(val id: Long, val name: String, @androidx.room.ColumnInfo(name = "smart_query") val smartQuery: String?, val count: Int)

/** Estadísticas de escucha, listas de reproducción y datos para respaldos. */
@Dao
interface ExtrasDao {
    // --- Estadísticas ---
    @Insert
    suspend fun insertSession(s: ListeningSessionEntity): Long

    @Query("SELECT COALESCE(SUM(duration_ms), 0) FROM listening_sessions")
    fun observeTotalMs(): Flow<Long>

    @Query("SELECT day, SUM(duration_ms) AS ms FROM listening_sessions WHERE day >= :fromDay GROUP BY day ORDER BY day")
    fun observeDays(fromDay: Int): Flow<List<DayTotal>>

    /** Todos los días con escucha (para la racha), del más reciente al más antiguo. */
    @Query("SELECT day, SUM(duration_ms) AS ms FROM listening_sessions GROUP BY day ORDER BY day DESC LIMIT 400")
    fun observeAllDays(): Flow<List<DayTotal>>

    @Query("SELECT book_id, MAX(book_title) AS title, SUM(duration_ms) AS ms FROM listening_sessions GROUP BY book_id ORDER BY ms DESC LIMIT :limit")
    fun observeTopBooks(limit: Int): Flow<List<BookTotal>>

    @Query("SELECT * FROM listening_sessions ORDER BY started_at")
    suspend fun allSessions(): List<ListeningSessionEntity>

    @Query("DELETE FROM listening_sessions")
    suspend fun clearSessions()

    // --- Listas ---
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPlaylist(p: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name WHERE id = :id")
    suspend fun renamePlaylist(id: Long, name: String)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylist(id: Long)

    @Query(
        """SELECT p.id AS id, p.name AS name, p.smart_query AS smart_query, COUNT(i.book_id) AS count FROM playlists p
        LEFT JOIN playlist_items i ON i.playlist_id = p.id GROUP BY p.id ORDER BY p.name""",
    )
    fun observePlaylists(): Flow<List<PlaylistWithCount>>

    @Query("SELECT * FROM playlists WHERE id = :id")
    suspend fun playlist(id: Long): PlaylistEntity?

    @Query("SELECT * FROM playlists ORDER BY id")
    suspend fun allPlaylists(): List<PlaylistEntity>

    @Query("SELECT b.* FROM books b JOIN playlist_items i ON i.book_id = b.id WHERE i.playlist_id = :id ORDER BY i.position")
    suspend fun playlistBooks(id: Long): List<BookEntity>

    @Query("SELECT b.* FROM books b JOIN playlist_items i ON i.book_id = b.id WHERE i.playlist_id = :id ORDER BY i.position")
    fun observePlaylistBooks(id: Long): Flow<List<BookEntity>>

    @Query("SELECT * FROM playlist_items ORDER BY playlist_id, position")
    suspend fun allPlaylistItems(): List<PlaylistItemEntity>

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_items WHERE playlist_id = :id")
    suspend fun maxPosition(id: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertItems(items: List<PlaylistItemEntity>)

    @Query("DELETE FROM playlist_items WHERE playlist_id = :id AND book_id = :bookId")
    suspend fun removeItem(id: Long, bookId: String)

    @Query("DELETE FROM playlist_items WHERE playlist_id = :id")
    suspend fun clearItems(id: Long)

    /** Agrega libros al final, respetando el orden recibido y sin duplicar. */
    @Transaction
    suspend fun appendToPlaylist(id: Long, bookIds: List<String>) {
        var pos = maxPosition(id)
        insertItems(bookIds.distinct().map { PlaylistItemEntity(id, it, ++pos) })
    }

    /** Reordena una lista manual (el orden recibido pasa a ser el definitivo). */
    @Transaction
    suspend fun reorder(id: Long, bookIds: List<String>) {
        clearItems(id)
        insertItems(bookIds.mapIndexed { i, b -> PlaylistItemEntity(id, b, i) })
    }

    // --- Respaldos ---
    @Query("SELECT * FROM books ORDER BY id")
    suspend fun allBooks(): List<BookEntity>

    @Query("SELECT * FROM bookmarks ORDER BY id")
    suspend fun allBookmarks(): List<BookmarkEntity>

    @Query("SELECT * FROM tags ORDER BY id")
    suspend fun allTags(): List<TagEntity>

    @Query("SELECT * FROM book_tags")
    suspend fun allBookTags(): List<BookTagCrossRef>

    @Query("SELECT * FROM collections ORDER BY id")
    suspend fun allCollections(): List<CollectionEntity>

    @Query("SELECT * FROM book_collections")
    suspend fun allBookCollections(): List<BookCollectionCrossRef>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSessions(s: List<ListeningSessionEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertBookmarks(b: List<BookmarkEntity>)

    @Query("SELECT id FROM playlists WHERE name = :name")
    suspend fun playlistId(name: String): Long?

    @Query("SELECT COUNT(*) FROM bookmarks WHERE book_id = :bookId AND chapter = :chapter AND segment = :segment AND created_at = :createdAt")
    suspend fun bookmarkExists(bookId: String, chapter: Int, segment: Int, createdAt: Long): Int
}
