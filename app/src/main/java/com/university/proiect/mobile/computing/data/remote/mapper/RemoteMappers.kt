package com.university.proiect.mobile.computing.data.remote.mapper

import com.university.proiect.mobile.computing.data.remote.RemoteMeal
import com.university.proiect.mobile.computing.data.remote.RemoteRecipe
import com.university.proiect.mobile.computing.data.remote.dto.IngredientDto
import com.university.proiect.mobile.computing.data.remote.dto.MealPlanEntryDto
import com.university.proiect.mobile.computing.data.remote.dto.RecipeDto
import com.university.proiect.mobile.computing.model.MealSlot
import com.university.proiect.mobile.computing.model.PlannedMeal
import com.university.proiect.mobile.computing.model.Recipe
import java.util.UUID

private const val STEP_SEPARATOR = "\n"

/**
 * Server row -> domain. A deleted row keeps only its id and version.
 * Throws IllegalArgumentException if the row breaks a domain rule (e.g. no ingredients);
 * remoteCall turns that into RemoteError.Unknown.
 */
fun RecipeDto.toRemoteRecipe(): RemoteRecipe = RemoteRecipe(
    id = id,
    updatedAt = updatedAt,
    recipe = if (isDeleted) null else Recipe(
        id = id,
        title = title,
        prepTimeMinutes = prepTimeMinutes,
        calories = calories,
        ingredients = ingredients.orEmpty().sortedBy { it.position }.map { it.toDisplayText() },
        steps = instructions.split(STEP_SEPARATOR).filter { it.isNotBlank() },
        category = category,
        rating = rating
    )
)

/** Domain -> server row. [updatedAt] is the local version (epoch millis) used for last-write-wins. */
fun Recipe.toDto(updatedAt: Long): RecipeDto = RecipeDto(
    id = id,
    title = title,
    prepTimeMinutes = prepTimeMinutes,
    calories = calories,
    instructions = steps.joinToString(STEP_SEPARATOR) { it.replace(STEP_SEPARATOR, " ") },
    category = category,
    rating = rating,
    updatedAt = updatedAt,
    isDeleted = false
)

/**
 * The ingredient rows uploaded with a recipe. The whole list is replaced on every upload,
 * so each upload gets new ids; the domain keeps ingredients as plain text lines.
 */
fun Recipe.toIngredientDtos(newId: () -> String = { UUID.randomUUID().toString() }): List<IngredientDto> =
    ingredients.mapIndexed { index, line ->
        IngredientDto(id = newId(), recipeId = id, position = index, name = line)
    }

/** "250 g Spaghetti" when a quantity exists, otherwise just the name (same as in Room). */
fun IngredientDto.toDisplayText(): String {
    if (quantity == null) return name
    val amount = if (quantity % 1.0 == 0.0) quantity.toLong().toString() else quantity.toString()
    return listOfNotNull(amount, unit, name).joinToString(" ")
}

fun MealPlanEntryDto.toRemoteMeal(): RemoteMeal = RemoteMeal(
    id = id,
    updatedAt = updatedAt,
    meal = if (isDeleted) null else PlannedMeal(
        id = id,
        epochDay = epochDay,
        slot = MealSlot.valueOf(slot),
        recipeId = recipeId
    )
)

fun PlannedMeal.toDto(updatedAt: Long): MealPlanEntryDto = MealPlanEntryDto(
    id = id,
    epochDay = epochDay,
    slot = slot.name,
    recipeId = recipeId,
    updatedAt = updatedAt,
    isDeleted = false
)
