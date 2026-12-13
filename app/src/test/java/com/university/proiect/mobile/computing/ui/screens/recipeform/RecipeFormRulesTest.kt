package com.university.proiect.mobile.computing.ui.screens.recipeform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeFormRulesTest {

    private val valid = RecipeForm(
        title = "  Tomato soup ",
        prepTimeMinutes = "25",
        calories = "",
        category = "Lunch",
        ingredients = listOf(IngredientRow(0, " 500 g tomatoes "), IngredientRow(1, "   "), IngredientRow(2, "Salt")),
        instructions = "Chop the tomatoes.\n\n  Simmer for 20 minutes.  \n"
    )

    @Test
    fun validFormHasNoErrors() {
        assertTrue(RecipeFormRules.validate(valid).isValid)
    }

    @Test
    fun emptyFormNamesEveryRequiredField() {
        val errors = RecipeFormRules.validate(RecipeForm())

        assertFalse(errors.isValid)
        assertEquals("Enter a title", errors.title)
        assertEquals("Enter the prep time in minutes", errors.prepTime)
        assertNull(errors.calories) // optional
        assertEquals("Choose or type a category", errors.category)
        assertEquals("Add at least one ingredient", errors.ingredients)
        assertEquals("Add at least one step, one per line", errors.instructions)
    }

    @Test
    fun prepTimeMustBeAWholeNumberInRange() {
        listOf("0", "-5", "abc", "12.5", "1441").forEach {
            assertNotNull(it, RecipeFormRules.validate(valid.copy(prepTimeMinutes = it)).prepTime)
        }
        listOf("1", " 30 ", "1440").forEach {
            assertNull(it, RecipeFormRules.validate(valid.copy(prepTimeMinutes = it)).prepTime)
        }
    }

    @Test
    fun caloriesAreOptionalButMustBeInRange() {
        listOf("-1", "lots", "10001").forEach {
            assertNotNull(it, RecipeFormRules.validate(valid.copy(calories = it)).calories)
        }
        listOf("", "0", "650").forEach {
            assertNull(it, RecipeFormRules.validate(valid.copy(calories = it)).calories)
        }
    }

    @Test
    fun blankRowsAndLinesDoNotCount() {
        val errors = RecipeFormRules.validate(
            valid.copy(ingredients = listOf(IngredientRow(0, "  ")), instructions = " \n \n")
        )

        assertNotNull(errors.ingredients)
        assertNotNull(errors.instructions)
    }

    @Test
    fun tooLongTitleOrCategoryIsRefused() {
        val errors = RecipeFormRules.validate(valid.copy(title = "x".repeat(81), category = "y".repeat(31)))

        assertNotNull(errors.title)
        assertNotNull(errors.category)
    }

    @Test
    fun recipeIsTrimmedAndSkipsBlankRows() {
        val recipe = RecipeFormRules.toRecipe(valid, id = "id-1")

        assertEquals("id-1", recipe.id)
        assertEquals("Tomato soup", recipe.title)
        assertEquals(25, recipe.prepTimeMinutes)
        assertEquals(0, recipe.calories)
        assertEquals("Lunch", recipe.category)
        assertEquals(listOf("500 g tomatoes", "Salt"), recipe.ingredients)
        assertEquals(listOf("Chop the tomatoes.", "Simmer for 20 minutes."), recipe.steps)
        assertFalse(recipe.isFavorite)
    }

    @Test
    fun editedRecipeKeepsWhatTheFormDoesNotShow() {
        val base = RecipeFormRules.toRecipe(valid, id = "id-1").copy(isFavorite = true, rating = 4.5)

        val edited = RecipeFormRules.toRecipe(valid.copy(title = "Better soup"), id = "id-1", base = base)

        assertEquals("Better soup", edited.title)
        assertTrue(edited.isFavorite)
        assertEquals(4.5, edited.rating, 0.0)
    }

    @Test
    fun formOfARecipeGivesTheSameRecipeBack() {
        val recipe = RecipeFormRules.toRecipe(valid, id = "id-1")

        val form = RecipeFormRules.formOf(recipe)

        assertTrue(RecipeFormRules.validate(form).isValid)
        assertEquals(recipe, RecipeFormRules.toRecipe(form, id = "id-1"))
    }
}
