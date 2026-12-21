package com.castrolabs.kbplaybook.extras

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.castrolabs.kbplaybook.core.database.KbDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Qué se puede restaurar por separado (§21). */
enum class BackupPart { LIBRARY, PLAYLISTS, STATS, SETTINGS, FILES }

data class BackupInfo(
    val createdAt: Long, val appVersion: String, val dbVersion: Int,
    val books: Int, val bookmarks: Int, val playlists: Int, val sessions: Int,
    val hasFiles: Boolean, val parts: Set<BackupPart>,
)

data class RestoreResult(
    val booksUpdated: Int, val booksAdded: Int, val booksSkippedNoFile: Int,
    val bookmarksAdded: Int, val playlistsAdded: Int, val sessionsAdded: Int, val settingsRestored: Boolean,
)

/**
 * Respaldos locales en un archivo elegido por el usuario (SAF). Contiene `manifest.json`, `data.json`
 * (tablas de la base, ajustes) y, si se elige, los archivos de los libros y las portadas.
 *
 * - Nunca sobrescribe un archivo existente: el selector de Android crea uno nuevo.
 * - Restauración **combinada**: no borra nada local; el progreso solo se reemplaza si el del respaldo es más reciente.
 * - Sin rutas absolutas en el ZIP; al restaurar se validan nombres, tamaños y cantidad de entradas.
 * - No se guardan voces descargadas ni la caché de audio (se vuelven a obtener).
 */
class BackupManager(private val context: Context, private val db: KbDatabase, private val appVersion: String) {

    private val filesDir = context.filesDir
    private val sql get() = db.openHelper.writableDatabase

    // ------------------------------------------------------------------ exportar

    suspend fun export(target: Uri, includeFiles: Boolean, password: CharArray?, onProgress: (Int, Int) -> Unit = { _, _ -> }): Long = withContext(Dispatchers.IO) {
        val data = JSONObject()
        val tables = JSONObject()
        for (t in TABLES) tables.put(t, dumpTable(t))
        data.put("tables", tables)
        data.put("prefs", JSONObject().apply { PREFS.forEach { put(it, dumpPrefs(it)) } })
        val files = if (includeFiles) collectFiles() else emptyList()
        val manifest = JSONObject()
            .put("format", FORMAT).put("version", 1).put("createdAt", System.currentTimeMillis())
            .put("appVersion", appVersion).put("dbVersion", sql.version)
            .put("books", tables.getJSONArray("books").length()).put("bookmarks", tables.getJSONArray("bookmarks").length())
            .put("playlists", tables.getJSONArray("playlists").length()).put("sessions", tables.getJSONArray("listening_sessions").length())
            .put("hasFiles", includeFiles)
        var written = 0L
        val raw = context.contentResolver.openOutputStream(target, "w") ?: error("no se pudo abrir el destino")
        val out = if (password != null && password.isNotEmpty()) BackupCrypto.encrypt(raw.buffered(), password) else raw.buffered()
        ZipOutputStream(out).use { zip ->
            fun put(name: String, bytes: ByteArray) { zip.putNextEntry(ZipEntry(name)); zip.write(bytes); zip.closeEntry(); written += bytes.size }
            put("manifest.json", manifest.toString(2).toByteArray())
            put("data.json", data.toString().toByteArray())
            files.forEachIndexed { i, (rel, f) ->
                zip.putNextEntry(ZipEntry("files/$rel"))
                f.inputStream().use { written += it.copyTo(zip) }
                zip.closeEntry()
                onProgress(i + 1, files.size)
            }
        }
        written
    }

    /** Archivos de libros copiados a la app (no los referenciados) y portadas, con ruta relativa a filesDir. */
    private fun collectFiles(): List<Pair<String, File>> {
        val out = mutableListOf<Pair<String, File>>()
        for (dirName in FILE_DIRS) {
            val dir = File(filesDir, dirName)
            dir.walkTopDown().filter { it.isFile && !it.path.contains("/.") }.forEach { f ->
                out += f.relativeTo(filesDir).invariantSeparatorsPath to f
            }
        }
        return out
    }

