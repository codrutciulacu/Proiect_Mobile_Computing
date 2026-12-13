package com.university.proiect.mobile.computing.data.remote

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class RemoteErrorsTest {

    @Test
    fun postgresCodesWinOverHttpStatus() {
        assertEquals(RemoteError.Forbidden, remoteErrorFor(401, "42501"))
        assertEquals(RemoteError.MissingReference, remoteErrorFor(409, "23503"))
        assertEquals(RemoteError.Conflict, remoteErrorFor(409, "23505"))
        assertEquals(RemoteError.InvalidData, remoteErrorFor(400, "23514"))
    }

    @Test
    fun httpStatusWithoutPostgresCode() {
        assertEquals(RemoteError.NotSignedIn, remoteErrorFor(401, null))
        assertEquals(RemoteError.Forbidden, remoteErrorFor(403, null))
        assertEquals(RemoteError.Server(503), remoteErrorFor(503, null))
        assertEquals(RemoteError.Unknown("HTTP 400"), remoteErrorFor(400, null))
    }

    @Test
    fun onlyTemporaryErrorsAreRetryable() {
        assertTrue(RemoteError.NoNetwork.isRetryable)
        assertTrue(RemoteError.Server(500).isRetryable)
        assertTrue(RemoteError.MissingReference.isRetryable)
        assertFalse(RemoteError.NotSignedIn.isRetryable)
        assertFalse(RemoteError.Forbidden.isRetryable)
        assertFalse(RemoteError.Conflict.isRetryable)
        assertFalse(RemoteError.Unknown("x").isRetryable)
        assertFalse(RemoteError.RecipeUnavailable.isRetryable)
        assertFalse(RemoteError.ReviewNotFound.isRetryable)
        assertFalse(RemoteError.InvalidData.isRetryable)
    }

    @Test
    fun networkExceptionsBecomeNoNetwork() {
        assertEquals(RemoteError.NoNetwork, IOException("timeout").toRemoteError())
        assertEquals(RemoteError.Unknown("boom"), IllegalStateException("boom").toRemoteError())
    }

    @Test
    fun remoteCallWrapsValueAndExceptions() = runTest {
        assertEquals(RemoteResult.Success(42), remoteCall { 42 })
        assertEquals(
            RemoteResult.Failure(RemoteError.NoNetwork),
            remoteCall<Int> { throw IOException("offline") }
        )
    }

    @Test
    fun failWithReturnsItsErrorUnchanged() = runTest {
        assertEquals(
            RemoteResult.Failure(RemoteError.RecipeUnavailable),
            remoteCall<Int> { failWith(RemoteError.RecipeUnavailable) }
        )
    }

    @Test(expected = CancellationException::class)
    fun remoteCallDoesNotSwallowCancellation() = runTest {
        remoteCall<Int> { throw CancellationException("cancelled") }
    }
}
