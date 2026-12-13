package com.university.proiect.mobile.computing.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A row of the Supabase `favorites` table (#59), named as in docs/backend-contract.md. */
@Serializable
data class FavoriteDto(
    @SerialName("recipe_id") val recipeId: String,
    @SerialName("is_favorite") val isFavorite: Boolean,
    @SerialName("updated_at") val updatedAt: Long,
    @SerialName("user_id") val userId: String? = null
)
