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

    /**
     * Recipes matching [filter]: title or ingredient name contains the query (ignoring case)
     * and, if set, the category matches. Sorted by title. Works fully offline.
     */
    fun searchRecipes(filter: RecipeFilter): Flow<List<Recipe>>

    /**
     * Like [searchRecipes], but follows a changing filter: emits new results when the
     * filter changes (e.g. the user types) and when the recipes change.
     * A ViewModel can pass its `MutableStateFlow<RecipeFilter>` here.
     */
    fun observeSearch(filters: Flow<RecipeFilter>): Flow<List<Recipe>>

    /** Categories that have at least one recipe, sorted, for the filter chips. */
    fun observeCategories(): Flow<List<String>>

    /** Favorite recipes, sorted by title. Deleted recipes are not included. */
    fun observeFavorites(): Flow<List<Recipe>>

    /** A new unique id for a recipe created on this device. */
    fun newRecipeId(): String

    /**
     * Creates the recipe, or updates it if a recipe with the same id exists.
     * The ingredient list is replaced as a whole.
     */
    suspend fun saveRecipe(recipe: Recipe)

    /**
     * Marks or unmarks a recipe as favorite. Safe to call twice with the same value.
     *
     * @return false if the recipe does not exist or was deleted.
     */
    suspend fun setFavorite(id: String, isFavorite: Boolean): Boolean

    /** Removes the recipe from every read. The deletion is kept until it is synced. */
    suspend fun deleteRecipe(id: String)
}
