package com.university.proiect.mobile.computing.model

/** The meal slots of a planner day, in display order. */
enum class MealSlot(val label: String) {
    BREAKFAST("Breakfast"),
    LUNCH("Lunch"),
    DINNER("Dinner")
}

/**
 * A recipe assigned to one slot of one day.
 *
 * [epochDay] is the number of days since 1970-01-01 (same as `LocalDate.toEpochDay()`).
 * A plain number keeps dates time-zone free, sorts correctly and works on minSdk 24
 * without java.time desugaring.
 */
data class PlannedMeal(
    val id: String,
    val epochDay: Long,
    val slot: MealSlot,
    val recipeId: String
) {
    init {
        require(id.isNotBlank()) { "Planned meal ID cannot be blank" }
        require(recipeId.isNotBlank()) { "Planned meal must reference a recipe" }
        require(epochDay >= 0) { "Planned meal date cannot be before 1970-01-01" }
    }
}

/** A planned meal together with its recipe, as shown in the planner. */
data class MealPlanEntry(
    val meal: PlannedMeal,
    val recipe: Recipe
)
