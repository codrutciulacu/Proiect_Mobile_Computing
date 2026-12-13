package com.university.proiect.mobile.computing.data.remote

/**
 * One row of the signed-in user's `favorites` table (#59): the recipe, whether it is marked,
 * and the version of that mark (epoch millis, set by the phone that made it).
 * An unmarked favorite is kept as a row with [isFavorite] = false, so the unmark syncs too.
 */
data class RemoteFavorite(
    val recipeId: String,
    val isFavorite: Boolean,
    val updatedAt: Long
)