    private fun dumpTable(table: String): JSONArray {
        val arr = JSONArray()
        sql.query("SELECT * FROM $table").use { c ->
            while (c.moveToNext()) {
                val o = JSONObject()
                for (i in 0 until c.columnCount) {
                    when (c.getType(i)) {
                        Cursor.FIELD_TYPE_NULL -> o.put(c.getColumnName(i), JSONObject.NULL)
                        Cursor.FIELD_TYPE_INTEGER -> o.put(c.getColumnName(i), c.getLong(i))
                        Cursor.FIELD_TYPE_FLOAT -> o.put(c.getColumnName(i), c.getDouble(i))
                        Cursor.FIELD_TYPE_STRING -> o.put(c.getColumnName(i), c.getString(i))
                        else -> Unit // BLOB: ninguna tabla los usa
                    }
                }
                // Las portadas se guardan como ruta relativa para poder restaurarlas en otro teléfono.
                if (table == "books") o.optString("cover_path").takeIf { it.isNotEmpty() && it != "null" }?.let { p ->
                    val f = File(p)
                    if (f.startsWith(filesDir)) o.put("cover_path", "rel:" + f.relativeTo(filesDir).invariantSeparatorsPath)
                }
                arr.put(o)
            }
        }
        return arr
    }

    private fun dumpPrefs(name: String): JSONObject {
        val o = JSONObject()
        context.getSharedPreferences(name, Context.MODE_PRIVATE).all.forEach { (k, v) ->
            when (v) {
                is Boolean -> o.put(k, JSONObject().put("t", "b").put("v", v))
                is Int -> o.put(k, JSONObject().put("t", "i").put("v", v))
                is Long -> o.put(k, JSONObject().put("t", "l").put("v", v))
                is Float -> o.put(k, JSONObject().put("t", "f").put("v", v.toDouble()))
                is String -> o.put(k, JSONObject().put("t", "s").put("v", v))
                is Set<*> -> o.put(k, JSONObject().put("t", "ss").put("v", JSONArray(v.filterIsInstance<String>())))
            }
        }
        return o
    }

    // ------------------------------------------------------------------ leer y restaurar

    private fun open(source: Uri, password: CharArray?): InputStream {
        val raw = BufferedInputStream(context.contentResolver.openInputStream(source) ?: error("no se pudo abrir el archivo"), 64 * 1024)
        raw.mark(8)
        val head = ByteArray(4).also { var o = 0; while (o < 4) { val r = raw.read(it, o, 4 - o); if (r < 0) break; o += r } }
        raw.reset()
        return if (BackupCrypto.isEncrypted(head)) {
            if (password == null || password.isEmpty()) throw PasswordRequiredException()
            BackupCrypto.decrypt(raw, password)
        } else raw
    }

    class PasswordRequiredException : Exception("el respaldo está protegido con contraseña")
    class InvalidBackupException(msg: String) : Exception(msg)

    /** Lee solo el manifiesto (para mostrar qué contiene antes de restaurar). */
    suspend fun inspect(source: Uri, password: CharArray?): BackupInfo = withContext(Dispatchers.IO) {
        ZipInputStream(open(source, password)).use { zip ->
            val e = zip.nextEntry ?: throw InvalidBackupException("archivo vacío")
            if (e.name != "manifest.json") throw InvalidBackupException("no es un respaldo de KB-PLAYBOOK")
            parseManifest(String(zip.readLimited(MAX_JSON)))
        }
    }

    private fun parseManifest(text: String): BackupInfo {
        val m = JSONObject(text)
        if (m.optString("format") != FORMAT) throw InvalidBackupException("no es un respaldo de KB-PLAYBOOK")
        val dbv = m.optInt("dbVersion")
        if (dbv > sql.version) throw InvalidBackupException("el respaldo es de una versión más nueva de la app")
        val hasFiles = m.optBoolean("hasFiles")
        return BackupInfo(
            m.optLong("createdAt"), m.optString("appVersion"), dbv, m.optInt("books"), m.optInt("bookmarks"),
            m.optInt("playlists"), m.optInt("sessions"), hasFiles,
            BackupPart.entries.filter { it != BackupPart.FILES || hasFiles }.toSet(),
        )
    }

