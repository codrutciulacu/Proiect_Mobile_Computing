package com.university.proiect.mobile.computing.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.university.proiect.mobile.computing.data.local.entity.FavoriteState
import com.university.proiect.mobile.computing.data.local.entity.IngredientEntity
import com.university.proiect.mobile.computing.data.local.entity.RecipeEntity
import com.university.proiect.mobile.computing.data.local.entity.RecipeWithIngredients
import com.university.proiect.mobile.computing.data.local.entity.RowSyncState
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
     *
     * For a recipe that already exists, the favorite columns are kept as they are: the favorite
     * changes only through [setFavorite], which also records it for sync (#59). Otherwise an
     * edit made with an older copy of the recipe could silently undo a favorite.
     */
    @Transaction
    open suspend fun upsertWithIngredients(
        recipe: RecipeEntity,
        ingredients: List<IngredientEntity>
    ) {
        val previous = getUpdatedAt(recipe.id)
        val version = if (previous == null) recipe.updatedAt else maxOf(recipe.updatedAt, previous + 1)
        val favorite = getFavoriteState(recipe.id)
        upsertRecipe(
            if (favorite == null) recipe.copy(updatedAt = version)
            else recipe.copy(
                updatedAt = version,
                isFavorite = favorite.isFavorite,
                favoriteUpdatedAt = favorite.updatedAt,
                favoritePending = favorite.pending
            )
        )
        deleteIngredientsFor(recipe.id)
        insertIngredients(ingredients.map { it.copy(recipeId = recipe.id) })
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
     * Marks or unmarks a recipe as favorite. Only touches the favorite columns, so it cannot
     * overwrite a concurrent edit of the title or ingredients.
     *
     * The favorite has its own pending flag and version (#59): the recipe itself is not marked
     * pending, so it is not uploaded again, and its updated_at does not change, so a favorite
     * cannot win last-write-wins over an edit of the recipe made on another phone.
     * The version grows like updated_at: MAX(now, previous + 1).
     *
     * @return number of rows changed: 0 when the recipe does not exist or was deleted.
     */
    @Query(
        """
        UPDATE recipes
        SET is_favorite = :isFavorite, favorite_pending = 1,
            favorite_updated_at = MAX(:updatedAt, favorite_updated_at + 1)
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

    @Query("SELECT id, is_favorite, favorite_updated_at, favorite_pending FROM recipes WHERE id = :id")
    protected abstract suspend fun getFavoriteState(id: String): FavoriteState?

    /**
     * Replaces a local recipe with the server copy, after a conflict the server won (#26).
     *
     * Runs only if the local row still has [expectedLocalVersion], the version we tried to
     * upload. If the user edited the recipe in the meantime, nothing changes and false is
     * returned: the newer edit stays pending and the next sync run uploads it.
     *
     * - [serverCopy] null means the recipe is deleted on the server: the local row is removed,
     *   like a synced deletion (its ingredients and planned meals go with it, CASCADE).
     * - The local favorite columns are kept, because favorites are synced on their own (#59).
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
        val favorite = getFavoriteState(id)
        upsertRecipe(
            serverCopy.copy(
                id = id,
                isFavorite = favorite?.isFavorite ?: false,
                favoriteUpdatedAt = favorite?.updatedAt ?: 0,
                favoritePending = favorite?.pending ?: false,
                pendingSync = false,
                isDeleted = false
            )
        )
        deleteIngredientsFor(id)
        insertIngredients(serverIngredients.map { it.copy(recipeId = id) })
        return true
    }

    // ---------- Refresh from the server (#25) ----------

    @Query("SELECT updated_at, pending_sync FROM recipes WHERE id = :id")
    protected abstract suspend fun getSyncState(id: String): RowSyncState?

    /**
     * Writes a recipe downloaded from the server (#25).
     *
     * - Not in Room: inserted as synced; a downloaded deletion of an unknown recipe is ignored.
     * - In Room with a change not uploaded yet: left alone. The upload (#26) sends it and the
     *   conflict policy decides; a refresh never erases an unsynced edit.
     * - In Room and already as new as the server copy: left alone.
     * - Otherwise replaced through [replaceWithServerCopy] (removed if deleted on the server),
     *   keeping the local favorite columns (#59).
     *
     * @param serverCopy null when the recipe is deleted on the server.
     * @return true if Room changed.
     */
    @Transaction
    open suspend fun applyDownloadedRecipe(
        id: String,
        serverVersion: Long,
        serverCopy: RecipeEntity?,
        serverIngredients: List<IngredientEntity>
    ): Boolean {
        val local = getSyncState(id)
        if (local == null) {
            if (serverCopy == null) return false
            upsertRecipe(serverCopy.copy(id = id, updatedAt = serverVersion, pendingSync = false, isDeleted = false))
            insertIngredients(serverIngredients.map { it.copy(recipeId = id) })
            return true
        }
        if (local.pendingSync || local.updatedAt >= serverVersion) return false
        return replaceWithServerCopy(id, local.updatedAt, serverCopy?.copy(updatedAt = serverVersion), serverIngredients)
    }

    // ---------- Favorites sync (#59) ----------
    //
    // favorite_updated_at is the version of the favorite flag, like updated_at for the recipe.
    // The same rule applies: after an upload, the pending flag is cleared only if the version
    // did not change, so a tap made during the upload is sent by the next run.

    /** Favorite marks/unmarks waiting for upload, oldest first. Deleted recipes are skipped. */
    @Query(
        """
        SELECT id, is_favorite, favorite_updated_at, favorite_pending FROM recipes
        WHERE favorite_pending = 1 AND is_deleted = 0
        ORDER BY favorite_updated_at
        """
    )
    abstract suspend fun getPendingFavorites(): List<FavoriteState>

    @Query("SELECT COUNT(*) FROM recipes WHERE favorite_pending = 1 AND is_deleted = 0")
    abstract fun observePendingFavoriteCount(): Flow<Int>

    @Query(
        """
        UPDATE recipes SET favorite_pending = 0
        WHERE id = :id AND favorite_updated_at = :version AND favorite_pending = 1
        """
    )
    protected abstract suspend fun clearFavoritePending(id: String, version: Long): Int

    /**
     * Records that version [version] of the favorite reached the server.
     * @return false when the favorite changed since that version (it stays pending) or is gone.
     */
    open suspend fun markFavoriteSynced(id: String, version: Long): Boolean =
        clearFavoritePending(id, version) > 0

    /**
     * Writes the server's favorite flag after a conflict the server won (#59).
     * Runs only if the local favorite still has [expectedLocalVersion] and is pending.
     *
     * @return the number of rows changed: 0 if the user tapped again in the meantime.
     */
    @Query(
        """
        UPDATE recipes
        SET is_favorite = :isFavorite, favorite_updated_at = :serverVersion, favorite_pending = 0
        WHERE id = :id AND favorite_updated_at = :expectedLocalVersion AND favorite_pending = 1
        """
    )
    abstract suspend fun replaceFavoriteWithServerCopy(
        id: String,
        expectedLocalVersion: Long,
        isFavorite: Boolean,
        serverVersion: Long
    ): Int

    /**
     * Writes a favorite downloaded from the server (#59), e.g. one marked on another phone.
     * Skipped when the local favorite has a change that is not uploaded yet, or is already as
     * new as the server's (last write wins).
     *
     * @return the number of rows changed: 0 if skipped or the recipe is not in Room.
     */
    @Query(
        """
        UPDATE recipes
        SET is_favorite = :isFavorite, favorite_updated_at = :serverVersion
        WHERE id = :id AND favorite_pending = 0 AND favorite_updated_at < :serverVersion
        """
    )
    abstract suspend fun applyDownloadedFavorite(id: String, isFavorite: Boolean, serverVersion: Long): Int
}
