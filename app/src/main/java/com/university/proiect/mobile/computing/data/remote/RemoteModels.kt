package com.university.proiect.mobile.computing.data.remote

import com.university.proiect.mobile.computing.model.PlannedMeal
import com.university.proiect.mobile.computing.model.Recipe

/**
 * A recipe as it is on the server, with its version. [recipe] is null when the row is
 * soft-deleted, the same shape as PendingRecipe (#24).
 *
 * The recipe always comes with isFavorite = false: favorites live in their own table (#59),
 * so the refresh into Room (#25) must keep the local is_favorite value.
 */
data class RemoteRecipe(
    val id: String,
    val updatedAt: Long,
    val recipe: Recipe?
) {
    val isDeleted: Boolean get() = recipe == null
}

/** A planned meal as it is on the server. [meal] is null when the row is soft-deleted. */
data class RemoteMeal(
    val id: String,
    val updatedAt: Long,
    val meal: PlannedMeal?
) {
    val isDeleted: Boolean get() = meal == null
}
