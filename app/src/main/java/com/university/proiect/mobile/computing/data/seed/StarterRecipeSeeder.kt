package com.university.proiect.mobile.computing.data.seed

import com.university.proiect.mobile.computing.data.local.dao.RecipeDao

/**
 * Fills an empty database with [StarterRecipes].
 *
 * Safe to call on every app start:
 * - does nothing if any recipe row exists (including recipes the user deleted),
 * - never updates existing rows, so user edits are not overwritten.
 *
 * The starter ids are random (#25), so it is this empty-table check, not the ids, that keeps a
 * second call from adding the recipes twice.
 */
class StarterRecipeSeeder(
    private val recipeDao: RecipeDao,
    private val clock: () -> Long = System::currentTimeMillis
) {
    /** @return true if the starter recipes were inserted by this call. */
    suspend fun seedIfEmpty(): Boolean =
        recipeDao.insertAllIfEmpty(StarterRecipes.asEntities(updatedAt = clock()))
}
