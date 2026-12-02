package com.castrolabs.kbplaybook.covers

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.castrolabs.kbplaybook.KbApp
import kotlinx.coroutines.delay

/**
 * Procesamiento masivo de la biblioteca: busca portadas y datos para los libros sin portada. Respeta
 * la cuota de Open Library con una pausa de 1,2 s entre libros. Reanudable: los ya resueltos se saltean.
 */
class CoverBatchWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val graph = (applicationContext as KbApp).graph
        val ids = graph.database.library().booksMissingCover()
        var assigned = 0; var review = 0; var notFound = 0; var failed = 0
        ids.forEachIndexed { i, id ->
            if (isStopped) return Result.success(progress(i, ids.size, assigned, review, notFound, failed))
            when (graph.coverFinder.auto(id, graph.coverSettings.autoAssignHigh)) {
                AutoResult.ASSIGNED -> assigned++
                AutoResult.NEEDS_REVIEW -> review++
                AutoResult.NOT_FOUND -> notFound++
                AutoResult.FAILED -> failed++
                AutoResult.SKIPPED -> Unit
            }
            setProgress(progress(i + 1, ids.size, assigned, review, notFound, failed))
            delay(1_200)
        }
        return Result.success(progress(ids.size, ids.size, assigned, review, notFound, failed))
    }

    private fun progress(done: Int, total: Int, a: Int, r: Int, n: Int, f: Int) =
        workDataOf("done" to done, "total" to total, "assigned" to a, "review" to r, "notFound" to n, "failed" to f)

    companion object {
        const val NAME = "cover-batch"

        fun enqueue(context: Context, wifiOnly: Boolean) {
            val req = OneTimeWorkRequestBuilder<CoverBatchWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, ExistingWorkPolicy.KEEP, req)
        }

        fun cancel(context: Context) = WorkManager.getInstance(context).cancelUniqueWork(NAME)
    }
}
