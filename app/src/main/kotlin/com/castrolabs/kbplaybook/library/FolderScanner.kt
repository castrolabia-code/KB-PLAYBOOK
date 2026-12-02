package com.castrolabs.kbplaybook.library

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract

/** Trabajo de importación resultante del escaneo de una carpeta. */
sealed interface ImportJob {
    data class Document(val uri: Uri) : ImportJob
    /** Varios archivos de audio de una misma carpeta: un audiolibro con un capítulo por archivo. */
    data class AudioGroup(val uris: List<Uri>, val title: String) : ImportJob
}

/**
 * Recorre una carpeta elegida con el selector del sistema (Storage Access Framework: almacenamiento
 * interno, tarjeta SD, Drive...). Toma permiso persistente de lectura para el modo referencia.
 * Límites: 8 niveles de profundidad y 5.000 archivos.
 */
class FolderScanner(private val context: Context) {
    private val docExtensions = setOf("epub", "pdf", "txt", "docx", "html", "htm", "xhtml", "fb2")

    fun scan(tree: Uri): List<ImportJob> {
        runCatching { context.contentResolver.takePersistableUriPermission(tree, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        val rootId = DocumentsContract.getTreeDocumentId(tree)
        val jobs = mutableListOf<ImportJob>()
        var seen = 0
        fun walk(docId: String, folderName: String, depth: Int) {
            if (depth > 8 || seen > 5_000) return
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
            val audio = mutableListOf<Pair<String, Uri>>()
            val subfolders = mutableListOf<Pair<String, String>>()
            context.contentResolver.query(
                children,
                arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE),
                null, null, null,
            )?.use { c ->
                while (c.moveToNext()) {
                    seen++
                    val id = c.getString(0); val name = c.getString(1).orEmpty(); val mime = c.getString(2).orEmpty()
                    val ext = name.substringAfterLast('.', "").lowercase()
                    val uri = DocumentsContract.buildDocumentUriUsingTree(tree, id)
                    when {
                        mime == DocumentsContract.Document.MIME_TYPE_DIR -> subfolders += id to name
                        ext in BookStore.AUDIO_EXTENSIONS -> audio += name to uri
                        ext in docExtensions -> jobs += ImportJob.Document(uri)
                    }
                }
            }
            when {
                audio.size > 1 -> jobs += ImportJob.AudioGroup(audio.sortedWith(compareBy(NaturalOrder) { it.first }).map { it.second }, folderName)
                audio.size == 1 -> jobs += ImportJob.Document(audio.single().second)
            }
            subfolders.forEach { (id, name) -> walk(id, name, depth + 1) }
        }
        val rootName = rootId.substringAfterLast(':').substringAfterLast('/').ifBlank { "Audiolibro" }
        walk(rootId, rootName, 0)
        return jobs
    }

    /** Orden natural: "Parte 2" antes que "Parte 10". */
    object NaturalOrder : Comparator<String> {
        private val chunks = Regex("\\d+|\\D+")
        override fun compare(a: String, b: String): Int {
            val ca = chunks.findAll(a.lowercase()).map { it.value }.toList()
            val cb = chunks.findAll(b.lowercase()).map { it.value }.toList()
            for (i in 0 until minOf(ca.size, cb.size)) {
                val x = ca[i]; val y = cb[i]
                val r = if (x[0].isDigit() && y[0].isDigit()) (x.toBigInteger().compareTo(y.toBigInteger())) else x.compareTo(y)
                if (r != 0) return r
            }
            return ca.size - cb.size
        }
    }
}
