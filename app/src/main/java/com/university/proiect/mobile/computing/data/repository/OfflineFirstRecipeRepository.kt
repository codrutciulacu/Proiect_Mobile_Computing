package com.university.proiect.mobile.computing.data.repository

import com.university.proiect.mobile.computing.data.local.dao.RecipeDao
import com.university.proiect.mobile.computing.data.local.mapper.toDomain
import com.university.proiect.mobile.computing.data.local.mapper.toEntity
import com.university.proiect.mobile.computing.data.local.mapper.toIngredientEntities
import com.university.proiect.mobile.computing.model.Recipe
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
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
 * @param requestSync called after every local write that marks data for upload (#28); the app
 *   passes SyncWorker.enqueue. Must return at once: a write never waits for the sync.
 */
class OfflineFirstRecipeRepository(
    private val recipeDao: RecipeDao,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::currentTimeMillis,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
    private val requestSync: () -> Unit = {}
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

    override fun searchRecipes(filter: RecipeFilter): Flow<List<Recipe>> =
        recipeDao.search(pattern = filter.query.toLikePattern(), category = filter.category)
            .map { rows -> rows.map { it.toDomain() } }
            .distinctUntilChanged()
            .flowOn(dispatcher)

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeSearch(filters: Flow<RecipeFilter>): Flow<List<Recipe>> =
        filters
            .map { it.copy(query = it.query.trim()) }
            .distinctUntilChanged()
            // flatMapLatest cancels the query for the old filter as soon as a new one arrives,
            // so fast typing never shows results for an outdated query.
            .flatMapLatest { searchRecipes(it) }

    override fun observeCategories(): Flow<List<String>> =
        recipeDao.observeCategories()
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
            val changed = recipeDao.setFavorite(id, isFavorite, updatedAt = clock()) > 0
            if (changed) requestSync()
            changed
        }

    override suspend fun saveRecipe(recipe: Recipe) = withContext(dispatcher) {
        // Local write first, marked as pending so the sync worker uploads it later.
        recipeDao.upsertWithIngredients(
            recipe = recipe.toEntity(updatedAt = clock(), pendingSync = true),
            ingredients = recipe.toIngredientEntities()
        )
        requestSync()
    }

    override suspend fun deleteRecipe(id: String) = withContext(dispatcher) {
        recipeDao.markDeleted(id, updatedAt = clock())
        requestSync()
    }
}

/**
 * Turns user text into a LIKE "contains" pattern. `%` and `_` are LIKE wildcards, so they
 * are escaped: searching for "50%" must not match every title that contains "50".
 */
internal fun String.toLikePattern(): String {
    val escaped = trim()
        .replace("\\", "\\\\")
        .replace("%", "\\%")
        .replace("_", "\\_")
    return "%$escaped%"
}
