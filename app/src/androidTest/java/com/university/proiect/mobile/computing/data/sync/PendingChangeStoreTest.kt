package com.university.proiect.mobile.computing.data.sync

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.university.proiect.mobile.computing.data.local.AppDatabase
import com.university.proiect.mobile.computing.data.repository.MealPlanResult
import com.university.proiect.mobile.computing.data.repository.OfflineFirstMealPlanRepository
import com.university.proiect.mobile.computing.data.repository.OfflineFirstRecipeRepository
import com.university.proiect.mobile.computing.data.seed.StarterRecipeSeeder
import com.university.proiect.mobile.computing.model.MealSlot
import com.university.proiect.mobile.computing.model.Recipe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PendingChangeStoreTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db: AppDatabase
    private lateinit var recipes: OfflineFirstRecipeRepository
    private lateinit var plan: OfflineFirstMealPlanRepository
    private lateinit var store: RoomPendingChangeStore

    /** Frozen clock: every write happens "in the same millisecond". */
    private val frozenClock = { 1_000L }

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        recipes = OfflineFirstRecipeRepository(db.recipeDao(), clock = frozenClock)
        plan = OfflineFirstMealPlanRepository(db.mealPlanDao(), clock = frozenClock, today = { 0L })
        store = RoomPendingChangeStore(db.recipeDao(), db.mealPlanDao())
    }

    @After
    fun tearDown() = db.close()

    private fun recipe(id: String, title: String = "Pasta") = Recipe(
        id = id,
        title = title,
        prepTimeMinutes = 10,
        calories = 300,
        ingredients = listOf("Water"),
        steps = listOf("Cook.")
    )

    @Test
    fun localEditIsPendingWithItsData() = runTest {
        recipes.saveRecipe(recipe("1"))

        val pending = store.pendingRecipes().single()
        assertEquals("1", pending.id)
        assertEquals(recipe("1"), pending.recipe)
        assertFalse(pending.isDeletion)
    }

    @Test
    fun everyEditGetsANewVersionEvenInTheSameMillisecond() = runTest {
        recipes.saveRecipe(recipe("1"))
        val v1 = store.pendingRecipes().single().version
        recipes.saveRecipe(recipe("1", title = "Pasta 2"))
        val v2 = store.pendingRecipes().single().version
        recipes.saveRecipe(recipe("1", title = "Pasta 3"))
        val v3 = store.pendingRecipes().single().version

        assertTrue(v1 < v2 && v2 < v3)
    }

    @Test
    fun successfulUploadClearsPending() = runTest {
        recipes.saveRecipe(recipe("1"))
        val change = store.pendingRecipes().single()

        assertTrue(store.markRecipeSynced(change.id, change.version))

        assertEquals(emptyList<PendingRecipe>(), store.pendingRecipes())
        // Still visible to the user, just no longer pending.
        assertEquals("Pasta", recipes.observeRecipe("1").first()!!.title)
    }

    @Test
    fun editDuringUploadStaysPending() = runTest {
        recipes.saveRecipe(recipe("1"))
        val uploading = store.pendingRecipes().single()

        // The user edits while the old version is being uploaded.
        recipes.saveRecipe(recipe("1", title = "Edited during upload"))

        assertFalse(store.markRecipeSynced(uploading.id, uploading.version))
        val stillPending = store.pendingRecipes().single()
        assertEquals("Edited during upload", stillPending.recipe!!.title)
    }

    @Test
    fun syncedDeletionRemovesTheRowForGood() = runTest {
        recipes.saveRecipe(recipe("1"))
        plan.assignRecipe(20_794L, MealSlot.LUNCH, "1")
        recipes.deleteRecipe("1")
        val deletion = store.pendingRecipes().single()
        assertTrue(deletion.isDeletion)

        assertTrue(store.markRecipeSynced(deletion.id, deletion.version))

        assertNull(db.recipeDao().getById("1"))
        assertEquals(0, db.mealPlanDao().getPending().size) // meal removed by CASCADE
    }

    @Test
    fun mealChangesAreTrackedTheSameWay() = runTest {
        recipes.saveRecipe(recipe("1"))
        recipes.saveRecipe(recipe("2", title = "Soup"))
        val mealId = (plan.assignRecipe(20_794L, MealSlot.LUNCH, "1") as MealPlanResult.Success).mealId
        val first = store.pendingMeals().single()

        plan.assignRecipe(20_794L, MealSlot.LUNCH, "2") // replaced during upload
        assertFalse(store.markMealSynced(mealId, first.version))

        val second = store.pendingMeals().single()
        assertEquals("2", second.meal!!.recipeId)
        assertTrue(store.markMealSynced(mealId, second.version))
        assertEquals(emptyList<PendingMeal>(), store.pendingMeals())
    }

    @Test
    fun pendingCountCoversRecipesAndMeals() = runTest {
        assertEquals(0, store.observePendingCount().first())

        recipes.saveRecipe(recipe("1"))
        plan.assignRecipe(20_794L, MealSlot.DINNER, "1")

        assertEquals(2, store.observePendingCount().first())
    }

    @Test
    fun starterRecipesArePendingUntilTheFirstUpload() = runTest {
        // Since #25 the starters get random ids and are uploaded once (PR #80).
        StarterRecipeSeeder(db.recipeDao()).seedIfEmpty()

        assertEquals(4, store.pendingRecipes().size)
    }

    @Test
    fun pendingChangesSurviveAProcessRestart() = runTest {
        // A file database closed and reopened behaves like the app being killed and restarted.
        val name = "pending-restart-test.db"
        context.deleteDatabase(name)
        try {
            val before = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
            OfflineFirstRecipeRepository(before.recipeDao()).saveRecipe(recipe("1"))
            OfflineFirstRecipeRepository(before.recipeDao()).saveRecipe(recipe("2", title = "Soup"))
            OfflineFirstRecipeRepository(before.recipeDao()).deleteRecipe("2")
            before.close()

            val after = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
            val pending = RoomPendingChangeStore(after.recipeDao(), after.mealPlanDao()).pendingRecipes()
            after.close()

            assertEquals(setOf("1", "2"), pending.map { it.id }.toSet())
            assertTrue(pending.first { it.id == "2" }.isDeletion)
        } finally {
            context.deleteDatabase(name)
        }
    }

    // ---------- Favorites (#59) ----------

    @Test
    fun favoriteIsPendingOnItsOwnWithoutTheRecipe() = runTest {
        recipes.saveRecipe(recipe("1"))
        store.markRecipeSynced("1", store.pendingRecipes().single().version)

        recipes.setFavorite("1", true)

        assertEquals(emptyList<PendingRecipe>(), store.pendingRecipes()) // recipe not re-uploaded
        val favorite = store.pendingFavorites().single()
        assertEquals("1", favorite.recipeId)
        assertTrue(favorite.isFavorite)
        assertEquals(1, store.observePendingCount().first())
    }

    @Test
    fun everyTapGetsANewFavoriteVersionEvenInTheSameMillisecond() = runTest {
        recipes.saveRecipe(recipe("1"))
        recipes.setFavorite("1", true)
        val v1 = store.pendingFavorites().single().version
        recipes.setFavorite("1", false)
        val v2 = store.pendingFavorites().single()

        assertTrue(v1 < v2.version)
        assertFalse(v2.isFavorite)
    }

    @Test
    fun favoriteTappedDuringUploadStaysPending() = runTest {
        recipes.saveRecipe(recipe("1"))
        recipes.setFavorite("1", true)
        val uploading = store.pendingFavorites().single()

        recipes.setFavorite("1", false)

        assertFalse(store.markFavoriteSynced(uploading.recipeId, uploading.version))
        val latest = store.pendingFavorites().single()
        assertTrue(store.markFavoriteSynced(latest.recipeId, latest.version))
        assertEquals(emptyList<PendingFavorite>(), store.pendingFavorites())
    }

    @Test
    fun editingTheRecipeKeepsThePendingFavorite() = runTest {
        recipes.saveRecipe(recipe("1"))
        recipes.setFavorite("1", true)

        // The edit screen saves a copy loaded before the tap (isFavorite = false).
        recipes.saveRecipe(recipe("1", title = "Edited"))

        assertTrue(store.pendingFavorites().single().isFavorite)
        assertTrue(recipes.observeRecipe("1").first()!!.isFavorite)
    }

    @Test
    fun favoriteOfADeletedRecipeIsNotUploaded() = runTest {
        recipes.saveRecipe(recipe("1"))
        recipes.setFavorite("1", true)

        recipes.deleteRecipe("1")

        assertEquals(emptyList<PendingFavorite>(), store.pendingFavorites())
    }
}
