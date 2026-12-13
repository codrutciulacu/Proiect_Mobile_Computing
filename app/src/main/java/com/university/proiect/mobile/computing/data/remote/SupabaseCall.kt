package com.university.proiect.mobile.computing.data.remote

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Runs [block] for the signed-in user on [dispatcher], so network work never runs on the
 * main thread, and returns a typed result. Without a session nothing is sent (NotSignedIn).
 */
internal suspend fun <T> SupabaseClient.callAsUser(
    dispatcher: CoroutineDispatcher,
    block: suspend (userId: String) -> T
): RemoteResult<T> = withContext(dispatcher) {
    auth.awaitInitialization() // loads the saved session from the device
    val userId = auth.currentUserOrNull()?.id
        ?: return@withContext RemoteResult.Failure(RemoteError.NotSignedIn)
    remoteCall { block(userId) }
}
