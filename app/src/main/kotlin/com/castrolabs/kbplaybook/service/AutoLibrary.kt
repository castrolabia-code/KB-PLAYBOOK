package com.castrolabs.kbplaybook.service

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.castrolabs.kbplaybook.R
import com.castrolabs.kbplaybook.core.database.BookEntity
import com.castrolabs.kbplaybook.core.database.LibraryDao
import com.castrolabs.kbplaybook.core.database.LibraryQuery
import com.castrolabs.kbplaybook.core.database.ReadingState
import com.castrolabs.kbplaybook.core.database.SortField
import java.io.File

/**
 * Árbol navegable que ven Android Auto y otros navegadores multimedia (§17):
 * Raíz → Continuar · Biblioteca (A–Z) · Favoritos · Recientes · Colecciones → libros reproducibles.
 * Los identificadores son estables y no exponen rutas de archivos.
 */
class AutoLibrary(private val context: Context, private val dao: LibraryDao) {

    fun root(): MediaItem = folder(ROOT, context.getString(R.string.app_name), MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)

    suspend fun children(parentId: String): List<MediaItem> = when {
        parentId == ROOT -> listOf(
            folder(CONTINUE, context.getString(R.string.auto_continue), MediaMetadata.MEDIA_TYPE_FOLDER_AUDIO_BOOKS),
            folder(ALL, context.getString(R.string.auto_library), MediaMetadata.MEDIA_TYPE_FOLDER_AUDIO_BOOKS),
            folder(FAVORITES, context.getString(R.string.auto_favorites), MediaMetadata.MEDIA_TYPE_FOLDER_AUDIO_BOOKS),
            folder(RECENT, context.getString(R.string.auto_recent), MediaMetadata.MEDIA_TYPE_FOLDER_AUDIO_BOOKS),
            folder(COLLECTIONS, context.getString(R.string.auto_collections), MediaMetadata.MEDIA_TYPE_FOLDER_MIXED),
        )
        parentId == CONTINUE -> books(LibraryQuery(states = setOf(ReadingState.LISTENING), sort = SortField.LAST_PLAYED))
        parentId == ALL -> books(LibraryQuery(sort = SortField.TITLE, descending = false))
        parentId == FAVORITES -> books(LibraryQuery(favoritesOnly = true, sort = SortField.TITLE, descending = false))
        parentId == RECENT -> books(LibraryQuery(sort = SortField.ADDED))
        parentId == COLLECTIONS -> dao.collections().map {
            folder(COLLECTION_PREFIX + it.id, it.name, MediaMetadata.MEDIA_TYPE_FOLDER_AUDIO_BOOKS)
        }
        parentId.startsWith(COLLECTION_PREFIX) -> parentId.removePrefix(COLLECTION_PREFIX).toLongOrNull()
            ?.let { books(LibraryQuery(collectionId = it, sort = SortField.TITLE, descending = false)) } ?: emptyList()
        else -> emptyList()
    }

    suspend fun item(mediaId: String): MediaItem? = when {
        mediaId == ROOT -> root()
        mediaId.startsWith(BOOK_PREFIX) -> dao.book(mediaId.removePrefix(BOOK_PREFIX))?.let(::bookItem)
        else -> children(ROOT).firstOrNull { it.mediaId == mediaId }
    }

    /** Búsqueda por voz o texto desde el auto ("escuchar El Quijote"). */
    suspend fun search(query: String): List<MediaItem> =
        if (query.isBlank()) books(LibraryQuery(states = setOf(ReadingState.LISTENING), sort = SortField.LAST_PLAYED))
        else books(LibraryQuery(search = query, sort = SortField.TITLE, descending = false))

    private suspend fun books(q: LibraryQuery): List<MediaItem> = dao.query(q.toSql(limit = MAX_ITEMS)).map(::bookItem)

    private fun bookItem(b: BookEntity): MediaItem = MediaItem.Builder()
        .setMediaId(BOOK_PREFIX + b.id)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(b.title)
                .setArtist(b.authors.split('\u001F').filter { it.isNotBlank() }.joinToString(", "))
                .setSubtitle(if (b.progress > 0f) context.getString(R.string.auto_progress, (b.progress * 100).toInt()) else null)
                .setArtworkUri(b.coverPath?.let { Uri.fromFile(File(it)) })
                .setIsBrowsable(false).setIsPlayable(true)
                .setMediaType(MediaMetadata.MEDIA_TYPE_AUDIO_BOOK)
                .build(),
        ).build()

    private fun folder(id: String, title: String, type: Int): MediaItem = MediaItem.Builder()
        .setMediaId(id)
        .setMediaMetadata(MediaMetadata.Builder().setTitle(title).setIsBrowsable(true).setIsPlayable(false).setMediaType(type).build())
        .build()

    companion object {
        const val ROOT = "root"
        const val CONTINUE = "continue"
        const val ALL = "all"
        const val FAVORITES = "favorites"
        const val RECENT = "recent"
        const val COLLECTIONS = "collections"
        const val COLLECTION_PREFIX = "collection:"
        const val BOOK_PREFIX = "book:"
        /** Las pantallas del auto muestran listas cortas; además Android Auto limita los elementos por nivel. */
        const val MAX_ITEMS = 100
    }
}
