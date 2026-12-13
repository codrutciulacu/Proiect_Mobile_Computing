package com.university.proiect.mobile.computing.data.repository

import com.university.proiect.mobile.computing.data.local.dao.MealPlanDao
import com.university.proiect.mobile.computing.data.local.dao.MoveOutcome
import com.university.proiect.mobile.computing.data.local.dao.RecipeDao
import com.university.proiect.mobile.computing.data.local.entity.FavoriteState
import com.university.proiect.mobile.computing.data.local.entity.IngredientEntity
import com.university.proiect.mobile.computing.data.local.entity.PlannedMealEntity
import com.university.proiect.mobile.computing.data.local.entity.PlannedMealWithRecipe
import com.university.proiect.mobile.computing.data.local.entity.RecipeEntity
import com.university.proiect.mobile.computing.data.local.entity.RecipeWithIngredients
import com.university.proiect.mobile.computing.data.local.entity.RowSyncState
import com.university.proiect.mobile.computing.model.MealSlot
import com.university.proiect.mobile.computing.model.Recipe
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * #28: every local write asks for a sync exactly once; an action that was rejected, and so
 * changed nothing, does not.
 */
class RepositorySyncRequestTest {

    private val dispatcher = StandardTestDispatcher()
    private var syncRequests = 0
    private val countSyncRequest: () -> Unit = { syncRequests++ }

    private fun test(block: suspend TestScope.() -> Unit) = runTest(dispatcher) { block() }

    // ---------- Recipes ----------

    private val recipeDao = WriteOnlyRecipeDao()
    private val recipes = OfflineFirstRecipeRepository(
        recipeDao, dispatcher, clock = { 1_000L }, requestSync = countSyncRequest
    )

    private val recipe = Recipe(
        id = "r1", title = "Soup", prepTimeMinutes = 10, calories = 200,
        ingredients = listOf("water"), steps = listOf("boil")
    )

    @Test
    fun savingARecipeRequestsOneSync() = test {
        recipes.saveRecipe(recipe)
        assertEquals(1, recipeDao.upserts)
        assertEquals(1, syncRequests)
    }

    @Test
    fun deletingARecipeRequestsOneSync() = test {
        recipes.deleteRecipe("r1")
        assertEquals(1, syncRequests)
    }

    @Test
    fun favoritingARecipeRequestsOneSync() = test {
        recipeDao.favoriteRowsChanged = 1
        recipes.setFavorite("r1", true)
        assertEquals(1, syncRequests)
    }

    @Test
    fun favoritingAMissingRecipeDoesNotRequestASync() = test {
        recipeDao.favoriteRowsChanged = 0
        recipes.setFavorite("missing", true)
        assertEquals(0, syncRequests)
    }

    // ---------- Meal plan ----------

    private val mealDao = FakeMealPlanDao()
    private val meals = OfflineFirstMealPlanRepository(
        mealDao, dispatcher, clock = { 1_000L }, idGenerator = { "new" },
        today = { TODAY }, requestSync = countSyncRequest
    )

    @Test
    fun assigningARecipeRequestsOneSync() = test {
        val result = meals.assignRecipe(TODAY, MealSlot.entries.first(), "r1")
        assertEquals(MealPlanResult.Success("new"), result)
        assertEquals(1, syncRequests)
    }

    @Test
    fun assigningToADayInThePastDoesNotRequestASync() = test {
        val result = meals.assignRecipe(TODAY - 1, MealSlot.entries.first(), "r1")
        assertEquals(MealPlanResult.DayInPast, result)
        assertEquals(0, syncRequests)
    }

    @Test
    fun assigningADeletedRecipeDoesNotRequestASync() = test {
        mealDao.recipeAvailable = false
        assertEquals(MealPlanResult.RecipeNotFound, meals.assignRecipe(TODAY, MealSlot.entries.first(), "r1"))
        assertEquals(0, syncRequests)
    }

    @Test
    fun movingAMealRequestsOneSync() = test {
        mealDao.moveOutcome = MoveOutcome.Moved("m2")
        assertEquals(MealPlanResult.Success("m2"), meals.moveMeal("m1", TODAY, MealSlot.entries.first()))
        assertEquals(1, syncRequests)
    }

    @Test
    fun movingToAnOccupiedSlotOrThePastDoesNotRequestASync() = test {
        mealDao.moveOutcome = MoveOutcome.TargetOccupied
        assertEquals(MealPlanResult.SlotOccupied, meals.moveMeal("m1", TODAY, MealSlot.entries.first()))
        assertEquals(MealPlanResult.DayInPast, meals.moveMeal("m1", TODAY - 1, MealSlot.entries.first()))
        assertEquals(0, syncRequests)
    }

    @Test
    fun removingAMealRequestsOneSync() = test {
        mealDao.deletedRows = 1
        assertEquals(MealPlanResult.Success("m1"), meals.removeMeal("m1"))
        assertEquals(1, syncRequests)
    }

