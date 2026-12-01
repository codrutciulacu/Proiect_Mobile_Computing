package com.university.proiect.mobile.computing.data.local.entity

import androidx.room.Embedded
import androidx.room.Relation

/**
 * A planned meal together with its recipe, so the planner can show titles without a
 * second query per slot.
 */
data class PlannedMealWithRecipe(
    @Embedded
    val meal: PlannedMealEntity,
    @Relation(
        entity = RecipeEntity::class,
        parentColumn = "recipe_id",
        entityColumn = "id"
    )
    val recipe: RecipeWithIngredients
)
