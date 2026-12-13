package com.university.proiect.mobile.computing.data.remote

/**
 * Review operations on the remote tier (#63). Reviews are online-only: they are written
 * straight to Supabase (no pending queue), and the cache (#62) keeps the last list it read.
 * Implementations never throw: every call returns a [RemoteResult].
 *
 * Rules (docs/backend-contract.md, "reviews"): a user can review a public, not deleted recipe of
 * someone else, once; only the author can edit (rating and comment) or delete their review.
 */
interface ReviewRemoteDataSource {

    /**
     * All reviews of a recipe, newest first, each with its author's display name.
     * Fails with [RemoteError.RecipeUnavailable] when the recipe is missing, deleted or not
     * visible to the user.
     */
    suspend fun fetchReviews(recipeId: String): RemoteResult<List<RemoteReview>>

    /**
     * Adds a review with the id made on the phone ([id], a UUID). Sending the same id again
     * (a retry after a timeout) returns the saved review instead of a second one.
     * Fails with [RemoteError.RecipeUnavailable], [RemoteError.Forbidden] (own recipe),
     * [RemoteError.Conflict] (already reviewed) or [RemoteError.InvalidData].
     */
    suspend fun submitReview(id: String, recipeId: String, rating: Int, comment: String): RemoteResult<RemoteReview>

    /**
     * Changes the rating and comment of the user's own review.
     * Fails with [RemoteError.ReviewNotFound], [RemoteError.Forbidden] (not the author),
     * [RemoteError.RecipeUnavailable] or [RemoteError.InvalidData].
     */
    suspend fun updateReview(id: String, rating: Int, comment: String): RemoteResult<RemoteReview>

    /**
     * Deletes the user's own review for good. Deleting a review that is already gone succeeds,
     * so a retry is safe. Fails with [RemoteError.Forbidden] when the review is someone else's.
     */
    suspend fun deleteReview(id: String): RemoteResult<Unit>
}
