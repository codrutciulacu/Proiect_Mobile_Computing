package com.university.proiect.mobile.computing.data.repository

import com.university.proiect.mobile.computing.data.remote.RemoteResult
import com.university.proiect.mobile.computing.data.remote.RemoteReview
import kotlinx.coroutines.flow.Flow

/**
 * Reviews for the recipe screen (#62, #64): read from the local cache, refreshed from
 * Supabase (#63). Writing a review needs internet; the cache follows what the server accepted.
 * Errors are the ones of ReviewRemoteDataSource.
 */
interface ReviewRepository {

    /** Cached reviews of a recipe, newest first; emits again after every change. Works offline. */
    fun observeReviews(recipeId: String): Flow<List<RemoteReview>>

    /**
     * Downloads the reviews of [recipeId] and replaces the cached list.
     * On a failure the cache is kept (e.g. offline), except for RemoteError.RecipeUnavailable:
     * the recipe is deleted or private now, so its cached reviews are dropped.
     */
    suspend fun refresh(recipeId: String): RemoteResult<Unit>

    /** Sends a new review; on success it is added to the cache. */
    suspend fun submitReview(recipeId: String, rating: Int, comment: String): RemoteResult<RemoteReview>

    /** Edits the user's own review; on success the cache gets the new text. */
    suspend fun updateReview(id: String, rating: Int, comment: String): RemoteResult<RemoteReview>

    /** Deletes the user's own review; on success it is removed from the cache. */
    suspend fun deleteReview(id: String): RemoteResult<Unit>
}
