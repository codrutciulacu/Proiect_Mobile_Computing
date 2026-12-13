package com.university.proiect.mobile.computing.data.remote

import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import kotlinx.coroutines.CancellationException
import java.io.IOException

/** Runs a Supabase call and turns any exception into a [RemoteResult.Failure]. */
suspend fun <T> remoteCall(block: suspend () -> T): RemoteResult<T> =
    try {
        RemoteResult.Success(block())
    } catch (e: CancellationException) {
        throw e // a cancelled coroutine must stay cancelled
    } catch (e: Exception) {
        RemoteResult.Failure(e.toRemoteError())
    }

/**
 * Thrown inside a remote call when a data source finds a rule-based failure itself
 * (e.g. the recipe is deleted); [remoteCall] returns its [error] unchanged.
 */
class RemoteErrorException(val error: RemoteError) : Exception(error.toString())

/** Stops the current remote call with [error]. */
fun failWith(error: RemoteError): Nothing = throw RemoteErrorException(error)

fun Throwable.toRemoteError(): RemoteError = when (this) {
    is RemoteErrorException -> error
    is PostgrestRestException -> remoteErrorFor(statusCode, code)
    is RestException -> remoteErrorFor(statusCode, postgresCode = null)
    is IOException -> RemoteError.NoNetwork // supabase-kt's HttpRequestException is an IOException
    else -> RemoteError.Unknown(message)
}

/**
 * Pure function so it can be unit-tested without a server.
 * Postgres codes: 42501 = RLS refused, 23503 = foreign key missing, 23505 = unique value taken,
 * 23514 = check constraint failed.
 */
fun remoteErrorFor(statusCode: Int, postgresCode: String?): RemoteError = when {
    postgresCode == "42501" -> RemoteError.Forbidden
    postgresCode == "23503" -> RemoteError.MissingReference
    postgresCode == "23505" -> RemoteError.Conflict
    postgresCode == "23514" -> RemoteError.InvalidData
    statusCode == 401 -> RemoteError.NotSignedIn
    statusCode == 403 -> RemoteError.Forbidden
    statusCode >= 500 -> RemoteError.Server(statusCode)
    else -> RemoteError.Unknown("HTTP $statusCode")
}