    @Test
    fun removingAMissingMealDoesNotRequestASync() = test {
        mealDao.deletedRows = 0
        assertEquals(MealPlanResult.MealNotFound, meals.removeMeal("m1"))
        assertEquals(0, syncRequests)
    }

    private companion object {
        const val TODAY = 20_000L
    }
}

/** Only the writes the repository calls; every other query is not needed here. */
private class WriteOnlyRecipeDao : RecipeDao() {
    var upserts = 0
    var favoriteRowsChanged = 1

    override suspend fun upsertWithIngredients(recipe: RecipeEntity, ingredients: List<IngredientEntity>) {
        upserts++
    }
    override suspend fun setFavorite(id: String, isFavorite: Boolean, updatedAt: Long): Int = favoriteRowsChanged
    override suspend fun markDeleted(id: String, updatedAt: Long) = Unit

    override fun observeAll(): Flow<List<RecipeWithIngredients>> = unused()
    override fun observeById(id: String): Flow<RecipeWithIngredients?> = unused()
    override fun search(pattern: String, category: String?): Flow<List<RecipeWithIngredients>> = unused()
    override fun observeCategories(): Flow<List<String>> = unused()
    override fun observeFavorites(): Flow<List<RecipeWithIngredients>> = unused()
    override suspend fun getById(id: String): RecipeWithIngredients? = unused()
    override suspend fun count(): Int = unused()
    override suspend fun getUpdatedAt(id: String): Long? = unused()
    override suspend fun getPending(): List<RecipeWithIngredients> = unused()
    override fun observePendingCount(): Flow<Int> = unused()
    override suspend fun clearPending(id: String, version: Long): Int = unused()
    override suspend fun deleteSyncedTombstone(id: String, version: Long): Int = unused()
    override suspend fun upsertRecipe(recipe: RecipeEntity) = unused()
    override suspend fun insertIngredients(ingredients: List<IngredientEntity>) = unused()
    override suspend fun deleteIngredientsFor(recipeId: String) = unused()
    override suspend fun deleteById(id: String) = unused()
    override suspend fun getFavoriteState(id: String): FavoriteState? = unused()
    override suspend fun getSyncState(id: String): RowSyncState? = unused()
    override suspend fun getPendingFavorites(): List<FavoriteState> = unused()
    override fun observePendingFavoriteCount(): Flow<Int> = unused()
    override suspend fun clearFavoritePending(id: String, version: Long): Int = unused()
    override suspend fun replaceFavoriteWithServerCopy(
        id: String, expectedLocalVersion: Long, isFavorite: Boolean, serverVersion: Long
    ): Int = unused()
    override suspend fun applyDownloadedFavorite(id: String, isFavorite: Boolean, serverVersion: Long): Int = unused()
}

/** Planner DAO whose answers each test sets. */
private class FakeMealPlanDao : MealPlanDao() {
    var recipeAvailable = true
    var moveOutcome: MoveOutcome = MoveOutcome.SourceMissing
    var deletedRows = 1

    override suspend fun isRecipeAvailable(recipeId: String): Boolean = recipeAvailable
    override suspend fun assign(day: Long, slot: MealSlot, recipeId: String, newId: String, updatedAt: Long): String = newId
    override suspend fun move(mealId: String, toDay: Long, toSlot: MealSlot, newId: String, updatedAt: Long): MoveOutcome =
        moveOutcome
    override suspend fun markDeleted(id: String, updatedAt: Long): Int = deletedRows

    override fun observeRange(startDay: Long, endDay: Long): Flow<List<PlannedMealWithRecipe>> = unused()
    override fun observeSlot(day: Long, slot: MealSlot): Flow<PlannedMealWithRecipe?> = unused()
    override suspend fun getSlot(day: Long, slot: MealSlot): PlannedMealEntity? = unused()
    override suspend fun getById(id: String): PlannedMealEntity? = unused()
    override suspend fun insert(meal: PlannedMealEntity) = unused()
    override suspend fun setRecipe(id: String, recipeId: String, updatedAt: Long) = unused()
    override suspend fun getPending(): List<PlannedMealEntity> = unused()
    override fun observePendingCount(): Flow<Int> = unused()
    override suspend fun clearPending(id: String, version: Long): Int = unused()
    override suspend fun deleteSyncedTombstone(id: String, version: Long): Int = unused()
    override suspend fun deleteById(id: String) = unused()
    override suspend fun getUpdatedAt(id: String): Long? = unused()
    override suspend fun recipeRowExists(recipeId: String): Boolean = unused()
    override suspend fun upsertMeal(meal: PlannedMealEntity) = unused()
    override suspend fun getSyncState(id: String): RowSyncState? = unused()
}

private fun unused(): Nothing = throw UnsupportedOperationException("not used by this test")
