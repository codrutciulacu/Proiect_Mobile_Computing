package com.university.proiect.mobile.computing.data.repository

import com.university.proiect.mobile.computing.model.MealPlanEntry
import com.university.proiect.mobile.computing.model.MealSlot
import kotlinx.coroutines.flow.Flow

/**
 * The single entry point for the weekly meal plan, used by the planner and shopping-list
 * ViewModels (#55).
 *
 * Same offline-first contract as [RecipeRepository]: reads are Flows from the local
 * database, writes go to the local database first and are marked for sync, and every
 * function is main-safe and works without network.
 *
 * Days are epoch days (days since 1970-01-01, `LocalDate.toEpochDay()`).
 */
interface MealPlanRepository {

    /**
     * Planned meals from [startDay] to [endDay] (both inclusive), ordered by day and then
     * breakfast, lunch, dinner. Meals whose recipe was deleted are not included.
     */
    fun observeRange(startDay: Long, endDay: Long): Flow<List<MealPlanEntry>>

    /** The seven days starting at [weekStartDay]. */
    fun observeWeek(weekStartDay: Long): Flow<List<MealPlanEntry>> =
        observeRange(weekStartDay, weekStartDay + 6)

    /** The meal in one slot, or null when the slot is empty. */
    fun observeSlot(day: Long, slot: MealSlot): Flow<MealPlanEntry?>

    /**
     * Puts a recipe in a slot. If the slot already has a meal, its recipe is replaced.
     *
     * @return the id of the planned meal now in that slot.
     */
    suspend fun assignRecipe(day: Long, slot: MealSlot, recipeId: String): String

    /** Empties the slot of this meal. Kept as a pending deletion until synced. */
    suspend fun removeMeal(mealId: String)
}
