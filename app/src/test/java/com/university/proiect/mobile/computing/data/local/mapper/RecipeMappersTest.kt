package com.university.proiect.mobile.computing.data.local.mapper

import com.university.proiect.mobile.computing.data.local.entity.IngredientEntity
import com.university.proiect.mobile.computing.data.local.entity.RecipeWithIngredients
import com.university.proiect.mobile.computing.model.Recipe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeMappersTest {

    private val recipe = Recipe(
        id = "r1",
        title = "Pasta",
        prepTimeMinutes = 15,
        calories = 520,
        ingredients = listOf("250g Spaghetti", "3 tbsp Butter"),
        steps = listOf("Boil water.", "Cook pasta."),
        isFavorite = true,
        category = "Quick Dinner",
        rating = 4.5
    )

    @Test
    fun `domain to entities and back keeps the recipe`() {
        val entity = recipe.toEntity(updatedAt = 1_000L)
        val ingredients = recipe.toIngredientEntities()

        val roundTrip = RecipeWithIngredients(entity, ingredients).toDomain()

        assertEquals(recipe, roundTrip)
        assertEquals(1_000L, entity.updatedAt)
    }

    @Test
    fun `ingredients are returned in position order`() {
        val entity = recipe.toEntity(updatedAt = 0L)
        val shuffled = listOf(
            IngredientEntity(recipeId = "r1", position = 1, name = "Second"),
            IngredientEntity(recipeId = "r1", position = 0, name = "First")
        )

        val domain = RecipeWithIngredients(entity, shuffled).toDomain()

        assertEquals(listOf("First", "Second"), domain.ingredients)
    }

    @Test
    fun `newlines inside a step do not create extra steps`() {
        val withNewline = recipe.copy(steps = listOf("Line one\nline two", "Next"))

        val entity = withNewline.toEntity(updatedAt = 0L)
        val domain = RecipeWithIngredients(entity, recipe.toIngredientEntities()).toDomain()

        assertEquals(2, domain.steps.size)
    }

    @Test
    fun `structured quantity is shown before the name`() {
        val ingredient = IngredientEntity(
            recipeId = "r1", position = 0, name = "Spaghetti", quantity = 250.0, unit = "g"
        )
        assertEquals("250 g Spaghetti", ingredient.toDisplayText())

        val half = ingredient.copy(quantity = 0.5, unit = "kg")
        assertEquals("0.5 kg Spaghetti", half.toDisplayText())
    }

    @Test
    fun `new recipes are not pending or deleted by default`() {
        val entity = recipe.toEntity(updatedAt = 0L)
        assertTrue(!entity.pendingSync && !entity.isDeleted)
    }
}
