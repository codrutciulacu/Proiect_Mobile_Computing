package com.university.proiect.mobile.computing.data.sync

import com.university.proiect.mobile.computing.data.remote.FavoriteRemoteDataSource
import com.university.proiect.mobile.computing.data.remote.MealPlanRemoteDataSource
import com.university.proiect.mobile.computing.data.remote.RecipeRemoteDataSource
import com.university.proiect.mobile.computing.data.remote.RemoteError
import com.university.proiect.mobile.computing.data.remote.RemoteFavorite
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
        val meals: MutableList<PendingMeal> = mutableListOf(),
        val favorites: MutableList<PendingFavorite> = mutableListOf()
    ) : PendingChangeStore {
        /** Ids edited again during the upload: markSynced returns false for them. */
        val editedDuringUpload = mutableSetOf<String>()
        val synced = mutableListOf<String>()

        override suspend fun pendingRecipes() = recipes.toList()
        override suspend fun pendingMeals() = meals.toList()
        override suspend fun pendingFavorites() = favorites.toList()
        override suspend fun markRecipeSynced(id: String, version: Long) = markSynced(id)
        override suspend fun markMealSynced(id: String, version: Long) = markSynced(id)
        override suspend fun markFavoriteSynced(recipeId: String, version: Long) = markSynced("fav $recipeId")
        override fun observePendingCount(): Flow<Int> = flowOf(recipes.size + meals.size + favorites.size)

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

    private class FakeFavoriteRemote(private val log: MutableList<String>) : FavoriteRemoteDataSource {
        val answers = mutableMapOf<String, RemoteResult<UploadOutcome>>()
        val serverCopies = mutableMapOf<String, RemoteFavorite>()

        override suspend fun fetchFavoritesChangedSince(sinceMillis: Long) =
            RemoteResult.Success(serverCopies.values.toList())
        override suspend fun fetchFavorite(recipeId: String) = RemoteResult.Success(serverCopies[recipeId])
        override suspend fun upsertFavorite(recipeId: String, isFavorite: Boolean, updatedAt: Long): RemoteResult<UploadOutcome> {
            log += "favorite $recipeId=$isFavorite"
            return answers[recipeId] ?: RemoteResult.Success(UploadOutcome.SAVED)
        }
    }

    private class FakeServerCopyWriter : ServerCopyWriter {
        val appliedRecipes = mutableListOf<RemoteRecipe>()
        val appliedMeals = mutableListOf<RemoteMeal>()
        val appliedFavorites = mutableListOf<RemoteFavorite>()
        override suspend fun applyRecipe(remote: RemoteRecipe, expectedLocalVersion: Long): Boolean {
            appliedRecipes += remote
            return true
        }
        override suspend fun applyMeal(remote: RemoteMeal, expectedLocalVersion: Long): Boolean {
            appliedMeals += remote
            return true
        }
        override suspend fun applyFavorite(remote: RemoteFavorite, expectedLocalVersion: Long): Boolean {
            appliedFavorites += remote
            return true
        }
    }

    // ---------- Helpers ----------

    private val store = FakeStore()
    private val recipeRemote = FakeRecipeRemote()
    private val mealRemote = FakeMealRemote(recipeRemote.calls)
    private val favoriteRemote = FakeFavoriteRemote(recipeRemote.calls)
    private val writer = FakeServerCopyWriter()
    private val uploader = PendingChangeUploader(store, recipeRemote, mealRemote, favoriteRemote, writer)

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

    // ---------- Favorites (#59) ----------

    @Test
    fun favoritesAreUploadedAfterRecipesAndMarkedSynced() = runTest {
        store.favorites += PendingFavorite("r1", isFavorite = true, version = 1_000)
        store.recipes += pendingRecipe("r1")

        val report = uploader.uploadAll()

        assertEquals(listOf("upsert r1", "favorite r1=true"), recipeRemote.calls)
        assertEquals(listOf("r1", "fav r1"), store.synced)
        assertEquals(2, report.uploaded)
    }

    @Test
    fun unmarkIsUploadedAsFalse() = runTest {
        store.favorites += PendingFavorite("r1", isFavorite = false, version = 1_000)

        uploader.uploadAll()

        assertEquals(listOf("favorite r1=false"), recipeRemote.calls)
    }

    @Test
    fun whenServerHasANewerFavoriteItGoesIntoRoom() = runTest {
        store.favorites += PendingFavorite("r1", isFavorite = true, version = 1_000)
        favoriteRemote.answers["r1"] = RemoteResult.Success(UploadOutcome.SERVER_IS_NEWER)
        val serverCopy = RemoteFavorite("r1", isFavorite = false, updatedAt = 2_000)
        favoriteRemote.serverCopies["r1"] = serverCopy

        val report = uploader.uploadAll()

        assertEquals(listOf(serverCopy), writer.appliedFavorites)
        assertEquals(1, report.serverWon)
    }

    @Test
    fun favoriteOfARecipeNotOnTheServerYetIsRetried() = runTest {
        store.favorites += PendingFavorite("starter-1", isFavorite = true, version = 1_000)
        favoriteRemote.answers["starter-1"] = failure(RemoteError.MissingReference)

        val report = uploader.uploadAll()

        assertTrue(store.synced.isEmpty())
        assertEquals(1, report.retryLater)
        assertEquals(UploadRunOutcome.RETRY, report.outcome)
    }

    @Test
    fun favoriteOfARefusedRecipeIsNotRetriedForever() = runTest {
        store.recipes += pendingRecipe("r1")
        store.favorites += PendingFavorite("r1", isFavorite = true, version = 1_000)
        recipeRemote.answers["r1"] = failure(RemoteError.Forbidden)
        favoriteRemote.answers["r1"] = failure(RemoteError.MissingReference)

        val report = uploader.uploadAll()

        assertEquals(2, report.failed)
        assertEquals(0, report.retryLater)
    }

    @Test
    fun favoriteTappedAgainDuringUploadStaysPending() = runTest {
        store.favorites += PendingFavorite("r1", isFavorite = true, version = 1_000)
        store.editedDuringUpload += "fav r1"

        val report = uploader.uploadAll()

        assertEquals(1, report.changedDuringUpload)
    }
}
