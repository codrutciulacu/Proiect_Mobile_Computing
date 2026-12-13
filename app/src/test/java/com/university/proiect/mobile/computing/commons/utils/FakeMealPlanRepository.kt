package com.university.proiect.mobile.computing.commons.utils

import com.university.proiect.mobile.computing.data.repository.MealPlanRepository
import com.university.proiect.mobile.computing.data.repository.MealPlanResult
import com.university.proiect.mobile.computing.model.MealPlanEntry
import com.university.proiect.mobile.computing.model.MealSlot
import com.university.proiect.mobile.computing.model.PlannedMeal
import com.university.proiect.mobile.computing.model.Recipe
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * In-memory [MealPlanRepository] for ViewModel tests, with the same rules as the real one:
 * no planning before [today], assigning to a full slot replaces its recipe, and a meal only
 * moves to an empty slot. Reads are Flows, so a write is seen by every reader, like with Room.
 */
class FakeMealPlanRepository(
    private val today: Long,
    private val recipes: Map<String, Recipe>
) : MealPlanRepository {

    val meals = MutableStateFlow<List<PlannedMeal>>(emptyList())
    private var ids = 0

    fun plan(day: Long, slot: MealSlot, recipeId: String): PlannedMeal =
        PlannedMeal("meal-${++ids}", day, slot, recipeId).also { meal -> meals.update { it + meal } }

    private fun entries(list: List<PlannedMeal>) =
        list.mapNotNull { meal -> recipes[meal.recipeId]?.let { MealPlanEntry(meal, it) } }
            .sortedWith(compareBy({ it.meal.epochDay }, { it.meal.slot }))

    override fun observeRange(startDay: Long, endDay: Long): Flow<List<MealPlanEntry>> =
        meals.map { list -> entries(list.filter { it.epochDay in startDay..endDay }) }

    override fun observeSlot(day: Long, slot: MealSlot): Flow<MealPlanEntry?> =
        meals.map { list -> entries(list.filter { it.epochDay == day && it.slot == slot }).firstOrNull() }

    override suspend fun assignRecipe(day: Long, slot: MealSlot, recipeId: String): MealPlanResult {
        if (day < today) return MealPlanResult.DayInPast
        if (recipeId !in recipes) return MealPlanResult.RecipeNotFound
        val existing = meals.value.firstOrNull { it.epochDay == day && it.slot == slot }
        if (existing != null) {
            meals.update { list -> list.map { if (it.id == existing.id) it.copy(recipeId = recipeId) else it } }
            return MealPlanResult.Success(existing.id)
        }
        return MealPlanResult.Success(plan(day, slot, recipeId).id)
    }

    override suspend fun moveMeal(mealId: String, toDay: Long, toSlot: MealSlot): MealPlanResult {
        if (toDay < today) return MealPlanResult.DayInPast
        if (meals.value.none { it.id == mealId }) return MealPlanResult.MealNotFound
        if (meals.value.any { it.epochDay == toDay && it.slot == toSlot }) return MealPlanResult.SlotOccupied
        meals.update { list -> list.map { if (it.id == mealId) it.copy(epochDay = toDay, slot = toSlot) else it } }
        return MealPlanResult.Success(mealId)
    }

    override suspend fun removeMeal(mealId: String): MealPlanResult {
        if (meals.value.none { it.id == mealId }) return MealPlanResult.MealNotFound
        meals.update { list -> list.filterNot { it.id == mealId } }
        return MealPlanResult.Success(mealId)
    }
}
