package com.castrolabs.kbplaybook.extras

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.castrolabs.kbplaybook.KbApp
import com.castrolabs.kbplaybook.engine.text.NarrationPlanner
import com.castrolabs.kbplaybook.engine.tts.SynthesisParams
import com.castrolabs.kbplaybook.engine.voicepack.VoiceCatalog
import com.castrolabs.kbplaybook.narration.NeuralSynthesizer
import com.castrolabs.kbplaybook.narration.SegmentRenderer
import java.io.File

/**
 * Exporta la narración de un libro (capítulos [from]..[to]) a archivos M4A (AAC) en la carpeta que eligió el usuario.
 * Un archivo por capítulo o uno solo. Reanudable: los segmentos ya generados quedan en la caché y los archivos
 * terminados se recuerdan, así que si Android corta el trabajo se retoma donde quedó. Nunca sobrescribe:
 * si el nombre existe, el proveedor de documentos crea "nombre (1)".
 */
class ExportWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val graph = (applicationContext as KbApp).graph
        val bookId = inputData.getString(KEY_BOOK) ?: return Result.failure()
        val voice = inputData.getString(KEY_VOICE)?.let(VoiceCatalog::voice) ?: return fail("voz no disponible")
        val tree = inputData.getString(KEY_TREE)?.let(Uri::parse) ?: return Result.failure()
        val bitrate = inputData.getInt(KEY_BITRATE, 96_000).coerceIn(32_000, 320_000)
        val single = inputData.getBoolean(KEY_SINGLE, false)
        val book = graph.library.book(bookId) ?: return fail("libro no encontrado")
        val pack = VoiceCatalog.pack(voice.packId) ?: return fail("voz no disponible")
        if (!graph.voiceInstaller.isInstalled(pack)) return fail("la voz no está descargada")

        val chapters = runCatching { graph.books.chapters(bookId) }.getOrElse { return fail("no se pudo leer el libro") }
        val from = inputData.getInt(KEY_FROM, 0).coerceIn(0, chapters.lastIndex)
        val to = inputData.getInt(KEY_TO, chapters.lastIndex).coerceIn(from, chapters.lastIndex)
        val plan = NarrationPlanner().prepare(chapters).flatMap { it.segments }
        val pause = graph.settings.value.paragraphPauseMs
        val renderer = SegmentRenderer(graph.audioCache, graph.pronounce(NeuralSynthesizer(graph.neural, voice)), SynthesisParams(), pause, bookId)
        val units: List<Pair<String, List<Int>>> = if (single) {
            listOf(book.title to plan.indices.filter { plan[it].position.chapterIndex in from..to })
        } else (from..to).map { c -> chapters[c].title.ifBlank { "Capítulo ${c + 1}" } to plan.indices.filter { plan[it].position.chapterIndex == c } }
        val total = units.sumOf { it.second.size }.coerceAtLeast(1)

        // Espacio: el audio intermedio (WAV) más el archivo final, con margen.
        val estBytes = units.sumOf { u -> u.second.sumOf { plan[it].text.length } } * 2_940L // ≈ 15 car/s · 22 kHz · 16 bits / 15 · margen
        if (applicationContext.cacheDir.usableSpace < estBytes / 4 + 50L * 1024 * 1024) return fail("espacio insuficiente")

        val doneFile = File(applicationContext.filesDir, "export/${id}.done").apply { parentFile?.mkdirs() }
        val done = if (doneFile.isFile) doneFile.readLines().toMutableSet() else mutableSetOf()
        var progress = units.filter { (n, _) -> n in done }.sumOf { it.second.size }
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val cover = book.coverPath?.let(::File)?.takeIf { it.isFile && it.length() < 4L * 1024 * 1024 }?.readBytes()
        val authors = book.authors.split('\u001F').filter { it.isNotBlank() }.joinToString(", ")

        for ((u, unit) in units.withIndex()) {
            val (name, segs) = unit
            if (name in done || segs.isEmpty()) continue
            val files = ArrayList<File>(segs.size)
            for (i in segs) {
                if (isStopped) return Result.retry()
                val r = renderer.render(plan, i).getOrElse { e -> return fail(e.message ?: "error de síntesis") }
                files += r.file
                progress++
                setProgress(workDataOf(KEY_DONE to progress, KEY_TOTAL to total, KEY_FILE to name))
            }
            val tmp = File(applicationContext.cacheDir, "export-${id}-$u.m4a")
            try {
                AacExporter(bitrate).encode(files, tmp, cancelled = { isStopped })
                Mp4Tags.write(
                    tmp,
                    AudioTags(
                        title = name, artist = authors.ifBlank { null }, album = book.title, genre = book.genre,
                        comment = "Narrado por ${voice.displayName} · KB-PLAYBOOK", track = if (single) null else u + 1,
                        trackTotal = if (single) null else units.size, cover = cover, year = book.year,
                    ),
                )
                val fileName = sanitize(if (single) name else "%02d - %s".format(u + 1, name)) + ".m4a"
                val doc = DocumentsContract.createDocument(applicationContext.contentResolver, parent, "audio/mp4", fileName)
                    ?: return fail("no se pudo crear el archivo en la carpeta elegida")
                applicationContext.contentResolver.openOutputStream(doc, "w")!!.use { out -> tmp.inputStream().use { it.copyTo(out) } }
            } catch (e: InterruptedException) {
                return Result.retry()
            } catch (e: Exception) {
                return fail(e.message ?: e.javaClass.simpleName)
            } finally { tmp.delete() }
            done += name
            doneFile.writeText(done.joinToString("\n"))
        }
        doneFile.delete()
        return Result.success(workDataOf(KEY_DONE to total, KEY_TOTAL to total, KEY_FILES to units.size))
    }

    private fun fail(msg: String) = Result.failure(workDataOf(KEY_ERROR to msg))

    companion object {
        const val KEY_BOOK = "book"; const val KEY_VOICE = "voice"; const val KEY_TREE = "tree"; const val KEY_BITRATE = "bitrate"
        const val KEY_SINGLE = "single"; const val KEY_FROM = "from"; const val KEY_TO = "to"
        const val KEY_DONE = "done"; const val KEY_TOTAL = "total"; const val KEY_FILE = "file"; const val KEY_FILES = "files"; const val KEY_ERROR = "error"
        val BITRATES = listOf(64_000, 96_000, 128_000, 192_000)

        fun uniqueName(bookId: String) = "export-$bookId"

        /** Nombres válidos en cualquier sistema de archivos (FAT de tarjetas SD incluido). */
        fun sanitize(s: String): String = s.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").replace(Regex("\\s+"), " ").trim().take(120).ifEmpty { "audio" }

        fun enqueue(context: Context, bookId: String, voiceId: String, tree: Uri, bitrate: Int, single: Boolean, from: Int, to: Int) {
            val data = workDataOf(
                KEY_BOOK to bookId, KEY_VOICE to voiceId, KEY_TREE to tree.toString(), KEY_BITRATE to bitrate,
                KEY_SINGLE to single, KEY_FROM to from, KEY_TO to to,
            )
            WorkManager.getInstance(context).enqueueUniqueWork(
                uniqueName(bookId), ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<ExportWorker>().setInputData(data).build(),
            )
        }

        fun cancel(context: Context, bookId: String) = WorkManager.getInstance(context).cancelUniqueWork(uniqueName(bookId))

        /** Tamaño aproximado del resultado (para avisar antes de exportar). */
        fun estimateBytes(durationMs: Long, bitrate: Int): Long = durationMs / 1000 * bitrate / 8
    }
}
