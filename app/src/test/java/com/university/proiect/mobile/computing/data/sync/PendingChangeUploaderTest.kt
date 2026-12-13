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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Upload rules of #26, with fakes instead of Room and Supabase. */
class PendingChangeUploaderTest {

    // ---------- Fakes ----------

    private class FakeStore(
        val recipes: MutableList<PendingRecipe> = mutableListOf(),
        val meals: MutableList<PendingMeal> = mutableListOf()
    ) : PendingChangeStore {
        /** Ids edited again during the upload: markSynced returns false for them. */
        val editedDuringUpload = mutableSetOf<String>()
        val synced = mutableListOf<String>()

        override suspend fun pendingRecipes() = recipes.toList()
        override suspend fun pendingMeals() = meals.toList()
        override suspend fun markRecipeSynced(id: String, version: Long) = markSynced(id)
        override suspend fun markMealSynced(id: String, version: Long) = markSynced(id)
        override fun observePendingCount(): Flow<Int> = flowOf(recipes.size + meals.size)

        private fun markSynced(id: String): Boolean {
            if (id in editedDuringUpload) return false
            synced += id
            return true
        }
    }

    private class FakeRecipeRemote : RecipeRemoteDataSource {
        /** Answer per recipe id; SAVED when not set. */
        val answers = mutableMapOf<String, RemoteResult<UploadOutcome>>()
        val serverCopies = mutableMapOf<String, RemoteRecipe>()
        val calls = mutableListOf<String>()

        override suspend fun fetchRecipesChangedSince(sinceMillis: Long) =
            RemoteResult.Success(serverCopies.values.toList())
        override suspend fun fetchRecipe(id: String) = RemoteResult.Success(serverCopies[id])
        override suspend fun upsertRecipe(recipe: Recipe, updatedAt: Long): RemoteResult<UploadOutcome> {
            calls += "upsert ${recipe.id}"
            return answers[recipe.id] ?: RemoteResult.Success(UploadOutcome.SAVED)
        }
        override suspend fun deleteRecipe(id: String, updatedAt: Long): RemoteResult<UploadOutcome> {
            calls += "delete $id"
            return answers[id] ?: RemoteResult.Success(UploadOutcome.SAVED)
        }
    }

    private class FakeMealRemote(private val log: MutableList<String>) : MealPlanRemoteDataSource {
        val answers = mutableMapOf<String, RemoteResult<UploadOutcome>>()
        val serverCopies = mutableMapOf<String, RemoteMeal>()

        override suspend fun fetchMealsChangedSince(sinceMillis: Long) =
            RemoteResult.Success(serverCopies.values.toList())
        override suspend fun fetchMeal(id: String) = RemoteResult.Success(serverCopies[id])
        override suspend fun upsertMeal(meal: PlannedMeal, updatedAt: Long): RemoteResult<UploadOutcome> {
            log += "upsert meal ${meal.id}"
            return answers[meal.id] ?: RemoteResult.Success(UploadOutcome.SAVED)
        }
        override suspend fun deleteMeal(id: String, updatedAt: Long): RemoteResult<UploadOutcome> {
            log += "delete meal $id"
            return answers[id] ?: RemoteResult.Success(UploadOutcome.SAVED)
        }
    }

    private class FakeServerCopyWriter : ServerCopyWriter {
        val appliedRecipes = mutableListOf<RemoteRecipe>()
        val appliedMeals = mutableListOf<RemoteMeal>()
        override suspend fun applyRecipe(remote: RemoteRecipe, expectedLocalVersion: Long): Boolean {
            appliedRecipes += remote
            return true
        }
        override suspend fun applyMeal(remote: RemoteMeal, expectedLocalVersion: Long): Boolean {
            appliedMeals += remote
            return true
        }
    }

    // ---------- Helpers ----------

    private val store = FakeStore()
    private val recipeRemote = FakeRecipeRemote()
    private val mealRemote = FakeMealRemote(recipeRemote.calls)
    private val writer = FakeServerCopyWriter()
    private val uploader = PendingChangeUploader(store, recipeRemote, mealRemote, writer)

    private fun recipe(id: String) = Recipe(
        id = id, title = "Recipe $id", prepTimeMinutes = 10, calories = 300,
        ingredients = listOf("Eggs"), steps = listOf("Cook")
    )

    private fun pendingRecipe(id: String, version: Long = 1_000) = PendingRecipe(id, version, recipe(id))

    private fun pendingMeal(id: String, recipeId: String, version: Long = 1_000) =
        PendingMeal(id, version, PlannedMeal(id = id, epochDay = 20_794, slot = MealSlot.LUNCH, recipeId = recipeId))

    private fun failure(error: RemoteError) = RemoteResult.Failure(error)

    // ---------- Tests ----------

    @Test
    fun savedChangesAreMarkedSynced() = runTest {
        store.recipes += pendingRecipe("r1")
        store.meals += pendingMeal("m1", recipeId = "r1")

        val report = uploader.uploadAll()

        assertEquals(listOf("r1", "m1"), store.synced)
        assertEquals(2, report.uploaded)
        assertEquals(UploadRunOutcome.SUCCESS, report.outcome)
    }

