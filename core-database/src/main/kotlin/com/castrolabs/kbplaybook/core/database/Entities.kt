package com.castrolabs.kbplaybook.core.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Index
import androidx.room.PrimaryKey

/** Estado de lectura del libro. */
enum class ReadingState { PENDING, LISTENING, FINISHED }

/** Cómo se guarda el libro: copia administrada o referencia persistente al archivo del usuario. */
enum class StorageMode { MANAGED_COPY, REFERENCE }

@Entity(
    tableName = "books",
    indices = [
        Index("title_sort"), Index("author_sort"), Index("added_at"), Index("last_played_at"),
        Index("language"), Index("reading_state"), Index("favorite"), Index("format"), Index("year"), Index("genre"),
    ],
)
data class BookEntity(
    /** SHA-256 del contenido del archivo original. */
    @PrimaryKey val id: String,
    val title: String,
    /** Título normalizado para ordenar (sin artículos iniciales ni acentos). */
    @androidx.room.ColumnInfo(name = "title_sort") val titleSort: String,
    val subtitle: String? = null,
    /** Autores separados por U+001F. */
    val authors: String = "",
    @androidx.room.ColumnInfo(name = "author_sort") val authorSort: String = "",
    val publisher: String? = null,
    val year: Int? = null,
    val isbn: String? = null,
    val genre: String? = null,
    val language: String? = null,
    val synopsis: String? = null,
    /** Indica que la sinopsis viene de una fuente bibliográfica y no del contenido (nunca es un resumen generado). */
    @androidx.room.ColumnInfo(name = "synopsis_source") val synopsisSource: String? = null,
    @androidx.room.ColumnInfo(name = "cover_path") val coverPath: String? = null,
    /** Origen de la portada: embedded, openlibrary, googlebooks, user, generated. */
    @androidx.room.ColumnInfo(name = "cover_source") val coverSource: String? = null,
    @androidx.room.ColumnInfo(name = "page_count") val pageCount: Int? = null,
    @androidx.room.ColumnInfo(name = "chapter_count") val chapterCount: Int = 0,
    @androidx.room.ColumnInfo(name = "total_chars") val totalChars: Int = 0,
    @androidx.room.ColumnInfo(name = "estimated_duration_ms") val estimatedDurationMs: Long = 0,
    @androidx.room.ColumnInfo(name = "real_duration_ms") val realDurationMs: Long? = null,
    val format: String,
    @androidx.room.ColumnInfo(name = "storage_mode") val storageMode: StorageMode = StorageMode.MANAGED_COPY,
    /** URI persistente del original (modo referencia) o nombre del archivo importado. */
    @androidx.room.ColumnInfo(name = "source_uri") val sourceUri: String? = null,
    @androidx.room.ColumnInfo(name = "original_name") val originalName: String = "",
    @androidx.room.ColumnInfo(name = "text_version") val textVersion: String = "",
    @androidx.room.ColumnInfo(name = "added_at") val addedAt: Long,
    @androidx.room.ColumnInfo(name = "last_played_at") val lastPlayedAt: Long? = null,
    /** Progreso 0..1 (segmento actual / segmentos totales). */
    val progress: Float = 0f,
    @androidx.room.ColumnInfo(name = "pos_chapter") val posChapter: Int = 0,
    @androidx.room.ColumnInfo(name = "pos_segment") val posSegment: Int = 0,
    /** Audiolibros: milisegundos dentro del archivo actual (pos_segment = índice de archivo). */
    @androidx.room.ColumnInfo(name = "pos_offset_ms", defaultValue = "0") val posOffsetMs: Long = 0,
    @androidx.room.ColumnInfo(name = "reading_state") val readingState: ReadingState = ReadingState.PENDING,
    val favorite: Boolean = false,
    /** Valoración 0 (sin valorar) a 5. */
    val rating: Int = 0,
    val notes: String? = null,
    /** Voz preferida para este libro (null = voz global). */
    @androidx.room.ColumnInfo(name = "voice_id") val voiceId: String? = null,
    /** Campos editados a mano que la búsqueda de metadatos no debe sobrescribir (separados por coma). */
    @androidx.room.ColumnInfo(name = "locked_fields") val lockedFields: String = "",
    /** El archivo referenciado ya no está disponible (movido o borrado). */
    val missing: Boolean = false,
)

/** Índice de texto completo para búsqueda instantánea (sin distinguir acentos). */
@Fts4(contentEntity = BookEntity::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61)
@Entity(tableName = "books_fts")
data class BookFts(
    val title: String,
    val authors: String,
    val publisher: String?,
    val genre: String?,
    val subtitle: String?,
    val isbn: String?,
)

@Entity(tableName = "tags", indices = [Index(value = ["name"], unique = true)])
data class TagEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String)