    suspend fun restore(source: Uri, password: CharArray?, parts: Set<BackupPart>): RestoreResult = withContext(Dispatchers.IO) {
        var data: JSONObject? = null
        var entries = 0
        var total = 0L
        val restoredDirs = mutableSetOf<String>()
        ZipInputStream(open(source, password)).use { zip ->
            while (true) {
                // Android 14+ ya rechaza nombres con "..": se informa con el mismo mensaje claro.
                val e = try { zip.nextEntry } catch (z: java.util.zip.ZipException) { throw InvalidBackupException("ruta no permitida (${z.message})") } ?: break
                if (++entries > MAX_ENTRIES) throw InvalidBackupException("demasiadas entradas")
                when {
                    e.name == "manifest.json" -> parseManifest(String(zip.readLimited(MAX_JSON)))
                    e.name == "data.json" -> data = JSONObject(String(zip.readLimited(MAX_JSON)))
                    e.name.startsWith("files/") && BackupPart.FILES in parts -> {
                        val rel = e.name.removePrefix("files/")
                        if (!safeRelative(rel)) throw InvalidBackupException("ruta no permitida: ${e.name}")
                        val dest = File(filesDir, rel)
                        val top = rel.substringBefore('/') + "/" + rel.substringAfter('/').substringBefore('/')
                        // Nunca se pisa un libro o portada que ya existe en el teléfono.
                        if (dest.exists() && top !in restoredDirs) continue
                        restoredDirs += top
                        dest.parentFile?.mkdirs()
                        val tmp = File(dest.parentFile, ".${dest.name}.part")
                        tmp.outputStream().use { o ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val n = zip.read(buf); if (n < 0) break
                                total += n
                                if (total > MAX_FILES_BYTES) throw InvalidBackupException("respaldo demasiado grande")
                                o.write(buf, 0, n)
                            }
                        }
                        if (!tmp.renameTo(dest)) { tmp.delete(); throw InvalidBackupException("no se pudo escribir $rel") }
                    }
                    else -> Unit
                }
            }
        }
        val d = data ?: throw InvalidBackupException("respaldo incompleto")
        applyData(d, parts)
    }

    private fun safeRelative(rel: String): Boolean {
        if (rel.isEmpty() || rel.startsWith("/") || rel.contains("\\") || rel.split('/').any { it == ".." || it == "." || it.isEmpty() || it.startsWith(".") }) return false
        if (FILE_DIRS.none { rel.startsWith("$it/") }) return false
        return File(filesDir, rel).canonicalFile.startsWith(filesDir.canonicalFile)
    }

    private fun applyData(d: JSONObject, parts: Set<BackupPart>): RestoreResult {
        val t = d.getJSONObject("tables")
        var updated = 0; var added = 0; var skipped = 0; var marks = 0; var lists = 0; var sessions = 0
        val w = sql
        w.beginTransaction()
        try {
            val libraryDir = File(filesDir, "library")
            val tagMap = HashMap<Long, Long>(); val colMap = HashMap<Long, Long>(); val listMap = HashMap<Long, Long>()
            fun localBook(id: String) = w.query("SELECT last_played_at FROM books WHERE id = ?", arrayOf(id)).use { c -> if (c.moveToFirst()) (if (c.isNull(0)) 0L else c.getLong(0)) else null }
            fun hasBook(id: String) = w.query("SELECT 1 FROM books WHERE id = ?", arrayOf(id)).use { it.moveToFirst() }
            val bookCols = columns("books")

            if (BackupPart.LIBRARY in parts) {
                val books = t.getJSONArray("books")
                for (i in 0 until books.length()) {
                    val o = books.getJSONObject(i)
                    val id = o.getString("id")
                    o.optString("cover_path").takeIf { it.startsWith("rel:") }?.let { rel ->
                        val f = File(filesDir, rel.removePrefix("rel:"))
                        o.put("cover_path", if (f.isFile) f.absolutePath else JSONObject.NULL)
                    }
                    val local = localBook(id)
                    if (local == null) {
                        val referenced = o.optString("storage_mode") == "REFERENCE"
                        if (!referenced && !File(libraryDir, "$id/book.properties").isFile) { skipped++; continue }
                        w.insert("books", SQLiteDatabase.CONFLICT_IGNORE, values(o, bookCols))
                        added++
                    } else {
                        // Metadatos y organización del respaldo; el progreso solo si es más reciente.
                        val cv = values(o, bookCols - setOf("id", "source_uri", "storage_mode", "missing", "text_version"))
                        val remote = if (o.isNull("last_played_at")) 0L else o.optLong("last_played_at")
                        if (remote <= local) PROGRESS_COLS.forEach { cv.remove(it) }
                        if (cv.getAsString("cover_path") == null) cv.remove("cover_path")
                        w.update("books", SQLiteDatabase.CONFLICT_IGNORE, cv, "id = ?", arrayOf(id))
                        updated++
                    }
                }
                // Etiquetas y colecciones: por nombre (los id cambian entre teléfonos).
                val tags = t.getJSONArray("tags")
                for (i in 0 until tags.length()) {
                    val o = tags.getJSONObject(i)
                    tagMap[o.getLong("id")] = idByName("tags", o.getString("name")) ?: w.insert("tags", SQLiteDatabase.CONFLICT_IGNORE, ContentValues().apply { put("name", o.getString("name")) })
                }
                val bt = t.getJSONArray("book_tags")
                for (i in 0 until bt.length()) {
                    val o = bt.getJSONObject(i)
                    val tag = tagMap[o.getLong("tag_id")] ?: continue
                    if (!hasBook(o.getString("book_id"))) continue
                    w.insert("book_tags", SQLiteDatabase.CONFLICT_IGNORE, ContentValues().apply { put("book_id", o.getString("book_id")); put("tag_id", tag) })
                }
                val cols = t.getJSONArray("collections")
                for (i in 0 until cols.length()) {
                    val o = cols.getJSONObject(i)
                    colMap[o.getLong("id")] = idByName("collections", o.getString("name"))
                        ?: w.insert("collections", SQLiteDatabase.CONFLICT_IGNORE, values(o, columns("collections") - "id"))
                }
                val bc = t.getJSONArray("book_collections")
                for (i in 0 until bc.length()) {
                    val o = bc.getJSONObject(i)
                    val c = colMap[o.getLong("collection_id")] ?: continue
                    if (!hasBook(o.getString("book_id"))) continue
                    w.insert("book_collections", SQLiteDatabase.CONFLICT_IGNORE, ContentValues().apply { put("collection_id", c); put("book_id", o.getString("book_id")); put("position", o.optInt("position")) })
                }
                val bm = t.getJSONArray("bookmarks")
                for (i in 0 until bm.length()) {
                    val o = bm.getJSONObject(i)
                    if (!hasBook(o.getString("book_id"))) continue
                    val dup = w.query(
                        "SELECT 1 FROM bookmarks WHERE book_id = ? AND chapter = ? AND segment = ? AND created_at = ?",
                        arrayOf(o.getString("book_id"), o.getLong("chapter"), o.getLong("segment"), o.getLong("created_at")),
                    ).use { it.moveToFirst() }
                    if (dup) continue
                    w.insert("bookmarks", SQLiteDatabase.CONFLICT_IGNORE, values(o, columns("bookmarks") - "id")); marks++
                }
                // Lector (respaldos desde la base v4): marcas sin duplicar y la posición de lectura más reciente.
                val rm = t.optJSONArray("reader_marks") ?: JSONArray()
                for (i in 0 until rm.length()) {
                    val o = rm.getJSONObject(i)
                    if (!hasBook(o.getString("book_id"))) continue
                    val dup = w.query(
                        "SELECT 1 FROM reader_marks WHERE book_id = ? AND kind = ? AND chapter = ? AND paragraph = ? AND start_char = ? AND pdf_page = ? AND created_at = ?",
                        arrayOf(o.getString("book_id"), o.getString("kind"), o.getLong("chapter"), o.getLong("paragraph"), o.getLong("start_char"), o.optLong("pdf_page", -1), o.getLong("created_at")),
                    ).use { it.moveToFirst() }
                    if (dup) continue
                    w.insert("reader_marks", SQLiteDatabase.CONFLICT_IGNORE, values(o, columns("reader_marks") - "id")); marks++
                }
                val rp = t.optJSONArray("reading_positions") ?: JSONArray()
                for (i in 0 until rp.length()) {
                    val o = rp.getJSONObject(i)
                    val id = o.getString("book_id")
                    if (!hasBook(id)) continue
                    val local = w.query("SELECT updated_at FROM reading_positions WHERE book_id = ?", arrayOf(id)).use { if (it.moveToFirst()) it.getLong(0) else -1L }
                    if (o.getLong("updated_at") > local) w.insert("reading_positions", SQLiteDatabase.CONFLICT_REPLACE, values(o, columns("reading_positions")))
                }
            }
            if (BackupPart.PLAYLISTS in parts) {
                val pl = t.optJSONArray("playlists") ?: JSONArray()
                for (i in 0 until pl.length()) {
                    val o = pl.getJSONObject(i)
                    val existing = idByName("playlists", o.getString("name"))
                    listMap[o.getLong("id")] = existing ?: w.insert("playlists", SQLiteDatabase.CONFLICT_IGNORE, values(o, columns("playlists") - "id")).also { lists++ }
                }
                val items = t.optJSONArray("playlist_items") ?: JSONArray()
                for (i in 0 until items.length()) {
                    val o = items.getJSONObject(i)
                    val p = listMap[o.getLong("playlist_id")] ?: continue
                    if (!hasBook(o.getString("book_id"))) continue
                    w.insert("playlist_items", SQLiteDatabase.CONFLICT_IGNORE, ContentValues().apply { put("playlist_id", p); put("book_id", o.getString("book_id")); put("position", o.optInt("position")) })
                }
            }
            if (BackupPart.STATS in parts) {
                val s = t.optJSONArray("listening_sessions") ?: JSONArray()
                for (i in 0 until s.length()) {
                    val o = s.getJSONObject(i)
                    val dup = w.query("SELECT 1 FROM listening_sessions WHERE book_id = ? AND started_at = ?", arrayOf(o.getString("book_id"), o.getLong("started_at"))).use { it.moveToFirst() }
                    if (dup) continue
                    w.insert("listening_sessions", SQLiteDatabase.CONFLICT_IGNORE, values(o, columns("listening_sessions") - "id")); sessions++
                }
            }
            w.setTransactionSuccessful()
        } finally { w.endTransaction() }
        // Room no ve los cambios hechos por SQL directo: se notifica a los observadores.
        db.invalidationTracker.refreshVersionsAsync()

        var settings = false
        if (BackupPart.SETTINGS in parts) {
            val prefs = d.optJSONObject("prefs")
            if (prefs != null) { PREFS.forEach { name -> prefs.optJSONObject(name)?.let { restorePrefs(name, it) } }; settings = true }
        }
        return RestoreResult(updated, added, skipped, marks, lists, sessions, settings)
    }

    private fun idByName(table: String, name: String): Long? =
        sql.query("SELECT id FROM $table WHERE name = ?", arrayOf(name)).use { if (it.moveToFirst()) it.getLong(0) else null }

    private fun columns(table: String): Set<String> =
        sql.query("PRAGMA table_info($table)").use { c -> buildSet { while (c.moveToNext()) add(c.getString(c.getColumnIndexOrThrow("name"))) } }

    /** Solo columnas que existen en la versión actual (los respaldos viejos pueden no tener algunas). */
    private fun values(o: JSONObject, cols: Set<String>): ContentValues = ContentValues().apply {
        for (k in o.keys()) {
            if (k !in cols) continue
            when (val v = o.get(k)) {
                JSONObject.NULL -> putNull(k)
                is Int -> put(k, v.toLong())
                is Long -> put(k, v)
                is Double -> put(k, v)
                is Boolean -> put(k, if (v) 1 else 0)
                is String -> put(k, v)
                is Number -> put(k, v.toDouble())
            }
        }
    }

    private fun restorePrefs(name: String, o: JSONObject) {
        val e = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit()
        for (k in o.keys()) {
            val item = o.getJSONObject(k)
            when (item.getString("t")) {
                "b" -> e.putBoolean(k, item.getBoolean("v"))
                "i" -> e.putInt(k, item.getInt("v"))
                "l" -> e.putLong(k, item.getLong("v"))
                "f" -> e.putFloat(k, item.getDouble("v").toFloat())
                "s" -> e.putString(k, item.getString("v"))
                "ss" -> item.getJSONArray("v").let { a -> e.putStringSet(k, (0 until a.length()).map(a::getString).toSet()) }
            }
        }
        e.apply()
    }

    private fun ZipInputStream.readLimited(max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = read(buf); if (n < 0) break
            out.write(buf, 0, n)
            if (out.size() > max) throw InvalidBackupException("datos demasiado grandes")
        }
        return out.toByteArray()
    }

    companion object {
        const val FORMAT = "kbplaybook-backup"
        val TABLES = listOf("books", "tags", "book_tags", "collections", "book_collections", "bookmarks", "playlists", "playlist_items", "listening_sessions", "reader_marks", "reading_positions")
        /** Preferencias del usuario (no las de interfaz interna ni descargas en curso). */
        val PREFS = listOf("kb_settings", "kb_lab", "kb_covers", "kb_reader", "kb_smart_pronunciation")
        val FILE_DIRS = listOf("library", "covers")
        val PROGRESS_COLS = listOf("progress", "pos_chapter", "pos_segment", "pos_offset_ms", "last_played_at", "reading_state")
        const val MAX_JSON = 64 * 1024 * 1024
        const val MAX_ENTRIES = 200_000
        const val MAX_FILES_BYTES = 32L * 1024 * 1024 * 1024
    }
}
