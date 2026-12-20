package com.castrolabs.kbplaybook.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Posición de lectura, marcadores, resaltados y notas del lector. */
@Dao
interface ReaderDao {
    @Query("SELECT * FROM reading_positions WHERE book_id = :bookId")
    suspend fun position(bookId: String): ReadingPositionEntity?

    @Upsert
    suspend fun savePosition(p: ReadingPositionEntity)

    @Query("SELECT * FROM reader_marks WHERE book_id = :bookId ORDER BY pdf_page, chapter, paragraph, start_char")
    fun observeMarks(bookId: String): Flow<List<ReaderMarkEntity>>

    @Query("SELECT * FROM reader_marks ORDER BY id")
    suspend fun allMarks(): List<ReaderMarkEntity>

    @Query("SELECT * FROM reading_positions")
    suspend fun allPositions(): List<ReadingPositionEntity>

    @Insert
    suspend fun insertMark(m: ReaderMarkEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMarks(m: List<ReaderMarkEntity>)

    @Query("UPDATE reader_marks SET note = :note, color = :color WHERE id = :id")
    suspend fun updateMark(id: Long, note: String?, color: Int)

    @Query("DELETE FROM reader_marks WHERE id = :id")
    suspend fun deleteMark(id: Long)
}
