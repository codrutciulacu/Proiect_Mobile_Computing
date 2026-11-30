package com.university.proiect.mobile.computing.data.repository

import com.university.proiect.mobile.computing.data.local.dao.RecipeDao
import com.university.proiect.mobile.computing.data.local.mapper.toDomain
import com.university.proiect.mobile.computing.data.local.mapper.toEntity
import com.university.proiect.mobile.computing.data.local.mapper.toIngredientEntities
import com.university.proiect.mobile.computing.model.Recipe
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * [RecipeRepository] backed by Room.
 *
 * @param dispatcher where mapping and database work runs. Room already runs its queries
 *   off the main thread; this also moves the entity -> domain mapping there.
 * @param clock current time in epoch millis; injected so tests can control it.
 */
class OfflineFirstRecipeRepository(
    private val recipeDao: RecipeDao,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::currentTimeMillis,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() }
) : RecipeRepository {

    override fun observeRecipes(): Flow<List<Recipe>> =
        recipeDao.observeAll()
            .map { rows -> rows.map { it.toDomain() } }
            // Room re-emits on any change to the tables; skip emissions with equal content.
            .distinctUntilChanged()
            .flowOn(dispatcher)

    override fun observeRecipe(id: String): Flow<Recipe?> =
        recipeDao.observeById(id)
            .map { it?.toDomain() }
            .distinctUntilChanged()
            .flowOn(dispatcher)

    override fun observeFavorites(): Flow<List<Recipe>> =
        recipeDao.observeFavorites()
            .map { rows -> rows.map { it.toDomain() } }
            .distinctUntilChanged()
            .flowOn(dispatcher)

    override fun newRecipeId(): String = idGenerator()

    override suspend fun setFavorite(id: String, isFavorite: Boolean): Boolean =
        withContext(dispatcher) {
            recipeDao.setFavorite(id, isFavorite, updatedAt = clock()) > 0
        }

    override suspend fun saveRecipe(recipe: Recipe) = withContext(dispatcher) {
        // Local write first, marked as pending so the sync worker uploads it later.
        recipeDao.upsertWithIngredients(
            recipe = recipe.toEntity(updatedAt = clock(), pendingSync = true),
            ingredients = recipe.toIngredientEntities()
        )
    }

    override suspend fun deleteRecipe(id: String) = withContext(dispatcher) {
        recipeDao.markDeleted(id, updatedAt = clock())
    }
}
