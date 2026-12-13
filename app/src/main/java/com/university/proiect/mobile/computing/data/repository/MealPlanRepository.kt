package com.university.proiect.mobile.computing.data.repository

import com.university.proiect.mobile.computing.model.MealPlanEntry
import com.university.proiect.mobile.computing.model.MealSlot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/**
 * The single entry point for the weekly meal plan, used by the planner and shopping-list
 * ViewModels (#55).
 *
 * Same offline-first contract as [RecipeRepository]: reads are Flows from the local
 * database, writes go to the local database first and are marked for sync, and every
 * function is main-safe and works without network. After a write, the planner updates
 * through its Flow; the result of the write is only for messages and navigation.
 *
 * Days are epoch days (days since 1970-01-01, `LocalDate.toEpochDay()`).
 *
 * Validation for planner actions:
 * - the target day must be today or later ([MealPlanResult.DayInPast]);
 * - the slot is a [MealSlot], so an invalid slot cannot be passed;
 * - the recipe must exist and not be deleted ([MealPlanResult.RecipeNotFound]).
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

    fun observeDay(day: Long): Flow<List<MealPlanEntry>> =
        observeRange(day, day)

    /** The meal in one slot, or null when the slot is empty. */
    fun observeSlot(day: Long, slot: MealSlot): Flow<MealPlanEntry?>

    /**
     * Puts a recipe in a slot. If the slot already has a meal, its recipe is replaced
     * (this is also the "replace" action).
     */
    suspend fun assignRecipe(day: Long, slot: MealSlot, recipeId: String): MealPlanResult

    /**
     * Moves a meal to an empty slot. Returns [MealPlanResult.SlotOccupied] without changing
     * anything when the target slot has a meal.
     */
    suspend fun moveMeal(mealId: String, toDay: Long, toSlot: MealSlot): MealPlanResult

    /** Empties the slot of this meal. Kept as a pending deletion until synced. */
    suspend fun removeMeal(mealId: String): MealPlanResult
}
