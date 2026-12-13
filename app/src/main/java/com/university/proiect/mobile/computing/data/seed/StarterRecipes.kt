package com.university.proiect.mobile.computing.data.seed

import com.university.proiect.mobile.computing.data.local.entity.IngredientEntity
import com.university.proiect.mobile.computing.data.local.entity.RecipeEntity
import com.university.proiect.mobile.computing.data.local.entity.RecipeWithIngredients
import java.util.UUID

/**
 * Recipes inserted on a clean install so the app has content before the first sync.
 *
 * Every seeding gives each recipe and ingredient a new random UUID (#25, agreed in PR #76), so
 * the starter recipes of two users never share an id on the server.
 *
 * Ingredients carry a structured quantity and unit where it makes sense, so the shopping
 * list (#20) can add them up.
 */
object StarterRecipes {

    private data class Line(val name: String, val quantity: Double? = null, val unit: String? = null)

    private class Starter(
        val title: String,
        val prepTimeMinutes: Int,
        val calories: Int,
        val category: String,
        val rating: Double,
        val isFavorite: Boolean,
        val ingredients: List<Line>,
        val steps: List<String>
    )

    private val starters = listOf(
        Starter(
            title = "Lemon Garlic Butter Pasta",
            prepTimeMinutes = 15,
            calories = 520,
            category = "Quick Dinner",
            rating = 4.9,
            isFavorite = true,
            ingredients = listOf(
                Line("Spaghetti", 250.0, "g"),
                Line("Garlic cloves, minced", 4.0),
                Line("Butter", 3.0, "tbsp"),
                Line("Fresh lemon juice", 2.0, "tbsp"),
                Line("Parmesan cheese, grated", 50.0, "g"),
                Line("Fresh parsley and black pepper")
            ),
            steps = listOf(
                "Bring a large pot of salted water to boil. Cook spaghetti until al dente (approx. 9 mins). Reserve 1/2 cup pasta water.",
                "In a large skillet, melt butter over medium heat. Add minced garlic and sauté for 1-2 minutes until fragrant.",
                "Transfer pasta directly into the skillet. Pour in lemon juice and a splash of reserved pasta water, tossing vigorously to create an emulsion.",
                "Remove from heat, fold in freshly grated parmesan cheese and chopped parsley. Season with black pepper and serve immediately."
            )
        ),
        Starter(
            title = "One-Pan Chicken Fajitas",
            prepTimeMinutes = 20,
            calories = 450,
            category = "High Protein",
            rating = 4.7,
            isFavorite = true,
            ingredients = listOf(
                Line("Chicken breast, sliced", 400.0, "g"),
                Line("Bell peppers, sliced", 2.0),
                Line("Red onion, sliced", 1.0),
                Line("Olive oil", 2.0, "tbsp"),
                Line("Fajita seasoning", 1.0, "packet"),
                Line("Flour tortillas", 4.0)
            ),
            steps = listOf(
                "Slice chicken breast, bell peppers, and onion into thin even strips.",
                "Toss chicken and vegetables in a bowl with olive oil and fajita seasoning until well coated.",
                "Heat a large skillet over high heat. Sear chicken and veggies for 7-9 minutes until charred and cooked through.",
                "Warm tortillas and assemble fajitas with a squeeze of lime juice and sour cream if desired."
            )
        ),
        Starter(
            title = "Avocado Egg Toast",
            prepTimeMinutes = 10,
            calories = 380,
            category = "Breakfast",
            rating = 4.8,
            isFavorite = false,
            ingredients = listOf(
                Line("Sourdough bread slices", 2.0),
                Line("Ripe avocado", 1.0),
                Line("Eggs", 2.0),
                Line("Lemon, juiced", 0.5),
                Line("Red pepper flakes and flaky sea salt")
            ),
            steps = listOf(
                "Toast sourdough bread slices until golden and crisp.",
                "Cut avocado in half, remove pit, and mash flesh with lemon juice, sea salt, and black pepper.",
                "Heat non-stick pan with a drop of olive oil; fry or poach eggs to your liking (runny yolk recommended).",
                "Spread mashed avocado generously over warm toast, top with egg, and garnish with red pepper flakes."
            )
        ),
        Starter(
            title = "Quick Beef Stir Fry",
            prepTimeMinutes = 18,
            calories = 560,
            category = "Quick Dinner",
            rating = 4.9,
            isFavorite = true,
            ingredients = listOf(
                Line("Beef strips", 350.0, "g"),
                Line("Broccoli head, cut into florets", 1.0),
                Line("Low-sodium soy sauce", 3.0, "tbsp"),
                Line("Fresh ginger, grated", 1.0, "tbsp"),
                Line("Garlic cloves, minced", 2.0),
                Line("Sesame oil", 1.0, "tbsp"),
                Line("Cornstarch", 1.0, "tsp")
            ),
            steps = listOf(
                "Whisk soy sauce, minced garlic, ginger, and cornstarch with 2 tbsp water in a small bowl.",
                "Heat sesame oil in a wok or large pan until smoking hot. Sear beef strips for 2-3 minutes, then remove to a plate.",
                "Add broccoli florets with a splash of water, cover skillet, and steam for 3 minutes until tender-crisp.",
                "Return beef to the pan, pour over sauce, and stir-fry for 1-2 minutes until sauce thickens and glazes everything evenly."
            )
        )
    )

    /**
     * The starter recipes as database rows, with new ids from [newId].
     *
     * They are marked pending, so the first sync uploads them to the user's account (PR #80):
     * a known account on a new phone then downloads them like any other recipe. Starter
     * favorites are pending too, so they reach the favorites table (#59).
     */
    fun asEntities(
        updatedAt: Long,
        newId: () -> String = { UUID.randomUUID().toString() }
    ): List<RecipeWithIngredients> = starters.map { s ->
        val recipeId = newId()
        RecipeWithIngredients(
            recipe = RecipeEntity(
                id = recipeId,
                title = s.title,
                prepTimeMinutes = s.prepTimeMinutes,
                calories = s.calories,
                instructions = s.steps.joinToString("\n"),
                category = s.category,
                rating = s.rating,
                isFavorite = s.isFavorite,
                updatedAt = updatedAt,
                pendingSync = true,
                favoriteUpdatedAt = if (s.isFavorite) updatedAt else 0,
                favoritePending = s.isFavorite
            ),
            ingredients = s.ingredients.mapIndexed { index, line ->
                IngredientEntity(
                    id = newId(),
                    recipeId = recipeId,
                    position = index,
                    name = line.name,
                    quantity = line.quantity,
                    unit = line.unit
                )
            }
        )
    }
}
