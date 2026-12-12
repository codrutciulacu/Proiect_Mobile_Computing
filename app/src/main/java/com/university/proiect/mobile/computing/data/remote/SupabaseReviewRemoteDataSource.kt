package com.university.proiect.mobile.computing.data.remote

import com.university.proiect.mobile.computing.data.remote.dto.NewReviewDto
import com.university.proiect.mobile.computing.data.remote.dto.RecipeAccessDto
import com.university.proiect.mobile.computing.data.remote.dto.ReviewDto
import com.university.proiect.mobile.computing.data.remote.mapper.toRemoteReview
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * [ReviewRemoteDataSource] on the Supabase table `reviews` (#63).
 *
 * The recipe is checked first, so the caller gets a clear error (deleted recipe, own recipe)
 * instead of a generic "refused by RLS". The server rules (0004_reviews.sql) still decide:
 * this check only picks the error type.
 */
class SupabaseReviewRemoteDataSource(
    private val client: SupabaseClient,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ReviewRemoteDataSource {

    override suspend fun fetchReviews(recipeId: String): RemoteResult<List<RemoteReview>> =
        client.callAsUser(ioDispatcher) { userId ->
            val recipe = findRecipe(recipeId)
            if (recipe == null || recipe.isDeleted) failWith(RemoteError.RecipeUnavailable)

            client.from(REVIEWS).select(REVIEW_WITH_AUTHOR) {
                filter { eq("recipe_id", recipeId) }
                order("created_at", Order.DESCENDING)
            }.decodeList<ReviewDto>().map { it.toRemoteReview(userId) }
        }

    override suspend fun submitReview(
        id: String,
        recipeId: String,
        rating: Int,
        comment: String
    ): RemoteResult<RemoteReview> =
        client.callAsUser(ioDispatcher) { userId ->
            val text = checkedComment(rating, comment)
            val recipe = findRecipe(recipeId)
            when {
                recipe == null || recipe.isDeleted -> failWith(RemoteError.RecipeUnavailable)
                recipe.ownerId == userId -> failWith(RemoteError.Forbidden) // no reviews of own recipes
                !recipe.isPublic -> failWith(RemoteError.RecipeUnavailable)
            }

            try {
                client.from(REVIEWS).insert(NewReviewDto(id, recipeId, rating, text)) {
                    select(REVIEW_WITH_AUTHOR)
                }.decodeSingle<ReviewDto>().toRemoteReview(userId)
            } catch (e: RestException) {
                if (e.toRemoteError() != RemoteError.Conflict) throw e
                // Same id already saved by us: an earlier try that timed out after saving.
                val saved = findReview(id)
                if (saved != null && saved.authorId == userId) saved.toRemoteReview(userId)
                else failWith(RemoteError.Conflict) // already reviewed this recipe
            }
        }

    override suspend fun updateReview(id: String, rating: Int, comment: String): RemoteResult<RemoteReview> =
        client.callAsUser(ioDispatcher) { userId ->
            val text = checkedComment(rating, comment)
            val existing = findReview(id) ?: failWith(RemoteError.ReviewNotFound)
            if (existing.authorId != userId) failWith(RemoteError.Forbidden)
            val recipe = findRecipe(existing.recipeId)
            if (recipe == null || recipe.isDeleted || !recipe.isPublic) failWith(RemoteError.RecipeUnavailable)

            client.from(REVIEWS).update({
                set("rating", rating)
                set("comment", text)
            }) {
                select(REVIEW_WITH_AUTHOR)
                filter { eq("id", id) }
            }.decodeList<ReviewDto>().firstOrNull()?.toRemoteReview(userId)
                ?: failWith(RemoteError.ReviewNotFound) // deleted in the meantime
        }

    override suspend fun deleteReview(id: String): RemoteResult<Unit> =
        client.callAsUser(ioDispatcher) {
            val deleted = client.from(REVIEWS).delete {
                select()
                filter { eq("id", id) }
            }.decodeList<ReviewDto>()
            // Nothing deleted: either it is already gone (fine) or it is someone else's.
            if (deleted.isEmpty() && findReview(id) != null) failWith(RemoteError.Forbidden)
        }

    /** Same rules as the table checks, so a bad value fails before any request. */
    private fun checkedComment(rating: Int, comment: String): String {
        val text = comment.trim()
        if (rating !in 1..5 || text.isEmpty() || text.length > MAX_COMMENT_LENGTH) {
            failWith(RemoteError.InvalidData)
        }
        return text
    }

    /** The recipe if the user can see it (own or public), deleted ones included. */
    private suspend fun findRecipe(id: String): RecipeAccessDto? =
        client.from(RECIPES).select(RECIPE_ACCESS) { filter { eq("id", id) } }
            .decodeSingleOrNull<RecipeAccessDto>()

    private suspend fun findReview(id: String): ReviewDto? =
        client.from(REVIEWS).select(REVIEW_WITH_AUTHOR) { filter { eq("id", id) } }
            .decodeSingleOrNull<ReviewDto>()

    private companion object {
        const val REVIEWS = "reviews"
        const val RECIPES = "recipes"
        const val MAX_COMMENT_LENGTH = 1000
        val REVIEW_WITH_AUTHOR = Columns.raw("*, author:profiles(display_name)")
        val RECIPE_ACCESS = Columns.list("id", "owner_id", "is_public", "is_deleted")
    }
}
