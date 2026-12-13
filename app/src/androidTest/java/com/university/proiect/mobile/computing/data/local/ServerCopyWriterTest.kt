package com.university.proiect.mobile.computing.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.university.proiect.mobile.computing.data.local.entity.IngredientEntity
import com.university.proiect.mobile.computing.data.local.entity.RecipeEntity
import com.university.proiect.mobile.computing.data.remote.RemoteMeal
import com.university.proiect.mobile.computing.data.remote.RemoteRecipe
import com.university.proiect.mobile.computing.data.sync.RoomServerCopyWriter
import com.university.proiect.mobile.computing.model.MealSlot
import com.university.proiect.mobile.computing.model.PlannedMeal
import com.university.proiect.mobile.computing.model.Recipe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Server copies written into Room after a conflict the server won (#26). */
@RunWith(AndroidJUnit4::class)
class ServerCopyWriterTest {

    private lateinit var db: AppDatabase
    private lateinit var writer: RoomServerCopyWriter

    private val monday = 20_794L // 2026-12-07

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        writer = RoomServerCopyWriter(db.recipeDao(), db.mealPlanDao(), Dispatchers.Unconfined)
    }

    @After
    fun tearDown() = db.close()

    /** A local recipe with a pending edit at version [version], marked as favorite. */
    private suspend fun localPendingRecipe(id: String, version: Long) {
        db.recipeDao().upsertWithIngredients(
            RecipeEntity(
                id = id, title = "Local title", prepTimeMinutes = 10, calories = 300,
                instructions = "Cook", category = "Lunch", rating = 4.0,
                isFavorite = true, updatedAt = version, pendingSync = true
            ),
            listOf(IngredientEntity(recipeId = id, position = 0, name = "Local ingredient"))
        )
    }

    private fun serverRecipe(id: String, version: Long) = RemoteRecipe(
        id = id,
        updatedAt = version,
        recipe = Recipe(
            id = id, title = "Server title", prepTimeMinutes = 20, calories = 500,
            ingredients = listOf("Server ingredient 1", "Server ingredient 2"),
            steps = listOf("Server step")
        )
    )

    @Test
    fun serverCopyReplacesLocalRecipeAndKeepsFavorite() = runTest {
        localPendingRecipe("r1", version = 1_000)

        assertTrue(writer.applyRecipe(serverRecipe("r1", version = 2_000), expectedLocalVersion = 1_000))

        val row = db.recipeDao().getById("r1")!!
        assertEquals("Server title", row.recipe.title)
        assertEquals(2_000L, row.recipe.updatedAt)
        assertFalse(row.recipe.pendingSync)
        assertTrue(row.recipe.isFavorite)
        assertEquals(
            listOf("Server ingredient 1", "Server ingredient 2"),
            row.ingredients.sortedBy { it.position }.map { it.name }
        )
    }

    @Test
    fun editMadeDuringUploadIsNotOverwritten() = runTest {
        localPendingRecipe("r1", version = 1_500) // the user edited again after we read 1_000

        assertFalse(writer.applyRecipe(serverRecipe("r1", version = 2_000), expectedLocalVersion = 1_000))

        val row = db.recipeDao().getById("r1")!!
        assertEquals("Local title", row.recipe.title)
        assertTrue(row.recipe.pendingSync)
    }

    @Test
    fun recipeDeletedOnServerIsRemovedLocally() = runTest {
        localPendingRecipe("r1", version = 1_000)

        assertTrue(writer.applyRecipe(RemoteRecipe("r1", updatedAt = 2_000, recipe = null), expectedLocalVersion = 1_000))

        assertNull(db.recipeDao().getById("r1"))
    }

    @Test
    fun serverMealReplacesLocalMealAndTakesItsSlot() = runTest {
        localPendingRecipe("r1", version = 1)
        localPendingRecipe("r2", version = 1)
        val dao = db.mealPlanDao()
        dao.assign(monday, MealSlot.LUNCH, "r1", newId = "m1", updatedAt = 1_000)
        dao.assign(monday, MealSlot.DINNER, "r1", newId = "m2", updatedAt = 1_000)

        // On the server, m1 was moved to dinner with recipe r2.
        val remote = RemoteMeal(
            id = "m1",
            updatedAt = 2_000,
            meal = PlannedMeal(id = "m1", epochDay = monday, slot = MealSlot.DINNER, recipeId = "r2")
        )
        assertTrue(writer.applyMeal(remote, expectedLocalVersion = 1_000))

        val m1 = dao.getById("m1")!!
        assertEquals(MealSlot.DINNER, m1.slot)
        assertEquals("r2", m1.recipeId)
        assertFalse(m1.pendingSync)
        assertNull(dao.getById("m2"))
        assertNull(dao.getSlot(monday, MealSlot.LUNCH))
    }

    @Test
    fun serverMealWithUnknownRecipeIsNotApplied() = runTest {
        localPendingRecipe("r1", version = 1)
        db.mealPlanDao().assign(monday, MealSlot.LUNCH, "r1", newId = "m1", updatedAt = 1_000)

        val remote = RemoteMeal(
            id = "m1",
            updatedAt = 2_000,
            meal = PlannedMeal(id = "m1", epochDay = monday, slot = MealSlot.LUNCH, recipeId = "not-downloaded")
        )
        assertFalse(writer.applyMeal(remote, expectedLocalVersion = 1_000))
        assertEquals("r1", db.mealPlanDao().getById("m1")!!.recipeId)
    }
}
