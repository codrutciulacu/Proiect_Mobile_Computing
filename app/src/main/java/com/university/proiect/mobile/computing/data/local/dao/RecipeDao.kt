package com.university.proiect.mobile.computing.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.university.proiect.mobile.computing.data.local.entity.IngredientEntity
import com.university.proiect.mobile.computing.data.local.entity.RecipeEntity
import com.university.proiect.mobile.computing.data.local.entity.RecipeWithIngredients
import kotlinx.coroutines.flow.Flow

/**
 * Recipe and ingredient queries.
 *
 * Reads return [Flow]: Room re-runs the query and emits a new list every time the
 * `recipes` or `ingredients` tables change, so the UI updates by itself after an edit.
 * Writes are `suspend`, so Room runs them off the main thread.
 *
 * Soft-deleted recipes (`is_deleted = 1`) are hidden from every read used by the UI.
 */
@Dao
abstract class RecipeDao {

    // ---------- Reads ----------

    @Transaction
    @Query("SELECT * FROM recipes WHERE is_deleted = 0 ORDER BY title COLLATE NOCASE")
    abstract fun observeAll(): Flow<List<RecipeWithIngredients>>

    /** Emits null when the recipe does not exist or was deleted. */
    @Transaction
    @Query("SELECT * FROM recipes WHERE id = :id AND is_deleted = 0")
    abstract fun observeById(id: String): Flow<RecipeWithIngredients?>

    /**
     * Recipes whose title OR any ingredient name contains [pattern], optionally limited to
     * one [category]. Case-insensitive.
     *
     * @param pattern a LIKE pattern, e.g. "%pasta%", with `%`, `_` and `\` in the user's
     *   text escaped by a backslash. Use "%" to match everything. The repository builds it.
     * @param category exact category, or null for all categories.
     */
    @Transaction
    @Query(
        """
        SELECT * FROM recipes
        WHERE is_deleted = 0
          AND (:category IS NULL OR category = :category)
          AND (
            title LIKE :pattern ESCAPE '\'
            OR id IN (SELECT recipe_id FROM ingredients WHERE name LIKE :pattern ESCAPE '\')
          )
        ORDER BY title COLLATE NOCASE
        """
    )
    abstract fun search(pattern: String, category: String?): Flow<List<RecipeWithIngredients>>

    /** Categories that have at least one recipe, for the filter chips. */
    @Query("SELECT DISTINCT category FROM recipes WHERE is_deleted = 0 ORDER BY category COLLATE NOCASE")
    abstract fun observeCategories(): Flow<List<String>>

    /** Favorite recipes, sorted by title. Deleted recipes drop out automatically. */
    @Transaction
    @Query(
        """
        SELECT * FROM recipes
        WHERE is_deleted = 0 AND is_favorite = 1
        ORDER BY title COLLATE NOCASE
        """
    )
    abstract fun observeFavorites(): Flow<List<RecipeWithIngredients>>

    /** One-shot read, for code that needs the current value (e.g. sync, seeding). */
    @Transaction
    @Query("SELECT * FROM recipes WHERE id = :id")
    abstract suspend fun getById(id: String): RecipeWithIngredients?

    @Query("SELECT COUNT(*) FROM recipes")
    abstract suspend fun count(): Int

    // ---------- Writes ----------

    /**
     * Insert or update a recipe row.
     *
     * We use @Upsert and not @Insert(onConflict = REPLACE): REPLACE deletes the old row
     * first, which would CASCADE-delete its ingredients and planned meals.
     */
    @Upsert
    abstract suspend fun upsertRecipe(recipe: RecipeEntity)

    @Insert
    abstract suspend fun insertIngredients(ingredients: List<IngredientEntity>)

    @Query("DELETE FROM ingredients WHERE recipe_id = :recipeId")
    abstract suspend fun deleteIngredientsFor(recipeId: String)

    /**
     * Saves a recipe and replaces its ingredient list in one transaction, so a reader
     * never sees the recipe with half of its ingredients.
     */
    @Transaction
    open suspend fun upsertWithIngredients(
        recipe: RecipeEntity,
        ingredients: List<IngredientEntity>
    ) {
        upsertRecipe(recipe)
        deleteIngredientsFor(recipe.id)
        insertIngredients(ingredients.map { it.copy(id = 0, recipeId = recipe.id) })
    }

    /**
     * Inserts [recipes] only if the recipes table has no rows at all (soft-deleted rows
     * count too, so recipes the user deleted are not brought back).
     *
     * The check and the inserts run in one transaction, so two concurrent calls cannot
     * both see an empty table and seed twice.
     *
     * @return true if the recipes were inserted.
     */
    @Transaction
    open suspend fun insertAllIfEmpty(recipes: List<RecipeWithIngredients>): Boolean {
        if (count() > 0) return false
        recipes.forEach { upsertWithIngredients(it.recipe, it.ingredients) }
        return true
    }

    /**
     * Marks or unmarks a recipe as favorite. Only touches the favorite flag, so it cannot
     * overwrite a concurrent edit of the title or ingredients.
     *
     * Marked pending so favorites can be synced later (#59).
     *
     * @return number of rows changed: 0 when the recipe does not exist or was deleted.
     */
    @Query(
        """
        UPDATE recipes
        SET is_favorite = :isFavorite, pending_sync = 1, updated_at = :updatedAt
        WHERE id = :id AND is_deleted = 0
        """
    )
    abstract suspend fun setFavorite(id: String, isFavorite: Boolean, updatedAt: Long): Int

    /** Soft delete: hides the recipe but keeps the row until the deletion is synced (#24). */
    @Query(
        """
        UPDATE recipes
        SET is_deleted = 1, pending_sync = 1, updated_at = :updatedAt
        WHERE id = :id
        """
    )
    abstract suspend fun markDeleted(id: String, updatedAt: Long)

    /** Hard delete: removes the row; ingredients and planned meals go with it (CASCADE). */
    @Query("DELETE FROM recipes WHERE id = :id")
    abstract suspend fun deleteById(id: String)
}
