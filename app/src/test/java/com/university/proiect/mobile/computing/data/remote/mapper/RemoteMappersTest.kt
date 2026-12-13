package com.university.proiect.mobile.computing.data.remote.mapper

import com.university.proiect.mobile.computing.data.remote.dto.IngredientDto
import com.university.proiect.mobile.computing.data.remote.dto.MealPlanEntryDto
import com.university.proiect.mobile.computing.data.remote.dto.RecipeDto
import com.university.proiect.mobile.computing.model.MealSlot
import com.university.proiect.mobile.computing.model.PlannedMeal
import com.university.proiect.mobile.computing.model.Recipe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteMappersTest {

    private val recipe = Recipe(
        id = "r1",
        title = "Pasta",
        prepTimeMinutes = 20,
        calories = 500,
        ingredients = listOf("Spaghetti", "Tomato sauce"),
        steps = listOf("Boil water", "Cook pasta"),
        category = "Quick Dinner",
        rating = 4.5
    )

    private fun dto(isDeleted: Boolean = false, ingredients: List<IngredientDto>? = null) = RecipeDto(
        id = "r1",
        title = "Pasta",
        prepTimeMinutes = 20,
        calories = 500,
        instructions = "Boil water\nCook pasta",
        category = "Quick Dinner",
        rating = 4.5,
        updatedAt = 1_000L,
        isDeleted = isDeleted,
        ingredients = ingredients
    )

    @Test
    fun recipeRowBecomesDomainRecipe_ingredientsInPositionOrder() {
        val remote = dto(
            ingredients = listOf(
                IngredientDto(id = "i2", recipeId = "r1", position = 1, name = "Tomato sauce"),
                IngredientDto(id = "i1", recipeId = "r1", position = 0, name = "Spaghetti")
            )
        ).toRemoteRecipe()

        assertEquals("r1", remote.id)
        assertEquals(1_000L, remote.updatedAt)
        assertEquals(recipe, remote.recipe)
    }

    @Test
    fun deletedRecipeRowKeepsOnlyIdAndVersion() {
        val remote = dto(isDeleted = true).toRemoteRecipe()

        assertTrue(remote.isDeleted)
        assertNull(remote.recipe)
        assertEquals(1_000L, remote.updatedAt)
    }

    @Test(expected = IllegalArgumentException::class)
    fun recipeRowWithoutIngredientsBreaksDomainRule() {
        dto(ingredients = emptyList()).toRemoteRecipe()
    }

    @Test
    fun recipeUploadAndDownloadGiveTheSameRecipe() {
        val ids = listOf("a", "b").iterator()
        val ingredients = recipe.toIngredientDtos { ids.next() }
        val row = recipe.toDto(updatedAt = 2_000L)

        assertEquals(listOf("a", "b"), ingredients.map { it.id })
        assertEquals(listOf(0, 1), ingredients.map { it.position })
        assertEquals(2_000L, row.updatedAt)
        assertNull(row.ownerId) // filled by the server with auth.uid()
        assertEquals(recipe, row.copy(ingredients = ingredients).toRemoteRecipe().recipe)
    }

    @Test
    fun ingredientWithQuantityIsShownWithAmountAndUnit() {
        val line = IngredientDto(id = "i", recipeId = "r1", position = 0, name = "Spaghetti", quantity = 250.0, unit = "g")
        assertEquals("250 g Spaghetti", line.toDisplayText())
    }

    @Test
    fun plannedMealRoundTrip_andDeletedMealHasNoMeal() {
        val meal = PlannedMeal(id = "m1", epochDay = 20_000L, slot = MealSlot.LUNCH, recipeId = "r1")
        val row = meal.toDto(updatedAt = 3_000L)

        assertEquals("LUNCH", row.slot)
        assertEquals(meal, row.toRemoteMeal().meal)

        val deleted = MealPlanEntryDto(
            id = "m1", epochDay = 20_000L, slot = "LUNCH", recipeId = "r1",
            updatedAt = 4_000L, isDeleted = true
        ).toRemoteMeal()
        assertTrue(deleted.isDeleted)
        assertNull(deleted.meal)
    }
}
