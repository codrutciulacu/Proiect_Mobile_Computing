package com.university.proiect.mobile.computing.data.local.dao

import androidx.room.Dao
import androidx.room.Query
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
}
