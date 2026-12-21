package com.castrolabs.kbplaybook.narration

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.castrolabs.kbplaybook.KbApp
import com.castrolabs.kbplaybook.engine.text.NarrationPlanner
import com.castrolabs.kbplaybook.engine.text.RawChapter
import com.castrolabs.kbplaybook.engine.tts.SynthesisParams
import com.castrolabs.kbplaybook.engine.voicepack.VoiceCatalog
import java.io.File

/**
 * Modo preparado: genera de antemano todo el audio de un texto con una voz neuronal, para escucharlo
 * después sin esperas (útil con voces lentas o teléfonos modestos). Reanudable: los segmentos ya
 * generados se toman de la caché. El libro queda fijado para que la limpieza automática no lo borre.
 */
class PrepareBookWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val graph = (applicationContext as KbApp).graph
        val bookId = inputData.getString(KEY_BOOK) ?: return Result.failure()
        val voice = inputData.getString(KEY_VOICE)?.let(VoiceCatalog::voice) ?: return Result.failure()
        val pause = inputData.getInt(KEY_PAUSE, 450)
        val chapters = if (inputData.getBoolean(KEY_STORED, false)) {
            runCatching { graph.books.chapters(bookId) }.getOrElse { return Result.failure() }
        } else {
            val textFile = inputData.getString(KEY_TEXT_FILE)?.let(::File)?.takeIf { it.isFile } ?: return Result.failure()
            listOf(RawChapter("", textFile.readText()))
        }
        val plan = NarrationPlanner().prepare(chapters).flatMap { it.segments }
        graph.pinBook(bookId, true)
        val renderer = SegmentRenderer(graph.audioCache, graph.neuralSynth(voice), SynthesisParams(), pause, bookId)
        for (i in plan.indices) {
            if (isStopped) return Result.retry()
            // Fase 9.1: una sola síntesis neuronal a la vez. Si hay narración en curso, o el teléfono está muy
            // caliente, se espera; los segmentos ya en caché no necesitan el motor.
            val cached = renderer.isCached(plan, i)
            if (!cached) graph.inference.awaitBackgroundTurn()
            val r = renderer.render(plan, i).getOrElse { e ->
                return Result.failure(workDataOf(KEY_ERROR to (e.message ?: "error")))
            }
            setProgress(workDataOf(KEY_DONE to i + 1, KEY_TOTAL to plan.size))
            if (r.synthesized) {
                // Descanso real de CPU entre segmentos: aquí no hay prisa.
                kotlinx.coroutines.delay(SynthesisPolicy.backgroundRestMs(r.synthMs, graph.inference.level()))
            }
        }
        return Result.success(workDataOf(KEY_DONE to plan.size, KEY_TOTAL to plan.size))
    }

    companion object {
        const val KEY_BOOK = "book"
        const val KEY_VOICE = "voice"
        const val KEY_TEXT_FILE = "text_file"
        const val KEY_PAUSE = "pause"
        const val KEY_DONE = "done"
        const val KEY_TOTAL = "total"
        const val KEY_ERROR = "error"
        const val KEY_STORED = "stored"

        fun uniqueName(bookId: String) = "prepare-$bookId"

        fun enqueue(context: Context, bookId: String, voiceId: String, text: String, paragraphPauseMs: Int) {
            val dir = File(context.filesDir, "prepare").apply { mkdirs() }
            val textFile = File(dir, bookId.hashCode().toUInt().toString() + ".txt").apply { writeText(text) }
            val data: Data = workDataOf(
                KEY_BOOK to bookId, KEY_VOICE to voiceId, KEY_TEXT_FILE to textFile.absolutePath, KEY_PAUSE to paragraphPauseMs,
            )
            val request = OneTimeWorkRequestBuilder<PrepareBookWorker>().setInputData(data).build()
            WorkManager.getInstance(context).enqueueUniqueWork(uniqueName(bookId), ExistingWorkPolicy.REPLACE, request)
        }

        /** Prepara un libro de la biblioteca (lee sus capítulos guardados). */
        fun enqueueStoredBook(context: Context, bookId: String, voiceId: String, paragraphPauseMs: Int) {
            val data = workDataOf(KEY_BOOK to bookId, KEY_VOICE to voiceId, KEY_STORED to true, KEY_PAUSE to paragraphPauseMs)
            val request = OneTimeWorkRequestBuilder<PrepareBookWorker>().setInputData(data).build()
            WorkManager.getInstance(context).enqueueUniqueWork(uniqueName(bookId), ExistingWorkPolicy.REPLACE, request)
        }

        fun cancel(context: Context, bookId: String) =
            WorkManager.getInstance(context).cancelUniqueWork(uniqueName(bookId))
    }
}
