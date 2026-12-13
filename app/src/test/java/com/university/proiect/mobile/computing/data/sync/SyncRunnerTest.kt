package com.university.proiect.mobile.computing.data.sync

import com.university.proiect.mobile.computing.data.auth.RemoteRefresh
import com.university.proiect.mobile.computing.data.remote.RemoteError
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

/** Sync run rules of #27, with fakes for the upload and the refresh. */
class SyncRunnerTest {

    private val calls = mutableListOf<String>()

    private fun runner(
        signedIn: Boolean = true,
        report: UploadReport = UploadReport(uploaded = 1),
        refresh: RemoteRefresh = RemoteRefresh { calls += "refresh" }
    ) = SyncRunner(
        isSignedIn = { signedIn },
        upload = { calls += "upload"; report },
        refresh = refresh
    )

    @Test
    fun uploadsThenRefreshes() = runTest {
        assertEquals(SyncRunResult.SUCCESS, runner().run())
        assertEquals(listOf("upload", "refresh"), calls)
    }

    @Test
    fun signedOutDoesNothing() = runTest {
        assertEquals(SyncRunResult.SUCCESS, runner(signedIn = false).run())
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun noNetworkRetriesWithoutRefresh() = runTest {
        val report = UploadReport(retryLater = 1, stoppedBy = RemoteError.NoNetwork)
        assertEquals(SyncRunResult.RETRY, runner(report = report).run())
        assertEquals(listOf("upload"), calls)
    }

    @Test
    fun lostSessionFailsWithoutRefresh() = runTest {
        val report = UploadReport(failed = 1, stoppedBy = RemoteError.NotSignedIn)
        assertEquals(SyncRunResult.FAILURE, runner(report = report).run())
        assertEquals(listOf("upload"), calls)
    }

    @Test
    fun retryableUploadErrorStillRefreshesThenRetries() = runTest {
        assertEquals(SyncRunResult.RETRY, runner(report = UploadReport(retryLater = 1)).run())
        assertEquals(listOf("upload", "refresh"), calls)
    }

    @Test
    fun refusedChangeFails() = runTest {
        assertEquals(SyncRunResult.FAILURE, runner(report = UploadReport(uploaded = 2, failed = 1)).run())
    }

    @Test
    fun failedRefreshRetries() = runTest {
        val failing = RemoteRefresh { throw IOException("offline") }
        assertEquals(SyncRunResult.RETRY, runner(refresh = failing).run())
    }

    @Test
    fun failedRefreshRetriesEvenAfterARefusedChange() = runTest {
        val failing = RemoteRefresh { throw IOException("offline") }
        assertEquals(SyncRunResult.RETRY, runner(report = UploadReport(failed = 1), refresh = failing).run())
    }
}
