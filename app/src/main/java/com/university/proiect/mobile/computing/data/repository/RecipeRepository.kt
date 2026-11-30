package com.university.proiect.mobile.computing.data.repository

import com.university.proiect.mobile.computing.model.Recipe
import kotlinx.coroutines.flow.Flow

/**
 * The single entry point for recipe data used by ViewModels.
 *
 * Offline-first contract:
 * - Every read is a [Flow] backed by the local database. It emits the current data right
 *   away and again after every change, with or without network.
 * - Every write goes to the local database first and is marked for sync; uploading is
 *   the sync worker's job, never the caller's.
 * - All functions are main-safe: callers can use them from the main thread.
 */
interface RecipeRepository {

    /** All recipes, sorted by title. Deleted recipes are not included. */
    fun observeRecipes(): Flow<List<Recipe>>

    /** One recipe, or null if it does not exist or was deleted. */
    fun observeRecipe(id: String): Flow<Recipe?>

    /** A new unique id for a recipe created on this device. */
    fun newRecipeId(): String

    /**
     * Creates the recipe, or updates it if a recipe with the same id exists.
     * The ingredient list is replaced as a whole.
     */
    suspend fun saveRecipe(recipe: Recipe)

    /** Removes the recipe from every read. The deletion is kept until it is synced. */
    suspend fun deleteRecipe(id: String)
}
