package com.university.proiect.mobile.computing.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.university.proiect.mobile.computing.data.local.entity.PlannedMealEntity
import com.university.proiect.mobile.computing.data.local.entity.PlannedMealWithRecipe
import com.university.proiect.mobile.computing.data.local.entity.RowSyncState
import com.university.proiect.mobile.computing.model.MealSlot
import kotlinx.coroutines.flow.Flow

/**
 * Queries for the weekly planner.
 *
 * Days are epoch days (see PlannedMeal), so a week is simply `startDay..startDay + 6`.
 * Flow reads hide soft-deleted meals and meals whose recipe was soft-deleted (the recipe
 * row, and so the CASCADE, only disappears after the deletion is synced).
 *
 * Writes go through [assign] and [move] instead of a plain upsert: the unique index on
 * (epoch_day, slot) means a second row for an occupied slot would fail, and an upsert by
 * primary key could silently update nothing. These methods look at the slot first.
 */
@Dao
abstract class MealPlanDao {

    // ---------- Reads ----------

    /** Planned meals between [startDay] and [endDay] (both inclusive), with their recipes. */
    @Transaction
    @Query(
        """
        SELECT * FROM planned_meals
        WHERE is_deleted = 0
          AND epoch_day BETWEEN :startDay AND :endDay
          AND recipe_id IN (SELECT id FROM recipes WHERE is_deleted = 0)
        ORDER BY epoch_day,
          CASE slot WHEN 'BREAKFAST' THEN 0 WHEN 'LUNCH' THEN 1 ELSE 2 END
        """
    )
    abstract fun observeRange(startDay: Long, endDay: Long): Flow<List<PlannedMealWithRecipe>>

    /** The meal in one slot, or null when the slot is empty. */
    @Transaction
    @Query(
        """
        SELECT * FROM planned_meals
        WHERE epoch_day = :day AND slot = :slot AND is_deleted = 0
          AND recipe_id IN (SELECT id FROM recipes WHERE is_deleted = 0)
        """
    )
    abstract fun observeSlot(day: Long, slot: MealSlot): Flow<PlannedMealWithRecipe?>

    /** One-shot read of a slot, including a soft-deleted row (needed to reuse it). */
    @Query("SELECT * FROM planned_meals WHERE epoch_day = :day AND slot = :slot")
    abstract suspend fun getSlot(day: Long, slot: MealSlot): PlannedMealEntity?

    @Query("SELECT * FROM planned_meals WHERE id = :id")
    abstract suspend fun getById(id: String): PlannedMealEntity?

    /** True if the recipe exists and is not deleted, i.e. it can be put in the planner. */
    @Query("SELECT EXISTS(SELECT 1 FROM recipes WHERE id = :recipeId AND is_deleted = 0)")
    abstract suspend fun isRecipeAvailable(recipeId: String): Boolean

    // ---------- Low-level writes (used by the transactions below) ----------

    @Insert
    protected abstract suspend fun insert(meal: PlannedMealEntity)

    @Query(
        """
        UPDATE planned_meals
        SET recipe_id = :recipeId, is_deleted = 0, pending_sync = 1,
            updated_at = MAX(:updatedAt, updated_at + 1)
        WHERE id = :id
        """
    )
    protected abstract suspend fun setRecipe(id: String, recipeId: String, updatedAt: Long)

    /**
     * Soft delete: hides the meal but keeps the row until the deletion is synced (#24).
     *
     * @return 0 when the meal does not exist or was already deleted (nothing changes then).
     */
    @Query(
        """
        UPDATE planned_meals
        SET is_deleted = 1, pending_sync = 1,
            updated_at = MAX(:updatedAt, updated_at + 1)
        WHERE id = :id AND is_deleted = 0
        """
    )
    abstract suspend fun markDeleted(id: String, updatedAt: Long): Int

    // ---------- Sync bookkeeping (#24), same rules as in RecipeDao ----------

    /** Every planned meal waiting for upload, including pending deletions. */
    @Query("SELECT * FROM planned_meals WHERE pending_sync = 1 ORDER BY updated_at")
    abstract suspend fun getPending(): List<PlannedMealEntity>

    @Query("SELECT COUNT(*) FROM planned_meals WHERE pending_sync = 1")
    abstract fun observePendingCount(): Flow<Int>

    @Query(
        """
        UPDATE planned_meals SET pending_sync = 0
        WHERE id = :id AND updated_at = :version AND pending_sync = 1 AND is_deleted = 0
        """
    )
    protected abstract suspend fun clearPending(id: String, version: Long): Int

    @Query("DELETE FROM planned_meals WHERE id = :id AND updated_at = :version AND is_deleted = 1")
    protected abstract suspend fun deleteSyncedTombstone(id: String, version: Long): Int

    /**
     * Records that version [version] of the meal reached the server.
     *
     * @return false when the row changed since that version (it stays pending) or is gone.
     */
    @Transaction
    open suspend fun markSynced(id: String, version: Long): Boolean =
        clearPending(id, version) > 0 || deleteSyncedTombstone(id, version) > 0

    /** Hard delete, e.g. after the deletion was synced. */
    @Query("DELETE FROM planned_meals WHERE id = :id")
    abstract suspend fun deleteById(id: String)

    // ---------- Planner actions ----------

