package com.university.proiect.mobile.computing.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.university.proiect.mobile.computing.data.local.entity.ReviewEntity
import kotlinx.coroutines.flow.Flow

/**
 * Cached reviews (#62). The server is the source of truth: the repository writes here only
 * what it read from Supabase or what Supabase just accepted.
 */
@Dao
abstract class ReviewDao {

    /** Reviews of one recipe, newest first (same order as the server, #63). */
    @Query("SELECT * FROM reviews WHERE recipe_id = :recipeId ORDER BY created_at DESC, id")
    abstract fun observeForRecipe(recipeId: String): Flow<List<ReviewEntity>>

    /**
     * Replaces the cached list of [recipeId] with [reviews] in one transaction, so a screen
     * never sees a half-written list. Reviews deleted on the server disappear here too.
     */
    @Transaction
    open suspend fun replaceForRecipe(recipeId: String, reviews: List<ReviewEntity>) {
        require(reviews.all { it.recipeId == recipeId }) { "All reviews must belong to $recipeId" }
        deleteForRecipe(recipeId)
        upsertAll(reviews)
    }

    /** Adds or updates one review (after a submit or an edit accepted by the server). */
    @Upsert
    abstract suspend fun upsert(review: ReviewEntity)

    @Upsert
    abstract suspend fun upsertAll(reviews: List<ReviewEntity>)

    @Query("DELETE FROM reviews WHERE id = :id")
    abstract suspend fun deleteById(id: String)

    @Query("DELETE FROM reviews WHERE recipe_id = :recipeId")
    abstract suspend fun deleteForRecipe(recipeId: String)
}
