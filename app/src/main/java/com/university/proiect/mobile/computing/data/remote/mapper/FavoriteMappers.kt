package com.university.proiect.mobile.computing.data.remote.mapper

import com.university.proiect.mobile.computing.data.remote.RemoteFavorite
import com.university.proiect.mobile.computing.data.remote.dto.FavoriteDto

/** Server row -> remote model. The user id is not kept: every row read is the user's own. */
fun FavoriteDto.toRemoteFavorite(): RemoteFavorite = RemoteFavorite(
    recipeId = recipeId,
    isFavorite = isFavorite,
    updatedAt = updatedAt
)

/** The row uploaded for a favorite of [userId]. [updatedAt] is the favorite's own version. */
fun favoriteDto(userId: String, recipeId: String, isFavorite: Boolean, updatedAt: Long): FavoriteDto =
    FavoriteDto(recipeId = recipeId, isFavorite = isFavorite, updatedAt = updatedAt, userId = userId)
