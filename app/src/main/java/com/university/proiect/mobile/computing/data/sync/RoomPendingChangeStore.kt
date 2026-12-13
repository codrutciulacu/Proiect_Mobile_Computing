package com.university.proiect.mobile.computing.data.sync

import com.university.proiect.mobile.computing.data.local.dao.MealPlanDao
import com.university.proiect.mobile.computing.data.local.dao.RecipeDao
import com.university.proiect.mobile.computing.data.local.mapper.toDomain
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

/** [PendingChangeStore] backed by the pending_sync / updated_at columns in Room. */
class RoomPendingChangeStore(
    private val recipeDao: RecipeDao,
    private val mealPlanDao: MealPlanDao,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) : PendingChangeStore {

    override suspend fun pendingRecipes(): List<PendingRecipe> = withContext(dispatcher) {
        recipeDao.getPending().map { row ->
            PendingRecipe(
                id = row.recipe.id,
                version = row.recipe.updatedAt,
                recipe = if (row.recipe.isDeleted) null else row.toDomain()
            )
        }
    }

    override suspend fun pendingMeals(): List<PendingMeal> = withContext(dispatcher) {
        mealPlanDao.getPending().map { row ->
            PendingMeal(
                id = row.id,
                version = row.updatedAt,
                meal = if (row.isDeleted) null else row.toDomain()
            )
        }
    }

    override suspend fun pendingFavorites(): List<PendingFavorite> = withContext(dispatcher) {
        recipeDao.getPendingFavorites().map {
            PendingFavorite(recipeId = it.recipeId, isFavorite = it.isFavorite, version = it.updatedAt)
        }
    }

    override suspend fun markRecipeSynced(id: String, version: Long): Boolean =
        withContext(dispatcher) { recipeDao.markSynced(id, version) }

    override suspend fun markMealSynced(id: String, version: Long): Boolean =
        withContext(dispatcher) { mealPlanDao.markSynced(id, version) }

    override suspend fun markFavoriteSynced(recipeId: String, version: Long): Boolean =
        withContext(dispatcher) { recipeDao.markFavoriteSynced(recipeId, version) }

    override fun observePendingCount(): Flow<Int> =
        combine(
            recipeDao.observePendingCount(),
            mealPlanDao.observePendingCount(),
            recipeDao.observePendingFavoriteCount()
        ) { recipes, meals, favorites -> recipes + meals + favorites }
            .distinctUntilChanged()
}
