package com.university.proiect.mobile.computing.data.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.university.proiect.mobile.computing.SpoonfulApplication
import java.util.concurrent.TimeUnit

/**
 * Background sync (#27): runs [SyncRunner] when the phone is online.
 *
 * - WorkManager stores the request in its own database, so a pending sync survives app
 *   restarts and reboots, and runs only when [NetworkType.CONNECTED] is met.
 * - CoroutineWorker runs doWork off the main thread; Room and Supabase calls are suspend
 *   functions on their own dispatchers.
 * - RETRY waits longer each time (exponential backoff, from 30 seconds).
 *
 * When to start a sync (after an edit, at app start) is #28: call [enqueue].
 */
class SyncWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val runner = (applicationContext as SpoonfulApplication).syncRunner
        return when (runner.run()) {
            SyncRunResult.SUCCESS -> Result.success()
            SyncRunResult.RETRY -> Result.retry()
            SyncRunResult.FAILURE -> Result.failure()
        }
    }

    companion object {
        const val UNIQUE_WORK_NAME = "spoonful-sync"

        /** A one-time sync that waits for a network connection. */
        fun request(): OneTimeWorkRequest =
            OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()

        /**
         * Asks for a sync (#28). Unique work: at most one sync at a time. A request made while
         * one is running is added after it (an edit made during the run is not missed);
         * after a failed run it replaces it.
         */
        fun enqueue(context: Context) {
            WorkManager.getInstance(context)
                .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request())
        }
    }
}
