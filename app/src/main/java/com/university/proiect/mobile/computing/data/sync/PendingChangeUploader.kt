package com.university.proiect.mobile.computing.data.sync

import com.university.proiect.mobile.computing.data.remote.FavoriteRemoteDataSource
import com.university.proiect.mobile.computing.data.remote.MealPlanRemoteDataSource
import com.university.proiect.mobile.computing.data.remote.RecipeRemoteDataSource
import com.university.proiect.mobile.computing.data.remote.RemoteError
import com.university.proiect.mobile.computing.data.remote.RemoteResult
import com.university.proiect.mobile.computing.data.remote.UploadOutcome

/** How an upload run ended; the sync worker (#27) maps it to success, retry or failure. */
enum class UploadRunOutcome {
    /** Everything was uploaded, or the server copy was kept after a conflict. */
    SUCCESS,

    /** Something failed for a reason that can pass (no network, server error): try again later. */
    RETRY,

    /** Something failed and trying again will not help (e.g. refused by RLS). */
    FAILURE
}

/** What one upload run did, for the worker (#27) and for logs. */
data class UploadReport(
    val uploaded: Int = 0,
    /** Conflicts the server won: its copy is now in Room. */
    val serverWon: Int = 0,
    /** Rows edited again while they were uploaded: still pending, sent on the next run. */
    val changedDuringUpload: Int = 0,
    val retryLater: Int = 0,
    val failed: Int = 0,
    /** Set when the run stopped early because no other change could succeed either. */
    val stoppedBy: RemoteError? = null
) {
    val outcome: UploadRunOutcome
        get() = when {
            retryLater > 0 -> UploadRunOutcome.RETRY
            failed > 0 -> UploadRunOutcome.FAILURE
            else -> UploadRunOutcome.SUCCESS
        }
}

/**
 * Uploads the local changes waiting in [store] (#26).
 *
 * Recipes go first, then planned meals and favorites (#59), because a meal or a favorite on
 * the server must point to a recipe that is already there. For every change:
 * - saved on the server: marked as synced (if it was edited again meanwhile, it stays pending);
 * - the server has a newer version: last write wins ([resolveConflict]), so the server copy
 *   is written into Room through [serverCopies];
 * - a retryable error (no network, server error): the change stays pending for the next run;
 * - any other error: the change stays pending, is counted as failed, and does not block
 *   the other changes.
 * With no network, no session or no configuration the run stops at once, because every
 * other request would fail the same way.
 */
