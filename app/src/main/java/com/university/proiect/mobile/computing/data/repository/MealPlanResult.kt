package com.university.proiect.mobile.computing.data.repository

/**
 * Outcome of a planner action, so the UI can show a precise message instead of catching
 * database exceptions.
 */
sealed interface MealPlanResult {

    /** The action was saved locally. [mealId] is the planned meal now in the target slot. */
    data class Success(val mealId: String) : MealPlanResult

    /** The target day is before today: past days cannot be planned. */
    data object DayInPast : MealPlanResult

    /** The recipe does not exist or was deleted. */
    data object RecipeNotFound : MealPlanResult

    /** The planned meal does not exist or was already removed. */
    data object MealNotFound : MealPlanResult

    /**
     * Moving onto a slot that already has a meal. Nothing changed; the UI can ask the user
     * and then call assignRecipe to replace the meal in that slot.
     */
    data object SlotOccupied : MealPlanResult
}
