package com.castrolabs.kbplaybook

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.castrolabs.kbplaybook.core.database.BookmarkEntity
import com.castrolabs.kbplaybook.core.database.ListeningSessionEntity
import com.castrolabs.kbplaybook.extras.BackupCrypto
import com.castrolabs.kbplaybook.extras.BackupPart
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Respaldo y restauración reales (base de datos y archivos), sin y con contraseña. Datos sintéticos. */
@RunWith(AndroidJUnit4::class)
class BackupTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val graph get() = (ctx.applicationContext as KbApp).graph
    private val dao get() = graph.database.library()
    private val extras get() = graph.database.extras()
    private var bookId: String? = null
    private val listName = "Lista sintética ${System.nanoTime()}"

    private fun epub(): File {
        val f = File(ctx.cacheDir, "bk-${System.nanoTime()}.epub")
        ZipOutputStream(f.outputStream()).use { z ->
            fun put(n: String, s: String) { z.putNextEntry(ZipEntry(n)); z.write(s.toByteArray()); z.closeEntry() }
            put("mimetype", "application/epub+zip")
            put("META-INF/container.xml", "<container><rootfiles><rootfile full-path=\"c.opf\"/></rootfiles></container>")
            put("c.opf", """<package><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>Respaldo sintético ${System.nanoTime()}</dc:title><dc:language>es</dc:language></metadata>
<manifest><item id="a" href="a.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="a"/></spine></package>""")
            put("a.xhtml", "<html><body><h1>Uno</h1><p>Texto de prueba para el respaldo.</p></body></html>")
        }
        return f
    }

    @After
    fun cleanup(): Unit = runBlocking {
        extras.playlistId(listName)?.let { extras.deletePlaylist(it) }
        bookId?.let { graph.library.remove(listOf(it)) }
    }

    @Test
    fun respaldoYRestauracionCombinada(): Unit = runBlocking {
        val book = graph.library.import(Uri.fromFile(epub()), false, null) {}
        bookId = book.id
        dao.insertBookmark(BookmarkEntity(bookId = book.id, chapter = 0, segment = 1, label = "nota sintética", createdAt = 1_700_000_000_000))
        graph.playlists.createManual(listName, listOf(book.id))
        extras.insertSession(ListeningSessionEntity(bookId = book.id, bookTitle = book.title, startedAt = 1_700_000_123_000, durationMs = 61_000, day = 20231114, kind = "voice"))
        graph.library.saveProgress(book.id, 0, 1, 0.4f)

        val report = StringBuilder()
        for (password in listOf<CharArray?>(null, "clave-sintetica-123".toCharArray())) {
            val target = File(ctx.cacheDir, "backup-${System.nanoTime()}.bin").apply { createNewFile() }
            val bytes = graph.backups.export(Uri.fromFile(target), includeFiles = true, password = password?.copyOf())
            report.append("cifrado=").append(password != null).append(" bytes=").append(bytes).append(" archivo=").append(target.length()).append('\n')
            assertEquals(password != null, BackupCrypto.isEncrypted(target.readBytes().copyOf(4)))

            // Se pierde parte del estado local...
            extras.playlistId(listName)?.let { extras.deletePlaylist(it) }
            graph.database.openHelper.writableDatabase.execSQL("DELETE FROM bookmarks WHERE book_id = ?", arrayOf(book.id))

            if (password != null) {
                try { graph.backups.inspect(Uri.fromFile(target), "otra".toCharArray()); fail("debía rechazar la contraseña") } catch (_: BackupCrypto.WrongPasswordException) { }
            }
            val info = graph.backups.inspect(Uri.fromFile(target), password?.copyOf())
            assertTrue(info.books >= 1 && info.hasFiles)
            val r = graph.backups.restore(Uri.fromFile(target), password?.copyOf(), setOf(BackupPart.LIBRARY, BackupPart.PLAYLISTS, BackupPart.STATS))
            report.append("restaurado=").append(r).append('\n')
            // ...y vuelve, sin duplicar sesiones ni pisar el libro.
            val marks = graph.database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM bookmarks WHERE book_id = ?", arrayOf(book.id)).use { it.moveToFirst(); it.getInt(0) }
            assertEquals(1, marks)
            val id = extras.playlistId(listName)
            assertTrue("la lista vuelve", id != null)
            assertEquals(listOf(book.id), extras.playlistBooks(id!!).map { it.id })
            val sessions = extras.allSessions().count { it.bookId == book.id }
            assertEquals(1, sessions)
            assertEquals(0.4f, dao.book(book.id)!!.progress, 0.001f)
            target.delete()
        }
        Evidence.text("backup_report.txt", report.toString())
    }

    @Test
    fun rechazaRutasPeligrosas(): Unit = runBlocking {
        val f = File(ctx.cacheDir, "evil-${System.nanoTime()}.zip")
        ZipOutputStream(f.outputStream()).use { z ->
            z.putNextEntry(ZipEntry("manifest.json")); z.write("""{"format":"kbplaybook-backup","version":1,"dbVersion":3,"hasFiles":true}""".toByteArray()); z.closeEntry()
            z.putNextEntry(ZipEntry("data.json")); z.write("""{"tables":{}}""".toByteArray()); z.closeEntry()
            z.putNextEntry(ZipEntry("files/library/../../shared_prefs/x.xml")); z.write("x".toByteArray()); z.closeEntry()
        }
        try {
            graph.backups.restore(Uri.fromFile(f), null, setOf(BackupPart.FILES))
            fail("debía rechazar la ruta")
        } catch (e: Exception) {
            assertTrue(e.message.orEmpty().contains("ruta"))
        }
        assertTrue(!File(ctx.filesDir.parentFile, "shared_prefs/x.xml").exists())
        f.delete()
    }
}
