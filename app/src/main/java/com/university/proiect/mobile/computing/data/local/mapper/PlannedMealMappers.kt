package com.university.proiect.mobile.computing.data.local.mapper

import com.university.proiect.mobile.computing.data.local.entity.PlannedMealEntity
import com.university.proiect.mobile.computing.model.PlannedMeal

fun PlannedMealEntity.toDomain(): PlannedMeal = PlannedMeal(
    id = id,
    epochDay = epochDay,
    slot = slot,
    recipeId = recipeId
)

/** [updatedAt] is passed in so callers (and tests) control the clock. */
fun PlannedMeal.toEntity(updatedAt: Long, pendingSync: Boolean = false): PlannedMealEntity =
    PlannedMealEntity(
        id = id,
        epochDay = epochDay,
        slot = slot,
        recipeId = recipeId,
        updatedAt = updatedAt,
        pendingSync = pendingSync
    )