    @Test
    fun recipesAreUploadedBeforeMeals() = runTest {
        store.meals += pendingMeal("m1", recipeId = "r1")
        store.recipes += pendingRecipe("r1")

        uploader.uploadAll()

        assertEquals(listOf("upsert r1", "upsert meal m1"), recipeRemote.calls)
    }

    @Test
    fun deletionIsSentAsDelete() = runTest {
        store.recipes += PendingRecipe("r1", version = 1_000, recipe = null)

        uploader.uploadAll()

        assertEquals(listOf("delete r1"), recipeRemote.calls)
        assertEquals(listOf("r1"), store.synced)
    }

    @Test
    fun noNetworkKeepsEverythingPendingAndAsksForRetry() = runTest {
        store.recipes += listOf(pendingRecipe("r1"), pendingRecipe("r2"))
        recipeRemote.answers["r1"] = failure(RemoteError.NoNetwork)

        val report = uploader.uploadAll()

        assertTrue(store.synced.isEmpty())
        assertEquals(listOf("upsert r1"), recipeRemote.calls) // the run stopped at the first one
        assertEquals(RemoteError.NoNetwork, report.stoppedBy)
        assertEquals(UploadRunOutcome.RETRY, report.outcome)
    }

    @Test
    fun serverErrorKeepsChangePendingButOthersContinue() = runTest {
        store.recipes += listOf(pendingRecipe("r1"), pendingRecipe("r2"))
        recipeRemote.answers["r1"] = failure(RemoteError.Server(503))

        val report = uploader.uploadAll()

        assertEquals(listOf("r2"), store.synced)
        assertEquals(UploadRunOutcome.RETRY, report.outcome)
    }

    @Test
    fun refusedChangeFailsWithoutBlockingTheOthers() = runTest {
        store.recipes += listOf(pendingRecipe("r1"), pendingRecipe("r2"))
        recipeRemote.answers["r1"] = failure(RemoteError.Forbidden)

        val report = uploader.uploadAll()

        assertEquals(listOf("r2"), store.synced)
        assertEquals(1, report.failed)
        assertEquals(UploadRunOutcome.FAILURE, report.outcome)
    }

    @Test
    fun mealOfARefusedRecipeIsNotRetriedForever() = runTest {
        store.recipes += pendingRecipe("r1")
        store.meals += pendingMeal("m1", recipeId = "r1")
        recipeRemote.answers["r1"] = failure(RemoteError.Forbidden)
        mealRemote.answers["m1"] = failure(RemoteError.MissingReference)

        val report = uploader.uploadAll()

        assertEquals(2, report.failed)
        assertEquals(0, report.retryLater)
        assertEquals(UploadRunOutcome.FAILURE, report.outcome)
    }

    @Test
    fun whenServerIsNewerItsCopyGoesIntoRoom() = runTest {
        store.recipes += pendingRecipe("r1", version = 1_000)
        recipeRemote.answers["r1"] = RemoteResult.Success(UploadOutcome.SERVER_IS_NEWER)
        val serverCopy = RemoteRecipe("r1", updatedAt = 2_000, recipe = recipe("r1").copy(title = "Server"))
        recipeRemote.serverCopies["r1"] = serverCopy

        val report = uploader.uploadAll()

        assertEquals(listOf(serverCopy), writer.appliedRecipes)
        assertTrue(store.synced.isEmpty()) // the writer clears the pending flag itself
        assertEquals(1, report.serverWon)
        assertEquals(UploadRunOutcome.SUCCESS, report.outcome)
    }

    @Test
    fun whenServerIsNewerForAMealItsCopyGoesIntoRoom() = runTest {
        store.meals += pendingMeal("m1", recipeId = "r1", version = 1_000)
        mealRemote.answers["m1"] = RemoteResult.Success(UploadOutcome.SERVER_IS_NEWER)
        val serverCopy = RemoteMeal("m1", updatedAt = 1_000, meal = null) // tie: the server wins
        mealRemote.serverCopies["m1"] = serverCopy

        uploader.uploadAll()

        assertEquals(listOf(serverCopy), writer.appliedMeals)
    }

    @Test
    fun editMadeDuringUploadStaysPending() = runTest {
        store.recipes += pendingRecipe("r1")
        store.editedDuringUpload += "r1"

        val report = uploader.uploadAll()

        assertTrue(store.synced.isEmpty())
        assertEquals(1, report.changedDuringUpload)
        assertEquals(UploadRunOutcome.SUCCESS, report.outcome)
    }

    @Test
    fun sameSituationAlwaysGivesSameReport() = runTest {
        recipeRemote.answers["r2"] = failure(RemoteError.Forbidden)
        recipeRemote.answers["r3"] = RemoteResult.Success(UploadOutcome.SERVER_IS_NEWER)
        recipeRemote.serverCopies["r3"] = RemoteRecipe("r3", updatedAt = 5_000, recipe = null)
        store.recipes += listOf(pendingRecipe("r1"), pendingRecipe("r2"), pendingRecipe("r3"))

        val first = uploader.uploadAll()
        val second = uploader.uploadAll()

        assertEquals(first, second)
    }
}
