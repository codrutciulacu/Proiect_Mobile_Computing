package com.university.proiect.mobile.computing.data.local.entity

import androidx.room.ColumnInfo

/**
 * The favorite columns of one recipe row (#59): whether it is a favorite, the version of that
 * flag and whether the change still has to be uploaded. Read without the rest of the recipe.
 */
data class FavoriteState(
    @ColumnInfo(name = "id") val recipeId: String,
    @ColumnInfo(name = "is_favorite") val isFavorite: Boolean,
    @ColumnInfo(name = "favorite_updated_at") val updatedAt: Long,
    @ColumnInfo(name = "favorite_pending") val pending: Boolean
)
