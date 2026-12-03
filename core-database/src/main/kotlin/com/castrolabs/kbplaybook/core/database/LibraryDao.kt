package com.castrolabs.kbplaybook.core.database

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow

data class LibraryStats(
    val total: Int,
    val pending: Int,
    val listening: Int,
    val finished: Int,
    val favorites: Int,
)

data class CollectionWithCount(val id: Long, val name: String, val count: Int)

@Dao
interface LibraryDao {
    @RawQuery(observedEntities = [BookEntity::class, BookTagCrossRef::class, BookCollectionCrossRef::class])
    fun pagingSource(query: SupportSQLiteQuery): PagingSource<Int, BookEntity>

    @RawQuery(observedEntities = [BookEntity::class, BookTagCrossRef::class, BookCollectionCrossRef::class])
    suspend fun query(query: SupportSQLiteQuery): List<BookEntity>

    @Query("SELECT * FROM books WHERE id = :id")
    suspend fun book(id: String): BookEntity?

    @Query("SELECT * FROM books WHERE id = :id")
    fun observeBook(id: String): Flow<BookEntity?>

    /** Libros sin portada cuya portada no fue fijada a mano (para el Cover Finder masivo). */
    @Query("SELECT id FROM books WHERE cover_path IS NULL AND locked_fields NOT LIKE '%cover%' ORDER BY added_at DESC")
    suspend fun booksMissingCover(): List<String>

    @Query("SELECT COUNT(*) FROM books")
    suspend fun count(): Int

    @Query(
        """SELECT COUNT(*) AS total,
        SUM(reading_state = 'PENDING') AS pending, SUM(reading_state = 'LISTENING') AS listening,
        SUM(reading_state = 'FINISHED') AS finished, SUM(favorite) AS favorites FROM books""",
    )
    fun observeStats(): Flow<LibraryStats>

    @Upsert
    suspend fun upsert(book: BookEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(books: List<BookEntity>): List<Long>

    @Update
    suspend fun update(book: BookEntity)

    @Query("DELETE FROM books WHERE id IN (:ids)")
    suspend fun delete(ids: List<String>)

    // --- Edición masiva ---
    @Query("UPDATE books SET favorite = :favorite WHERE id IN (:ids)")
    suspend fun setFavorite(ids: List<String>, favorite: Boolean)

    @Query("UPDATE books SET reading_state = :state WHERE id IN (:ids)")
    suspend fun setState(ids: List<String>, state: ReadingState)

    @Query("UPDATE books SET voice_id = :voiceId WHERE id IN (:ids)")
    suspend fun setVoice(ids: List<String>, voiceId: String?)

    @Query("UPDATE books SET language = :language WHERE id IN (:ids)")
    suspend fun setLanguage(ids: List<String>, language: String?)

    @Query("UPDATE books SET genre = :genre WHERE id IN (:ids)")
    suspend fun setGenre(ids: List<String>, genre: String?)

    @Query(
        """UPDATE books SET pos_chapter = :chapter, pos_segment = :segment, progress = :progress,
        last_played_at = :now, reading_state = CASE WHEN :progress >= 0.995 THEN 'FINISHED' ELSE 'LISTENING' END WHERE id = :id""",
    )
    suspend fun updateProgress(id: String, chapter: Int, segment: Int, progress: Float, now: Long)

    @Query(
        """UPDATE books SET pos_chapter = :chapter, pos_segment = :fileIndex, pos_offset_ms = :offsetMs, progress = :progress,
        last_played_at = :now, reading_state = CASE WHEN :progress >= 0.995 THEN 'FINISHED' ELSE 'LISTENING' END WHERE id = :id""",
    )
    suspend fun updateAudioProgress(id: String, chapter: Int, fileIndex: Int, offsetMs: Long, progress: Float, now: Long)

    @Query("SELECT * FROM books WHERE storage_mode = 'REFERENCE'")
    suspend fun referencedBooks(): List<BookEntity>

    @Query("UPDATE books SET missing = :missing WHERE id = :id")
    suspend fun setMissing(id: String, missing: Boolean)

    @Query("UPDATE books SET source_uri = :uri, missing = 0 WHERE id = :id")
    suspend fun relink(id: String, uri: String)

    // --- Secciones de Home ---
    @Query("SELECT * FROM books WHERE reading_state = 'LISTENING' ORDER BY last_played_at DESC LIMIT :limit")
    fun observeContinue(limit: Int): Flow<List<BookEntity>>

    @Query("SELECT * FROM books ORDER BY added_at DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<BookEntity>>

    @Query("SELECT DISTINCT language FROM books WHERE language IS NOT NULL ORDER BY language")
    fun observeLanguages(): Flow<List<String>>

    @Query("SELECT DISTINCT genre FROM books WHERE genre IS NOT NULL ORDER BY genre")
    fun observeGenres(): Flow<List<String>>

    // --- Etiquetas ---
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTag(tag: TagEntity): Long

    @Query("SELECT id FROM tags WHERE name = :name")
    suspend fun tagId(name: String): Long?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addTags(refs: List<BookTagCrossRef>)

    @Query("SELECT t.name FROM tags t JOIN book_tags bt ON bt.tag_id = t.id WHERE bt.book_id = :bookId ORDER BY t.name")
    fun observeTags(bookId: String): Flow<List<String>>

    @Query("SELECT name FROM tags ORDER BY name")
    fun observeAllTags(): Flow<List<String>>

    @Transaction
    suspend fun tagBooks(ids: List<String>, tag: String) {
        val clean = tag.trim()
        if (clean.isEmpty()) return
        insertTag(TagEntity(name = clean))
        val tagId = tagId(clean) ?: return
        addTags(ids.map { BookTagCrossRef(it, tagId) })
    }

    // --- Colecciones ---
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCollection(collection: CollectionEntity): Long

    @Query("UPDATE collections SET name = :name WHERE id = :id")
    suspend fun renameCollection(id: Long, name: String)

    @Query("DELETE FROM collections WHERE id = :id")
    suspend fun deleteCollection(id: Long)

    @Query(
        """SELECT c.id AS id, c.name AS name, COUNT(bc.book_id) AS count FROM collections c
        LEFT JOIN book_collections bc ON bc.collection_id = c.id GROUP BY c.id ORDER BY c.sort_order, c.name""",
    )
    fun observeCollections(): Flow<List<CollectionWithCount>>

    @Query(
        """SELECT c.id AS id, c.name AS name, COUNT(bc.book_id) AS count FROM collections c
        LEFT JOIN book_collections bc ON bc.collection_id = c.id GROUP BY c.id ORDER BY c.sort_order, c.name""",
    )
    suspend fun collections(): List<CollectionWithCount>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addToCollection(refs: List<BookCollectionCrossRef>)

    @Query("DELETE FROM book_collections WHERE collection_id = :collectionId AND book_id IN (:ids)")
    suspend fun removeFromCollection(collectionId: Long, ids: List<String>)

    // --- Marcadores ---
    @Insert
    suspend fun insertBookmark(bookmark: BookmarkEntity): Long

    @Query("SELECT * FROM bookmarks WHERE book_id = :bookId ORDER BY chapter, segment")
    fun observeBookmarks(bookId: String): Flow<List<BookmarkEntity>>

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteBookmark(id: Long)
}
