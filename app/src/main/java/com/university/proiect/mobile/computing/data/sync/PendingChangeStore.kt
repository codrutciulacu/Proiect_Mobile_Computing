package com.university.proiect.mobile.computing.data.sync

import com.university.proiect.mobile.computing.model.PlannedMeal
import com.university.proiect.mobile.computing.model.Recipe
import kotlinx.coroutines.flow.Flow

/** A recipe change waiting for upload. [recipe] is null for a deletion. */
data class PendingRecipe(
    val id: String,
    val version: Long,
    val recipe: Recipe?
) {
    val isDeletion: Boolean get() = recipe == null
}

/** A planned-meal change waiting for upload. [meal] is null for a deletion. */
data class PendingMeal(
    val id: String,
    val version: Long,
    val meal: PlannedMeal?
) {
    val isDeletion: Boolean get() = meal == null
}

/**
 * A favorite mark (true) or unmark (false) waiting for upload (#59). [version] is the
 * favorite's own version, not the recipe's.
 */
data class PendingFavorite(
    val recipeId: String,
    val isFavorite: Boolean,
    val version: Long
)

/**
 * What the sync worker (#26, #27) needs from the local database: which changes are not
 * uploaded yet, and a way to record a successful upload.
 *
 * Typical upload run:
 * ```
 * for (change in store.pendingRecipes()) {
 *     if (change.isDeletion) remote.deleteRecipe(change.id) else remote.upsertRecipe(change.recipe!!)
 *     store.markRecipeSynced(change.id, change.version)
 * }
 * ```
 * If the user edits a recipe while it is being uploaded, its version changes and
 * [markRecipeSynced] returns false: the row stays pending and the next run uploads the
 * newer version. Pending changes are stored in the database, so they survive process death.
 */
interface PendingChangeStore {

    /** Recipes created, edited or deleted locally and not uploaded yet, oldest first. */
    suspend fun pendingRecipes(): List<PendingRecipe>

    /** Planned meals added, changed or removed locally and not uploaded yet, oldest first. */
    suspend fun pendingMeals(): List<PendingMeal>

    /** Favorites marked or unmarked locally and not uploaded yet, oldest first (#59). */
    suspend fun pendingFavorites(): List<PendingFavorite>

    /** @return false if the recipe changed after [version] was read (it stays pending). */
    suspend fun markRecipeSynced(id: String, version: Long): Boolean

    /** @return false if the meal changed after [version] was read (it stays pending). */
    suspend fun markMealSynced(id: String, version: Long): Boolean

    /** @return false if the favorite changed after [version] was read (it stays pending). */
    suspend fun markFavoriteSynced(recipeId: String, version: Long): Boolean

    /** Number of changes waiting for upload, e.g. for a "3 changes not synced" label (#56). */
    fun observePendingCount(): Flow<Int>
}