@Entity(
    tableName = "book_tags",
    primaryKeys = ["book_id", "tag_id"],
    foreignKeys = [
        ForeignKey(entity = BookEntity::class, parentColumns = ["id"], childColumns = ["book_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = TagEntity::class, parentColumns = ["id"], childColumns = ["tag_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("tag_id")],
)
data class BookTagCrossRef(
    @androidx.room.ColumnInfo(name = "book_id") val bookId: String,
    @androidx.room.ColumnInfo(name = "tag_id") val tagId: Long,
)

@Entity(tableName = "collections", indices = [Index(value = ["name"], unique = true)])
data class CollectionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @androidx.room.ColumnInfo(name = "created_at") val createdAt: Long,
    @androidx.room.ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
)

@Entity(
    tableName = "book_collections",
    primaryKeys = ["collection_id", "book_id"],
    foreignKeys = [
        ForeignKey(entity = BookEntity::class, parentColumns = ["id"], childColumns = ["book_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = CollectionEntity::class, parentColumns = ["id"], childColumns = ["collection_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("book_id")],
)
data class BookCollectionCrossRef(
    @androidx.room.ColumnInfo(name = "collection_id") val collectionId: Long,
    @androidx.room.ColumnInfo(name = "book_id") val bookId: String,
    val position: Int = 0,
)

@Entity(
    tableName = "bookmarks",
    foreignKeys = [ForeignKey(entity = BookEntity::class, parentColumns = ["id"], childColumns = ["book_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("book_id")],
)
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @androidx.room.ColumnInfo(name = "book_id") val bookId: String,
    val chapter: Int,
    val segment: Int,
    @androidx.room.ColumnInfo(name = "char_offset") val charOffset: Int = 0,
    val label: String? = null,
    val excerpt: String? = null,
    @androidx.room.ColumnInfo(name = "created_at") val createdAt: Long,
)

/**
 * Tiempo escuchado (estadísticas, §22). Sin clave foránea: las estadísticas se conservan aunque se quite el libro
 * (se guarda una copia del título). [day] es la fecha local en formato AAAAMMDD.
 */
@Entity(tableName = "listening_sessions", indices = [Index("day"), Index("book_id")])
data class ListeningSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @androidx.room.ColumnInfo(name = "book_id") val bookId: String,
    @androidx.room.ColumnInfo(name = "book_title") val bookTitle: String,
    @androidx.room.ColumnInfo(name = "started_at") val startedAt: Long,
    @androidx.room.ColumnInfo(name = "duration_ms") val durationMs: Long,
    val day: Int,
    /** "voice" (narración sintetizada) o "audio" (audiolibro). */
    val kind: String,
)

/**
 * Lista de reproducción. Con [smartQuery] (JSON de [LibraryQuery]) es una **lista inteligente**: su contenido
 * se calcula con el filtro cada vez; sin él, es una lista manual ordenada ([PlaylistItemEntity]).
 */
@Entity(tableName = "playlists", indices = [Index(value = ["name"], unique = true)])
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @androidx.room.ColumnInfo(name = "smart_query") val smartQuery: String? = null,
    @androidx.room.ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
    tableName = "playlist_items",
    primaryKeys = ["playlist_id", "book_id"],
    foreignKeys = [
        ForeignKey(entity = PlaylistEntity::class, parentColumns = ["id"], childColumns = ["playlist_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = BookEntity::class, parentColumns = ["id"], childColumns = ["book_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("book_id")],
)
data class PlaylistItemEntity(
    @androidx.room.ColumnInfo(name = "playlist_id") val playlistId: Long,
    @androidx.room.ColumnInfo(name = "book_id") val bookId: String,
    val position: Int,
)

/** Tipo de marca del lector. */
enum class ReaderMarkKind { BOOKMARK, HIGHLIGHT }

/**
 * Marca del lector: marcador de página o resaltado (con nota opcional). Para texto se guarda capítulo, párrafo y rango
 * de caracteres; para las páginas originales de un PDF, [pdfPage] (si no, −1).
 */
@Entity(
    tableName = "reader_marks",
    foreignKeys = [ForeignKey(entity = BookEntity::class, parentColumns = ["id"], childColumns = ["book_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("book_id")],
)
data class ReaderMarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @androidx.room.ColumnInfo(name = "book_id") val bookId: String,
    val kind: ReaderMarkKind,
    val chapter: Int = 0,
    val paragraph: Int = 0,
    @androidx.room.ColumnInfo(name = "start_char") val startChar: Int = 0,
    @androidx.room.ColumnInfo(name = "end_char") val endChar: Int = 0,
    @androidx.room.ColumnInfo(name = "pdf_page", defaultValue = "-1") val pdfPage: Int = -1,
    /** Color del resaltado (índice de la paleta del lector). */
    val color: Int = 0,
    val note: String? = null,
    val excerpt: String? = null,
    @androidx.room.ColumnInfo(name = "created_at") val createdAt: Long,
)

/** Dónde quedó la lectura de cada libro (independiente de la posición de escucha). */
@Entity(
    tableName = "reading_positions",
    foreignKeys = [ForeignKey(entity = BookEntity::class, parentColumns = ["id"], childColumns = ["book_id"], onDelete = ForeignKey.CASCADE)],
)
data class ReadingPositionEntity(
    @PrimaryKey @androidx.room.ColumnInfo(name = "book_id") val bookId: String,
    val chapter: Int = 0,
    val paragraph: Int = 0,
    @androidx.room.ColumnInfo(name = "char_offset") val charOffset: Int = 0,
    @androidx.room.ColumnInfo(name = "pdf_page", defaultValue = "-1") val pdfPage: Int = -1,
    /** Fracción leída del libro (0..1), para mostrar el avance de lectura. */
    val fraction: Float = 0f,
    /** El PDF se estaba leyendo en páginas originales (verdadero) o como texto adaptable. */
    @androidx.room.ColumnInfo(name = "pdf_pages_mode", defaultValue = "1") val pdfPagesMode: Boolean = true,
    @androidx.room.ColumnInfo(name = "updated_at") val updatedAt: Long,
)
