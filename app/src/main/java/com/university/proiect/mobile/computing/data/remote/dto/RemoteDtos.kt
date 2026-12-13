package com.university.proiect.mobile.computing.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * Rows of the Supabase tables, named as in docs/backend-contract.md.
 * supabase-kt does not send fields that still have their default value, so owner_id is left
 * out of uploads and the server fills it with auth.uid(); is_public is never touched here.
 */

@Serializable
data class RecipeDto(
    val id: String,
    val title: String,
    @SerialName("prep_time_minutes") val prepTimeMinutes: Int,
    val calories: Int,
    /** Steps joined with a newline, as in Room. */
    val instructions: String,
    val category: String,
    val rating: Double,
    @SerialName("updated_at") val updatedAt: Long,
    @SerialName("is_deleted") val isDeleted: Boolean,
    @SerialName("owner_id") val ownerId: String? = null,
    /** Only filled when reading with `*, ingredients(*)`; never uploaded with the recipe. */
    val ingredients: List<IngredientDto>? = null
)

@Serializable
data class IngredientDto(
    val id: String,
    @SerialName("recipe_id") val recipeId: String,
    val position: Int,
    val name: String,
    val quantity: Double? = null,
    val unit: String? = null,
    @SerialName("owner_id") val ownerId: String? = null
)

@Serializable
data class MealPlanEntryDto(
    val id: String,
    @SerialName("epoch_day") val epochDay: Long,
    /** "BREAKFAST", "LUNCH" or "DINNER" (MealSlot names). */
    val slot: String,
    @SerialName("recipe_id") val recipeId: String,
    @SerialName("updated_at") val updatedAt: Long,
    @SerialName("is_deleted") val isDeleted: Boolean,
    @SerialName("owner_id") val ownerId: String? = null
)
