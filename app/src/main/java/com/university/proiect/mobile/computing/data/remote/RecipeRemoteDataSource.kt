package com.university.proiect.mobile.computing.data.remote

import com.university.proiect.mobile.computing.model.Recipe

/**
 * Recipe operations on the remote tier (#22). Implementations never throw: every call
 * returns a [RemoteResult], so the repository and the sync worker (#25, #26) can retry or report.
 */
interface RecipeRemoteDataSource {

    /**
     * The signed-in user's recipes changed after [sinceMillis], deleted ones included,
     * oldest change first. Pass 0 to download everything (new phone, #25).
     */
    suspend fun fetchRecipesChangedSince(sinceMillis: Long): RemoteResult<List<RemoteRecipe>>

    /** One recipe (own or public), or null if it is not on the server. */
    suspend fun fetchRecipe(id: String): RemoteResult<RemoteRecipe?>

    /** Uploads [recipe] with version [updatedAt] and replaces its ingredient list. */
    suspend fun upsertRecipe(recipe: Recipe, updatedAt: Long): RemoteResult<UploadOutcome>

    /** Soft-deletes the recipe on the server (is_deleted = true) with version [updatedAt]. */
    suspend fun deleteRecipe(id: String, updatedAt: Long): RemoteResult<UploadOutcome>
}