    /**
     * Puts [recipeId] in a slot. Adds a new meal when the slot never had one, otherwise
     * replaces the recipe in the existing row (also reviving a soft-deleted row).
     *
     * @param newId id used only when a new row must be created.
     * @return the id of the row that now holds the meal.
     */
    @Transaction
    open suspend fun assign(
        day: Long,
        slot: MealSlot,
        recipeId: String,
        newId: String,
        updatedAt: Long
    ): String {
        val existing = getSlot(day, slot)
        return if (existing == null) {
            insert(
                PlannedMealEntity(
                    id = newId,
                    epochDay = day,
                    slot = slot,
                    recipeId = recipeId,
                    updatedAt = updatedAt,
                    pendingSync = true
                )
            )
            newId
        } else {
            setRecipe(existing.id, recipeId, updatedAt)
            existing.id
        }
    }

    /**
     * Moves a meal to another slot. The target must be empty (or hold only a soft-deleted
     * row); moving onto an occupied slot changes nothing and returns
     * [MoveOutcome.TargetOccupied], so the UI can ask the user whether to replace it.
     *
     * Implemented as "assign the recipe to the target, soft-delete the source" so both
     * changes are recorded for sync.
     */
    @Transaction
    open suspend fun move(
        mealId: String,
        toDay: Long,
        toSlot: MealSlot,
        newId: String,
        updatedAt: Long
    ): MoveOutcome {
        val source = getById(mealId)
        if (source == null || source.isDeleted) return MoveOutcome.SourceMissing
        if (source.epochDay == toDay && source.slot == toSlot) return MoveOutcome.Moved(source.id)

        val target = getSlot(toDay, toSlot)
        if (target != null && !target.isDeleted) return MoveOutcome.TargetOccupied

        val movedId = assign(toDay, toSlot, source.recipeId, newId, updatedAt)
        markDeleted(source.id, updatedAt)
        return MoveOutcome.Moved(movedId)
    }

    // ---------- Server copies (#26) ----------

    @Query("SELECT updated_at FROM planned_meals WHERE id = :id")
    protected abstract suspend fun getUpdatedAt(id: String): Long?

    @Query("SELECT EXISTS(SELECT 1 FROM recipes WHERE id = :recipeId)")
    protected abstract suspend fun recipeRowExists(recipeId: String): Boolean

    @Upsert
    protected abstract suspend fun upsertMeal(meal: PlannedMealEntity)

    /**
     * Replaces a local planned meal with the server copy, after a conflict the server won (#26).
     *
     * Same rules as RecipeDao.replaceWithServerCopy: runs only if the local row still has
     * [expectedLocalVersion], otherwise returns false and the newer local edit stays pending.
     * [serverCopy] null means the meal is deleted on the server, so the local row is removed.
     *
     * The server wins the slot: if another local row sits in the same (day, slot), it is
     * removed (the unique index allows only one row per slot).
     * Returns false without changes if the recipe of the server meal is not in Room yet;
     * the refresh (#25) brings it later.
     */
    @Transaction
    open suspend fun replaceWithServerCopy(
        id: String,
        expectedLocalVersion: Long,
        serverCopy: PlannedMealEntity?
    ): Boolean {
        if (getUpdatedAt(id) != expectedLocalVersion) return false
        if (serverCopy == null) {
            deleteById(id)
            return true
        }
        if (!recipeRowExists(serverCopy.recipeId)) return false
        val other = getSlot(serverCopy.epochDay, serverCopy.slot)
        if (other != null && other.id != id) deleteById(other.id)
        upsertMeal(serverCopy.copy(id = id, pendingSync = false, isDeleted = false))
        return true
    }

    // ---------- Refresh from the server (#25) ----------

    @Query("SELECT updated_at, pending_sync FROM planned_meals WHERE id = :id")
    protected abstract suspend fun getSyncState(id: String): RowSyncState?

    /**
     * Writes a planned meal downloaded from the server (#25). Same rules as
     * RecipeDao.applyDownloadedRecipe: an unsynced local change is never overwritten, and a
     * copy that is not newer than Room's is ignored.
     *
     * The meal is also skipped (false, nothing changes) when:
     * - its recipe is not in Room (the next refresh brings both);
     * - its slot holds another meal with a change not uploaded yet: the local plan wins until
     *   the upload, and the conflict policy (#26) decides.
     * Another, already synced meal in the same slot is removed: the server's plan is the truth
     * for synced rows, and only one meal fits a slot.
     *
     * @param serverCopy null when the meal is deleted on the server.
     * @return true if Room changed.
     */
    @Transaction
    open suspend fun applyDownloadedMeal(
        id: String,
        serverVersion: Long,
        serverCopy: PlannedMealEntity?
    ): Boolean {
        val local = getSyncState(id)
        if (local != null && (local.pendingSync || local.updatedAt >= serverVersion)) return false
        if (serverCopy == null) {
            if (local == null) return false
            deleteById(id)
            return true
        }
        if (!recipeRowExists(serverCopy.recipeId)) return false
        val other = getSlot(serverCopy.epochDay, serverCopy.slot)
        if (other != null && other.id != id) {
            if (other.pendingSync) return false
            deleteById(other.id)
        }
        upsertMeal(serverCopy.copy(id = id, updatedAt = serverVersion, pendingSync = false, isDeleted = false))
        return true
    }
}

/** Result of [MealPlanDao.move]. */
sealed interface MoveOutcome {
    /** [mealId] is the row that now holds the meal in the target slot. */
    data class Moved(val mealId: String) : MoveOutcome
    data object SourceMissing : MoveOutcome
    data object TargetOccupied : MoveOutcome
}
