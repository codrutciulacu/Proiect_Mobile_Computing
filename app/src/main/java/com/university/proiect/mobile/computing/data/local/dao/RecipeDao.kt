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

    @Query("SELECT updated_at FROM recipes WHERE id = :id")
    protected abstract suspend fun getUpdatedAt(id: String): Long?

    // ---------- Sync bookkeeping (#24) ----------
    //
    // `updated_at` doubles as the row's version. Every local write sets it to
    // MAX(now, previous + 1), so it grows strictly with each edit, even two edits in the
    // same millisecond. The sync worker uploads a row together with its version and, on
    // success, clears pending_sync only if the version is unchanged: an edit made during
    // the upload keeps the row pending for the next run.

    /** Every recipe waiting for upload, including soft-deleted ones (pending deletions). */
    @Transaction
    @Query("SELECT * FROM recipes WHERE pending_sync = 1 ORDER BY updated_at")
    abstract suspend fun getPending(): List<RecipeWithIngredients>

    @Query("SELECT COUNT(*) FROM recipes WHERE pending_sync = 1")
    abstract fun observePendingCount(): Flow<Int>

    @Query(
        """
        UPDATE recipes SET pending_sync = 0
        WHERE id = :id AND updated_at = :version AND pending_sync = 1 AND is_deleted = 0
        """
    )
    protected abstract suspend fun clearPending(id: String, version: Long): Int

    /** Removes a deletion that reached the server; CASCADE removes its ingredients and meals. */
    @Query("DELETE FROM recipes WHERE id = :id AND updated_at = :version AND is_deleted = 1")
    protected abstract suspend fun deleteSyncedTombstone(id: String, version: Long): Int

    /**
     * Records that version [version] of the recipe reached the server.
     *
     * @return false when the row changed since that version (it stays pending) or is gone.
     */
    @Transaction
    open suspend fun markSynced(id: String, version: Long): Boolean =
        clearPending(id, version) > 0 || deleteSyncedTombstone(id, version) > 0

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
     * never sees the recipe with half of its ingredients, and the pending flag is never
     * written without the data it belongs to.
     *
     * [RecipeEntity.updatedAt] is raised to previous + 1 if needed, so the version always grows.
     */
    @Transaction
    open suspend fun upsertWithIngredients(
        recipe: RecipeEntity,
        ingredients: List<IngredientEntity>
    ) {
        val previous = getUpdatedAt(recipe.id)
        val version = if (previous == null) recipe.updatedAt else maxOf(recipe.updatedAt, previous + 1)
        upsertRecipe(recipe.copy(updatedAt = version))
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
        SET is_favorite = :isFavorite, pending_sync = 1,
            updated_at = MAX(:updatedAt, updated_at + 1)
        WHERE id = :id AND is_deleted = 0
        """
    )
    abstract suspend fun setFavorite(id: String, isFavorite: Boolean, updatedAt: Long): Int

    /** Soft delete: hides the recipe but keeps the row until the deletion is synced (#24). */
    @Query(
        """
        UPDATE recipes
        SET is_deleted = 1, pending_sync = 1,
            updated_at = MAX(:updatedAt, updated_at + 1)
        WHERE id = :id
        """
    )
    abstract suspend fun markDeleted(id: String, updatedAt: Long)

    /** Hard delete: removes the row; ingredients and planned meals go with it (CASCADE). */
    @Query("DELETE FROM recipes WHERE id = :id")
    abstract suspend fun deleteById(id: String)

    // ---------- Server copies (#26) ----------

    @Query("SELECT is_favorite FROM recipes WHERE id = :id")
    protected abstract suspend fun getIsFavorite(id: String): Boolean?

    /**
     * Replaces a local recipe with the server copy, after a conflict the server won (#26).
     *
     * Runs only if the local row still has [expectedLocalVersion], the version we tried to
     * upload. If the user edited the recipe in the meantime, nothing changes and false is
     * returned: the newer edit stays pending and the next sync run uploads it.
     *
     * - [serverCopy] null means the recipe is deleted on the server: the local row is removed,
     *   like a synced deletion (its ingredients and planned meals go with it, CASCADE).
     * - The local favorite flag is kept, because favorites are synced on their own (#59).
     * - The server version is stored as it is (not raised), and the row is no longer pending.
     *
     * Can be reused by the refresh from the server (#25).
     */
    @Transaction
    open suspend fun replaceWithServerCopy(
        id: String,
        expectedLocalVersion: Long,
        serverCopy: RecipeEntity?,
        serverIngredients: List<IngredientEntity>
    ): Boolean {
        if (getUpdatedAt(id) != expectedLocalVersion) return false
        if (serverCopy == null) {
            deleteById(id)
            return true
        }
        val keepFavorite = getIsFavorite(id) ?: false
        upsertRecipe(serverCopy.copy(id = id, isFavorite = keepFavorite, pendingSync = false, isDeleted = false))
        deleteIngredientsFor(id)
        insertIngredients(serverIngredients.map { it.copy(id = 0, recipeId = id) })
        return true
    }
}
