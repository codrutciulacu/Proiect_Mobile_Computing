package com.university.proiect.mobile.computing.data.sync

import com.university.proiect.mobile.computing.data.remote.MealPlanRemoteDataSource
import com.university.proiect.mobile.computing.data.remote.RecipeRemoteDataSource
import com.university.proiect.mobile.computing.data.remote.RemoteError
import com.university.proiect.mobile.computing.data.remote.RemoteMeal
import com.university.proiect.mobile.computing.data.remote.RemoteRecipe
import com.university.proiect.mobile.computing.data.remote.RemoteResult
import com.university.proiect.mobile.computing.data.remote.UploadOutcome
import com.university.proiect.mobile.computing.model.MealSlot
import com.university.proiect.mobile.computing.model.PlannedMeal
import com.university.proiect.mobile.computing.model.Recipe
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** The download side of #25, with fake data sources and a fake Room writer. */
class RemoteDataRefreshTest {

    private val recipe = RemoteRecipe(
        id = "r1",
        updatedAt = 100,
        recipe = Recipe(
            id = "r1", title = "Pasta", prepTimeMinutes = 10, calories = 400,
            ingredients = listOf("Spaghetti"), steps = listOf("Boil")
        )
    )
    private val meal = RemoteMeal("m1", 100, PlannedMeal("m1", 20_794L, MealSlot.LUNCH, "r1"))

    private val recipes = FakeRecipes()
    private val meals = FakeMeals()
    private val written = mutableListOf<Pair<List<RemoteRecipe>, List<RemoteMeal>>>()
    private val refresh = RemoteDataRefresh(recipes, meals) { r, m ->
        written += r to m
        RefreshSummary(r.size, m.size)
    }

    @Test
    fun downloadsEverythingAndWritesBothListsTogether() = runTest {
        recipes.answer = RemoteResult.Success(listOf(recipe))
        meals.answer = RemoteResult.Success(listOf(meal))

        val summary = refresh.refresh()

        assertEquals(RefreshSummary(1, 1), summary)
        assertEquals(listOf(listOf(recipe) to listOf(meal)), written)
        // Full download every time: updated_at comes from the phones' clocks (see the class doc).
        assertEquals(listOf(0L), recipes.sinceAsked)
        assertEquals(listOf(0L), meals.sinceAsked)
    }

    @Test
    fun failedRecipeDownload_throwsAndWritesNothing() = runTest {
        recipes.answer = RemoteResult.Failure(RemoteError.NoNetwork)

        val error = refreshError()

        assertSame(RemoteError.NoNetwork, error.error)
        assertTrue(written.isEmpty())
        assertTrue(meals.sinceAsked.isEmpty()) // no point asking for the plan
    }

    @Test
    fun failedMealDownload_throwsAndKeepsTheRecipesOutOfRoomToo() = runTest {
        // Recipes downloaded fine, but nothing is written: Room keeps one consistent copy.
        recipes.answer = RemoteResult.Success(listOf(recipe))
        meals.answer = RemoteResult.Failure(RemoteError.Server(503))

        val error = refreshError()

        assertEquals(RemoteError.Server(503), error.error)
        assertTrue(written.isEmpty())
    }

    @Test
    fun refreshFromRemote_isTheSameRun() = runTest {
        // The entry point used by AccountDataSetup and SyncRunner (#27).
        recipes.answer = RemoteResult.Success(listOf(recipe))
        meals.answer = RemoteResult.Success(emptyList())

        refresh.refreshFromRemote()

        assertEquals(1, written.size)
    }

    private suspend fun refreshError(): RemoteRefreshException {
        try {
            refresh.refresh()
        } catch (e: RemoteRefreshException) {
            return e
        }
        fail("Expected RemoteRefreshException")
        throw IllegalStateException()
    }

    private class FakeRecipes : RecipeRemoteDataSource {
        var answer: RemoteResult<List<RemoteRecipe>> = RemoteResult.Success(emptyList())
        val sinceAsked = mutableListOf<Long>()

        override suspend fun fetchRecipesChangedSince(sinceMillis: Long): RemoteResult<List<RemoteRecipe>> {
            sinceAsked += sinceMillis
            return answer
        }
        override suspend fun fetchRecipe(id: String): RemoteResult<RemoteRecipe?> = error("not used")
        override suspend fun upsertRecipe(recipe: Recipe, updatedAt: Long): RemoteResult<UploadOutcome> = error("not used")
        override suspend fun deleteRecipe(id: String, updatedAt: Long): RemoteResult<UploadOutcome> = error("not used")
    }

    private class FakeMeals : MealPlanRemoteDataSource {
        var answer: RemoteResult<List<RemoteMeal>> = RemoteResult.Success(emptyList())
        val sinceAsked = mutableListOf<Long>()

        override suspend fun fetchMealsChangedSince(sinceMillis: Long): RemoteResult<List<RemoteMeal>> {
            sinceAsked += sinceMillis
            return answer
        }
        override suspend fun fetchMeal(id: String): RemoteResult<RemoteMeal?> = error("not used")
        override suspend fun upsertMeal(meal: PlannedMeal, updatedAt: Long): RemoteResult<UploadOutcome> = error("not used")
        override suspend fun deleteMeal(id: String, updatedAt: Long): RemoteResult<UploadOutcome> = error("not used")
    }
}
