package com.university.proiect.mobile.computing.data.sync

import com.university.proiect.mobile.computing.data.auth.RemoteRefresh
import kotlinx.coroutines.CancellationException

/** How a sync run ended; SyncWorker turns it into Result.success / retry / failure. */
enum class SyncRunResult { SUCCESS, RETRY, FAILURE }

/**
 * One sync run (#27): upload the local changes (#26), then download the server data into
 * Room (#25). Kept apart from SyncWorker, without Android classes, so it can be unit-tested.
 *
 * - Not signed in: nothing to sync, SUCCESS (the next run after sign-in does the work).
 * - The upload stopped early (no network, session lost): its result, without a refresh,
 *   because the refresh would fail the same way.
 * - Otherwise the refresh runs too. If it throws, the run asks for RETRY: the cached data
 *   in Room stays as it was.
 */
class SyncRunner(
    private val isSignedIn: suspend () -> Boolean,
    private val upload: suspend () -> UploadReport,
    private val refresh: RemoteRefresh
) {

    suspend fun run(): SyncRunResult {
        if (!isSignedIn()) return SyncRunResult.SUCCESS

        val report = upload()
        val uploadResult = report.outcome.toSyncRunResult()
        if (report.stoppedBy != null) return uploadResult

        val refreshed = try {
            refresh.refreshFromRemote()
            true
        } catch (e: CancellationException) {
            throw e // the worker was stopped: stay cancelled
        } catch (e: Exception) {
            false
        }

        return when {
            uploadResult == SyncRunResult.RETRY || !refreshed -> SyncRunResult.RETRY
            else -> uploadResult
        }
    }

    private fun UploadRunOutcome.toSyncRunResult(): SyncRunResult = when (this) {
        UploadRunOutcome.SUCCESS -> SyncRunResult.SUCCESS
        UploadRunOutcome.RETRY -> SyncRunResult.RETRY
        UploadRunOutcome.FAILURE -> SyncRunResult.FAILURE
    }
}
