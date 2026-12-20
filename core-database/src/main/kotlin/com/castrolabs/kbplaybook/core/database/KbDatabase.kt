package com.castrolabs.kbplaybook.core.database

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import java.text.Normalizer

class Converters {
    @TypeConverter fun stateToString(s: ReadingState): String = s.name
    @TypeConverter fun stringToState(s: String): ReadingState = ReadingState.valueOf(s)
    @TypeConverter fun modeToString(m: StorageMode): String = m.name
    @TypeConverter fun stringToMode(s: String): StorageMode = StorageMode.valueOf(s)
    @TypeConverter fun markKindToString(k: ReaderMarkKind): String = k.name
    @TypeConverter fun stringToMarkKind(s: String): ReaderMarkKind = ReaderMarkKind.valueOf(s)
}

@Database(
    entities = [
        BookEntity::class, BookFts::class, TagEntity::class, BookTagCrossRef::class,
        CollectionEntity::class, BookCollectionCrossRef::class, BookmarkEntity::class,
        ListeningSessionEntity::class, PlaylistEntity::class, PlaylistItemEntity::class,
        ReaderMarkEntity::class, ReadingPositionEntity::class,
    ],
    version = 4,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4)],
)
@TypeConverters(Converters::class)
abstract class KbDatabase : RoomDatabase() {
    abstract fun library(): LibraryDao
    abstract fun extras(): ExtrasDao
    abstract fun reader(): ReaderDao

    companion object {
        fun create(context: Context): KbDatabase =
            Room.databaseBuilder(context.applicationContext, KbDatabase::class.java, "kbplaybook.db").build()

        fun inMemory(context: Context): KbDatabase =
            Room.inMemoryDatabaseBuilder(context.applicationContext, KbDatabase::class.java).build()
    }
}

/** Claves de orden: sin acentos, en minúsculas y sin artículos iniciales ("El", "La", "The"...). */
object SortKeys {
    private val ARTICLES = Regex("^(el|la|los|las|un|una|lo|the|a|an|le|les|il|o|os|as)\\s+", RegexOption.IGNORE_CASE)

    fun title(title: String): String = fold(title).replace(ARTICLES, "")

    /** "Gabriel García Márquez" → "garcia marquez gabriel" (apellidos primero, aproximado). */
    fun author(authors: List<String>): String {
        val first = authors.firstOrNull()?.trim().orEmpty()
        if (first.contains(',')) return fold(first)
        val parts = first.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (parts.size < 2) return fold(first)
        return fold((parts.drop(1) + parts.first()).joinToString(" "))
    }

    fun fold(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "").lowercase().trim()
}
