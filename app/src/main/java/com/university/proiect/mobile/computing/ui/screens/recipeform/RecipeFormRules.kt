package com.university.proiect.mobile.computing.ui.screens.recipeform

import com.university.proiect.mobile.computing.model.Recipe

/** One ingredient line of the form. [id] only keeps the row stable while the list changes. */
data class IngredientRow(val id: Long, val text: String)

/**
 * What the user typed in the recipe form (#16). Numbers stay text until saving, so a half-typed
 * value never throws and the error can say what is wrong with it.
 */
data class RecipeForm(
    val title: String = "",
    val prepTimeMinutes: String = "",
    val calories: String = "",
    val category: String = "",
    val ingredients: List<IngredientRow> = listOf(IngredientRow(0, "")),
    /** One step per line. */
    val instructions: String = ""
) {
    val filledIngredients: List<String> get() = ingredients.map { it.text.trim() }.filter { it.isNotEmpty() }
    val steps: List<String> get() = instructions.lines().map { it.trim() }.filter { it.isNotEmpty() }
}

/** One message per field, null when the field is fine. */
data class RecipeFormErrors(
    val title: String? = null,
    val prepTime: String? = null,
    val calories: String? = null,
    val category: String? = null,
    val ingredients: String? = null,
    val instructions: String? = null
) {
    val isValid: Boolean
        get() = listOf(title, prepTime, calories, category, ingredients, instructions).all { it == null }
}

/**
 * Validation of the recipe form (#16). The limits are the ones of [Recipe] (prep time above 0,
 * calories not negative, at least one ingredient and one step) plus upper bounds that catch typos.
 */
object RecipeFormRules {
    const val TITLE_MAX = 80
    const val CATEGORY_MAX = 30
    const val PREP_TIME_MAX = 1_440 // one day
    const val CALORIES_MAX = 10_000

    fun validate(form: RecipeForm): RecipeFormErrors = RecipeFormErrors(
        title = when {
            form.title.isBlank() -> "Enter a title"
            form.title.trim().length > TITLE_MAX -> "Keep the title under $TITLE_MAX characters"
            else -> null
        },
        prepTime = when {
            form.prepTimeMinutes.isBlank() -> "Enter the prep time in minutes"
            form.prepTimeMinutes.trim().toIntOrNull()?.takeIf { it in 1..PREP_TIME_MAX } == null ->
                "Use a whole number of minutes from 1 to $PREP_TIME_MAX"
            else -> null
        },
        calories = when {
            form.calories.isBlank() -> null // optional, saved as 0
            form.calories.trim().toIntOrNull()?.takeIf { it in 0..CALORIES_MAX } == null ->
                "Use a whole number from 0 to $CALORIES_MAX, or leave it empty"
            else -> null
        },
        category = when {
            form.category.isBlank() -> "Choose or type a category"
            form.category.trim().length > CATEGORY_MAX -> "Keep the category under $CATEGORY_MAX characters"
            else -> null
        },
        ingredients = if (form.filledIngredients.isEmpty()) "Add at least one ingredient" else null,
        instructions = if (form.steps.isEmpty()) "Add at least one step, one per line" else null
    )

    /**
     * The recipe to save. Call only when [validate] found no error.
     *
     * When editing (#17), [base] is the recipe as it was: what the form does not show (rating,
     * favorite) is kept from it.
     */
    fun toRecipe(form: RecipeForm, id: String, base: Recipe? = null): Recipe {
        val edited = Recipe(
            id = id,
            title = form.title.trim(),
            prepTimeMinutes = form.prepTimeMinutes.trim().toInt(),
            calories = form.calories.trim().toIntOrNull() ?: 0,
            ingredients = form.filledIngredients,
            steps = form.steps,
            category = form.category.trim()
        )
        return base?.let { edited.copy(isFavorite = it.isFavorite, rating = it.rating, reviews = it.reviews) } ?: edited
    }

    /** The form filled with an existing recipe, for editing (#17). Rows get ids 0, 1, 2… */
    fun formOf(recipe: Recipe): RecipeForm = RecipeForm(
        title = recipe.title,
        prepTimeMinutes = recipe.prepTimeMinutes.toString(),
        calories = recipe.calories.toString(),
        category = recipe.category,
        ingredients = recipe.ingredients.mapIndexed { index, text -> IngredientRow(index.toLong(), text) },
        instructions = recipe.steps.joinToString("\n")
    )
}
