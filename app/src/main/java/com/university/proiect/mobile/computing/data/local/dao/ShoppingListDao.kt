package com.university.proiect.mobile.computing.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.university.proiect.mobile.computing.data.local.entity.ShoppingCheckEntity
import com.university.proiect.mobile.computing.data.shopping.PlannedIngredient
import kotlinx.coroutines.flow.Flow

@Dao
abstract class ShoppingListDao {

    /**
     * Every ingredient of every planned meal between [startDay] and [endDay] (inclusive).
     * One row per ingredient per planned meal, so a recipe planned twice appears twice.
     *
     * Room re-runs the query when planned_meals, recipes or ingredients change, so the
     * shopping list follows edits to the plan and to recipes.
     */
    @Query(
        """
        SELECT pm.recipe_id AS recipeId, i.name AS name, i.quantity AS quantity, i.unit AS unit
        FROM planned_meals pm
        JOIN recipes r ON r.id = pm.recipe_id
        JOIN ingredients i ON i.recipe_id = pm.recipe_id
        WHERE pm.is_deleted = 0 AND r.is_deleted = 0
          AND pm.epoch_day BETWEEN :startDay AND :endDay
        ORDER BY pm.epoch_day, i.position
        """
    )
    abstract fun observeIngredients(startDay: Long, endDay: Long): Flow<List<PlannedIngredient>>

    // ---------- Check-off state (#60) ----------

    /** Checked items of exactly this period (another range has its own checks). */
    @Query("SELECT * FROM shopping_checks WHERE start_day = :startDay AND end_day = :endDay")
    abstract fun observeChecks(startDay: Long, endDay: Long): Flow<List<ShoppingCheckEntity>>

    @Upsert
    abstract suspend fun upsertCheck(check: ShoppingCheckEntity)

    @Query(
        """
        DELETE FROM shopping_checks
        WHERE item_key = :itemKey AND start_day = :startDay AND end_day = :endDay
        """
    )
    abstract suspend fun deleteCheck(itemKey: String, startDay: Long, endDay: Long)

    /** Unchecks everything in this period ("Clear checked items"). */
    @Query("DELETE FROM shopping_checks WHERE start_day = :startDay AND end_day = :endDay")
    abstract suspend fun clearChecks(startDay: Long, endDay: Long)

    /** Housekeeping: forgets checks of periods that ended before [day]. */
    @Query("DELETE FROM shopping_checks WHERE end_day < :day")
    abstract suspend fun deleteChecksEndingBefore(day: Long): Int
}
