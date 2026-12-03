package com.castrolabs.kbplaybook.extras

import com.castrolabs.kbplaybook.core.database.BookEntity
import com.castrolabs.kbplaybook.core.database.KbDatabase
import com.castrolabs.kbplaybook.core.database.LibraryQuery
import com.castrolabs.kbplaybook.core.database.LibraryQueryJson
import com.castrolabs.kbplaybook.core.database.PlaylistEntity

/** Listas manuales (orden propio) e inteligentes (filtro guardado que se recalcula cada vez). */
class Playlists(private val db: KbDatabase) {
    private val dao = db.extras()

    fun observe() = dao.observePlaylists()

    /** Devuelve el id, o null si ya existe una lista con ese nombre. */
    suspend fun createManual(name: String, bookIds: List<String> = emptyList()): Long? {
        val n = name.trim().take(80).ifEmpty { return null }
        if (dao.playlistId(n) != null) return null
        val id = dao.insertPlaylist(PlaylistEntity(name = n, createdAt = System.currentTimeMillis()))
        if (bookIds.isNotEmpty()) dao.appendToPlaylist(id, bookIds)
        return id
    }

    suspend fun createSmart(name: String, query: LibraryQuery): Long? {
        val n = name.trim().take(80).ifEmpty { return null }
        if (dao.playlistId(n) != null) return null
        return dao.insertPlaylist(PlaylistEntity(name = n, smartQuery = LibraryQueryJson.write(query), createdAt = System.currentTimeMillis()))
    }

    suspend fun books(id: Long): List<BookEntity> {
        val p = dao.playlist(id) ?: return emptyList()
        val smart = p.smartQuery ?: return dao.playlistBooks(id)
        return db.library().query(LibraryQueryJson.read(smart).toSql(limit = MAX_SMART))
    }

    suspend fun append(id: Long, bookIds: List<String>) = dao.appendToPlaylist(id, bookIds)
    suspend fun remove(id: Long, bookId: String) = dao.removeItem(id, bookId)
    suspend fun reorder(id: Long, bookIds: List<String>) = dao.reorder(id, bookIds)
    suspend fun rename(id: Long, name: String) = name.trim().take(80).takeIf { it.isNotEmpty() }?.let { dao.renamePlaylist(id, it) }
    suspend fun delete(id: Long) = dao.deletePlaylist(id)

    companion object { const val MAX_SMART = 500 }
}
