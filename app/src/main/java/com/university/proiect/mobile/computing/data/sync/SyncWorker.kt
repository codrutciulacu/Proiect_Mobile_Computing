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
 * When a sync starts (#28): at app start, after each sign-in (SpoonfulApplication) and after
 * every local write (the repositories' requestSync).
 *
 * WorkManager builds this worker by reflection with the default WorkerFactory; it reaches the
 * hand-built [SyncRunner] through SpoonfulApplication, which is still the Application class
 * under Hilt, so no HiltWorkerFactory is needed.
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
         * Asks for a sync (#28). Returns at once; the write that called it never waits.
         *
         * Unique work with [ExistingWorkPolicy.REPLACE], so there is never more than one sync
         * request, however many edits are made offline or while a run is retrying:
         * - a request still waiting (for the network, or for its backoff) is swapped for the
         *   new one; one run uploads every pending row anyway;
         * - a running sync is stopped and started again, so an edit made during the run is
         *   uploaded too. Stopping is safe: each row's pending flag is cleared only after the
         *   server accepted it, and a re-upload of the same version changes nothing.
         * APPEND_OR_REPLACE was not used: it adds one worker per edit to the chain, so the
         * queue would grow without bound while the phone is offline.
         */
        fun enqueue(context: Context) {
            WorkManager.getInstance(context)
                .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.REPLACE, request())
        }
    }
}