class PendingChangeUploader(
    private val store: PendingChangeStore,
    private val recipes: RecipeRemoteDataSource,
    private val meals: MealPlanRemoteDataSource,
    private val favorites: FavoriteRemoteDataSource,
    private val serverCopies: ServerCopyWriter
) {

    suspend fun uploadAll(): UploadReport {
        var report = UploadReport()
        val recipesThatFailed = mutableSetOf<String>()

        for (change in store.pendingRecipes()) {
            val step = uploadRecipe(change)
            report = report.with(step)
            if (step is Step.Failed) {
                if (!step.retryable) recipesThatFailed += change.id
                if (step.error.stopsTheRun()) return report.copy(stoppedBy = step.error)
            }
        }

        for (change in store.pendingMeals()) {
            var step = uploadMeal(change)
            // The meal's recipe was refused for good in this run, so the meal cannot be
            // uploaded either: do not retry it forever.
            if (step is Step.Failed && step.error == RemoteError.MissingReference &&
                change.meal?.recipeId in recipesThatFailed
            ) {
                step = Step.Failed(step.error, retryable = false)
            }
            report = report.with(step)
            if (step is Step.Failed && step.error.stopsTheRun()) return report.copy(stoppedBy = step.error)
        }

        for (change in store.pendingFavorites()) {
            var step = uploadFavorite(change)
            // Same rule as for meals: the recipe was refused for good, so this cannot succeed.
            if (step is Step.Failed && step.error == RemoteError.MissingReference &&
                change.recipeId in recipesThatFailed
            ) {
                step = Step.Failed(step.error, retryable = false)
            }
            report = report.with(step)
            if (step is Step.Failed && step.error.stopsTheRun()) return report.copy(stoppedBy = step.error)
        }
        return report
    }

    // ---------- Recipes ----------

    private suspend fun uploadRecipe(change: PendingRecipe): Step {
        val result = if (change.isDeletion) {
            recipes.deleteRecipe(change.id, change.version)
        } else {
            recipes.upsertRecipe(change.recipe!!, change.version)
        }
        return when (result) {
            is RemoteResult.Failure -> Step.Failed(result.error)
            is RemoteResult.Success -> when (result.value) {
                UploadOutcome.SAVED, UploadOutcome.NOT_ON_SERVER ->
                    if (store.markRecipeSynced(change.id, change.version)) Step.Uploaded else Step.ChangedDuringUpload
                UploadOutcome.SERVER_IS_NEWER -> keepServerRecipe(change)
            }
        }
    }

    private suspend fun keepServerRecipe(change: PendingRecipe): Step =
        when (val fetched = recipes.fetchRecipe(change.id)) {
            is RemoteResult.Failure -> Step.Failed(fetched.error)
            is RemoteResult.Success -> {
                val server = fetched.value
                    ?: return Step.Failed(RemoteError.Unknown("Server copy of recipe ${change.id} not found"))
                when (resolveConflict(localUpdatedAt = change.version, remoteUpdatedAt = server.updatedAt)) {
                    // The server refused our version but has an older one: something changed
                    // in between, so try the whole upload again later.
                    ConflictWinner.LOCAL -> Step.Failed(RemoteError.Unknown("Recipe ${change.id} changed on the server during upload"), retryable = true)
                    ConflictWinner.REMOTE ->
                        if (serverCopies.applyRecipe(server, change.version)) Step.ServerWon else Step.ChangedDuringUpload
                }
            }
        }

    // ---------- Planned meals ----------

    private suspend fun uploadMeal(change: PendingMeal): Step {
        val result = if (change.isDeletion) {
            meals.deleteMeal(change.id, change.version)
        } else {
            meals.upsertMeal(change.meal!!, change.version)
        }
        return when (result) {
            is RemoteResult.Failure -> Step.Failed(result.error)
            is RemoteResult.Success -> when (result.value) {
                UploadOutcome.SAVED, UploadOutcome.NOT_ON_SERVER ->
                    if (store.markMealSynced(change.id, change.version)) Step.Uploaded else Step.ChangedDuringUpload
                UploadOutcome.SERVER_IS_NEWER -> keepServerMeal(change)
            }
        }
    }

    private suspend fun keepServerMeal(change: PendingMeal): Step =
        when (val fetched = meals.fetchMeal(change.id)) {
            is RemoteResult.Failure -> Step.Failed(fetched.error)
            is RemoteResult.Success -> {
                val server = fetched.value
                    ?: return Step.Failed(RemoteError.Unknown("Server copy of meal ${change.id} not found"))
                when (resolveConflict(localUpdatedAt = change.version, remoteUpdatedAt = server.updatedAt)) {
                    ConflictWinner.LOCAL -> Step.Failed(RemoteError.Unknown("Meal ${change.id} changed on the server during upload"), retryable = true)
                    ConflictWinner.REMOTE ->
                        // false: edited again locally, or its recipe is not in Room yet (#25)
                        if (serverCopies.applyMeal(server, change.version)) Step.ServerWon else Step.ChangedDuringUpload
                }
            }
        }

    // ---------- Favorites (#59) ----------

    private suspend fun uploadFavorite(change: PendingFavorite): Step =
        when (val result = favorites.upsertFavorite(change.recipeId, change.isFavorite, change.version)) {
            is RemoteResult.Failure -> Step.Failed(result.error)
            is RemoteResult.Success -> when (result.value) {
                UploadOutcome.SAVED, UploadOutcome.NOT_ON_SERVER ->
                    if (store.markFavoriteSynced(change.recipeId, change.version)) Step.Uploaded else Step.ChangedDuringUpload
                UploadOutcome.SERVER_IS_NEWER -> keepServerFavorite(change)
            }
        }

    private suspend fun keepServerFavorite(change: PendingFavorite): Step =
        when (val fetched = favorites.fetchFavorite(change.recipeId)) {
            is RemoteResult.Failure -> Step.Failed(fetched.error)
            is RemoteResult.Success -> {
                val server = fetched.value
                    ?: return Step.Failed(RemoteError.Unknown("Server favorite of recipe ${change.recipeId} not found"))
                when (resolveConflict(localUpdatedAt = change.version, remoteUpdatedAt = server.updatedAt)) {
                    ConflictWinner.LOCAL -> Step.Failed(RemoteError.Unknown("Favorite ${change.recipeId} changed on the server during upload"), retryable = true)
                    ConflictWinner.REMOTE ->
                        if (serverCopies.applyFavorite(server, change.version)) Step.ServerWon else Step.ChangedDuringUpload
                }
            }
        }

    // ---------- Bookkeeping ----------

    /** Result of uploading one change. */
    private sealed interface Step {
        data object Uploaded : Step
        data object ServerWon : Step
        data object ChangedDuringUpload : Step
        data class Failed(val error: RemoteError, val retryable: Boolean = error.isRetryable) : Step
    }

    private fun UploadReport.with(step: Step): UploadReport = when (step) {
        Step.Uploaded -> copy(uploaded = uploaded + 1)
        Step.ServerWon -> copy(serverWon = serverWon + 1)
        Step.ChangedDuringUpload -> copy(changedDuringUpload = changedDuringUpload + 1)
        is Step.Failed -> if (step.retryable) copy(retryLater = retryLater + 1) else copy(failed = failed + 1)
    }

    /** Errors that would hit every other request too, so the run stops. */
    private fun RemoteError.stopsTheRun(): Boolean =
        this == RemoteError.NoNetwork || this == RemoteError.NotSignedIn || this == RemoteError.NotConfigured
}
