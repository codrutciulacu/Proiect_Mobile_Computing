package com.university.proiect.mobile.computing.data.sync

import com.university.proiect.mobile.computing.data.local.dao.MealPlanDao
import com.university.proiect.mobile.computing.data.local.dao.RecipeDao
import com.university.proiect.mobile.computing.data.local.mapper.toEntity
import com.university.proiect.mobile.computing.data.local.mapper.toIngredientEntities
import com.university.proiect.mobile.computing.data.remote.RemoteFavorite
import com.university.proiect.mobile.computing.data.remote.RemoteMeal
import com.university.proiect.mobile.computing.data.remote.RemoteRecipe
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Writes the server copy of a row into Room when the server won a conflict (#26).
 *
 * Kept as an interface so the uploader can be tested with a fake, without Room.
 */
interface ServerCopyWriter {

    /**
     * Replaces the local recipe with [remote].
     * @return false if the local row changed after [expectedLocalVersion] (it stays pending).
     */
    suspend fun applyRecipe(remote: RemoteRecipe, expectedLocalVersion: Long): Boolean

    /**
     * Replaces the local planned meal with [remote].
     * @return false if the local row changed after [expectedLocalVersion] (it stays pending)
     * or the meal's recipe is not in Room yet.
     */
    suspend fun applyMeal(remote: RemoteMeal, expectedLocalVersion: Long): Boolean

    /**
     * Writes the server's favorite flag for [RemoteFavorite.recipeId] (#59).
     * @return false if the favorite changed locally after [expectedLocalVersion] (it stays pending).
     */
    suspend fun applyFavorite(remote: RemoteFavorite, expectedLocalVersion: Long): Boolean
}

/** [ServerCopyWriter] backed by the Room DAOs. */
class RoomServerCopyWriter(
    private val recipeDao: RecipeDao,
    private val mealPlanDao: MealPlanDao,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) : ServerCopyWriter {

    override suspend fun applyRecipe(remote: RemoteRecipe, expectedLocalVersion: Long): Boolean =
        withContext(dispatcher) {
            recipeDao.replaceWithServerCopy(
                id = remote.id,
                expectedLocalVersion = expectedLocalVersion,
                serverCopy = remote.recipe?.toEntity(updatedAt = remote.updatedAt),
                serverIngredients = remote.recipe?.toIngredientEntities().orEmpty()
            )
        }

    override suspend fun applyMeal(remote: RemoteMeal, expectedLocalVersion: Long): Boolean =
        withContext(dispatcher) {
            mealPlanDao.replaceWithServerCopy(
                id = remote.id,
                expectedLocalVersion = expectedLocalVersion,
                serverCopy = remote.meal?.toEntity(updatedAt = remote.updatedAt)
            )
        }

    override suspend fun applyFavorite(remote: RemoteFavorite, expectedLocalVersion: Long): Boolean =
        withContext(dispatcher) {
            recipeDao.replaceFavoriteWithServerCopy(
                id = remote.recipeId,
                expectedLocalVersion = expectedLocalVersion,
                isFavorite = remote.isFavorite,
                serverVersion = remote.updatedAt
            ) > 0
        }
}
