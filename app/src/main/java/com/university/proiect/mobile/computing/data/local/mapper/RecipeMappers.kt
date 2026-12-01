package com.university.proiect.mobile.computing.data.local.mapper

import com.university.proiect.mobile.computing.data.local.entity.IngredientEntity
import com.university.proiect.mobile.computing.data.local.entity.RecipeEntity
import com.university.proiect.mobile.computing.data.local.entity.RecipeWithIngredients
import com.university.proiect.mobile.computing.model.Recipe

private const val STEP_SEPARATOR = "\n"

/**
 * Room rows -> domain model.
 *
 * Reviews are not stored in these tables (they are cached separately, see #62), so the
 * domain recipe is returned without them.
 */
fun RecipeWithIngredients.toDomain(): Recipe = Recipe(
    id = recipe.id,
    title = recipe.title,
    prepTimeMinutes = recipe.prepTimeMinutes,
    calories = recipe.calories,
    ingredients = ingredients.sortedBy { it.position }.map { it.toDisplayText() },
    steps = recipe.instructions.split(STEP_SEPARATOR).filter { it.isNotBlank() },
    isFavorite = recipe.isFavorite,
    category = recipe.category,
    rating = recipe.rating
)

/** Domain model -> recipe row. [updatedAt] is passed in so callers (and tests) control the clock. */
fun Recipe.toEntity(updatedAt: Long, pendingSync: Boolean = false): RecipeEntity = RecipeEntity(
    id = id,
    title = title,
    prepTimeMinutes = prepTimeMinutes,
    calories = calories,
    instructions = steps.joinToString(STEP_SEPARATOR) { it.replace(STEP_SEPARATOR, " ") },
    category = category,
    rating = rating,
    isFavorite = isFavorite,
    updatedAt = updatedAt,
    pendingSync = pendingSync
)

/**
 * Domain ingredient lines -> ingredient rows. The domain keeps ingredients as plain text,
 * so the whole line goes into [IngredientEntity.name] and quantity/unit stay empty.
 */
fun Recipe.toIngredientEntities(): List<IngredientEntity> =
    ingredients.mapIndexed { index, line ->
        IngredientEntity(recipeId = id, position = index, name = line)
    }

/** "250 g Spaghetti" when a structured quantity exists, otherwise just the name. */
fun IngredientEntity.toDisplayText(): String {
    if (quantity == null) return name
    val amount = if (quantity % 1.0 == 0.0) quantity.toLong().toString() else quantity.toString()
    return listOfNotNull(amount, unit, name).joinToString(" ")
}
