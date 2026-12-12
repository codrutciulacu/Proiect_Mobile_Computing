package com.university.proiect.mobile.computing.data.auth

import com.university.proiect.mobile.computing.data.remote.RecipeRemoteDataSource
import com.university.proiect.mobile.computing.data.remote.RemoteResult

/**
 * Downloads the user's data from the server into Room (#25, Local Persistence).
 * Until #25 is done, the app uses a placeholder that only logs.
 */
fun interface RemoteRefresh {
    suspend fun refreshFromRemote()
}

/** Remembers which account the data in Room belongs to. */
interface LastUserStore {
    fun get(): String?
    fun set(userId: String)
}

/**
 * Runs after every sign-in (#78) and decides how this phone gets its first data:
 * - another account than last time → clear Room first, so its data is neither shown nor
 *   uploaded as this user's (e.g. the session was revoked and someone else signed in);
 * - Room already has recipes → nothing to do (same user, app restarted);
 * - the server has no recipes of this user → new account: insert the starter recipes;
 * - the server has recipes → known account on a new phone: download them instead of seeding,
 *   so the starter recipes are not added a second time;
 * - the server cannot be reached → do nothing now, try again at the next start.
 *
 * Deleted recipes count too (the server keeps them with is_deleted = true), so a user who
 * deleted every recipe does not get the starters back.
 */
class AccountDataSetup(
    private val lastUser: LastUserStore,
    private val clearLocalData: suspend () -> Unit,
    private val hasLocalRecipes: suspend () -> Boolean,
    private val recipeRemote: RecipeRemoteDataSource,
    private val seedStarterRecipes: suspend () -> Unit,
    private val remoteRefresh: RemoteRefresh
) {
    enum class Outcome { ALREADY_HAS_DATA, SEEDED_NEW_ACCOUNT, DOWNLOADED, TRY_LATER }

    /** [userId] is null when the app started offline with an expired session (same user). */
    suspend fun run(userId: String?): Outcome {
        if (userId != null) {
            val previous = lastUser.get()
            if (previous != null && previous != userId) clearLocalData()
            // Saved after clearing: if the app dies in between, the next start clears again.
            lastUser.set(userId)
        }
        if (hasLocalRecipes()) return Outcome.ALREADY_HAS_DATA
        return when (val onServer = recipeRemote.fetchRecipesChangedSince(0)) {
            is RemoteResult.Failure -> Outcome.TRY_LATER
            is RemoteResult.Success ->
                if (onServer.value.isEmpty()) {
                    seedStarterRecipes()
                    Outcome.SEEDED_NEW_ACCOUNT
                } else {
                    remoteRefresh.refreshFromRemote()
                    Outcome.DOWNLOADED
                }
        }
    }
}
