package com.university.proiect.mobile.computing.data.local.entity

import androidx.room.Embedded
import androidx.room.Relation

/** A recipe together with its ingredients, loaded by Room in one @Transaction query. */
data class RecipeWithIngredients(
    @Embedded
    val recipe: RecipeEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "recipe_id"
    )
    val ingredients: List<IngredientEntity>
)
