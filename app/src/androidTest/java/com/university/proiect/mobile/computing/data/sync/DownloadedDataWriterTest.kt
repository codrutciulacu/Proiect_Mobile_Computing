package com.university.proiect.mobile.computing.data.sync

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.university.proiect.mobile.computing.data.local.AppDatabase
import com.university.proiect.mobile.computing.data.remote.RemoteMeal
import com.university.proiect.mobile.computing.data.remote.RemoteRecipe
import com.university.proiect.mobile.computing.data.repository.OfflineFirstRecipeRepository
import com.university.proiect.mobile.computing.model.MealSlot
import com.university.proiect.mobile.computing.model.PlannedMeal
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
import java.util.UUID

/** The rules for writing downloaded rows into Room (#25). */
@RunWith(AndroidJUnit4::class)
class DownloadedDataWriterTest {

    private lateinit var db: AppDatabase
    private lateinit var writer: RoomDownloadedDataWriter

    private val monday = 20_794L // 2026-12-07

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        writer = RoomDownloadedDataWriter(db)
    }

    @After
    fun tearDown() = db.close()

    private fun serverRecipe(id: String, version: Long, title: String = "Server $id") = RemoteRecipe(
        id = id,
        updatedAt = version,
        recipe = Recipe(
            id = id, title = title, prepTimeMinutes = 10, calories = 400,
            ingredients = listOf("Spaghetti", "Salt"), steps = listOf("Boil", "Serve")
        )
    )

    private fun deletedRecipe(id: String, version: Long) = RemoteRecipe(id, version, null)

    private fun serverMeal(id: String, version: Long, day: Long = monday, slot: MealSlot = MealSlot.LUNCH, recipeId: String = "r1") =
        RemoteMeal(id, version, PlannedMeal(id, day, slot, recipeId))

    private fun deletedMeal(id: String, version: Long) = RemoteMeal(id, version, null)

    private suspend fun recipeRow(id: String) = db.recipeDao().getById(id)

    @Test
    fun newRowsAreInsertedAsSynced() = runTest {
        val summary = writer.write(listOf(serverRecipe("r1", 100)), listOf(serverMeal("m1", 100)))

        assertEquals(RefreshSummary(recipesChanged = 1, mealsChanged = 1), summary)
        val recipe = recipeRow("r1")!!
        assertEquals("Server r1", recipe.recipe.title)
        assertEquals(100L, recipe.recipe.updatedAt)
        assertFalse(recipe.recipe.pendingSync)
        assertEquals(listOf("Spaghetti", "Salt"), recipe.ingredients.sortedBy { it.position }.map { it.name })
        // Visible in the planner, and nothing waits for upload.
        assertEquals(listOf("m1"), db.mealPlanDao().observeRange(monday, monday).first().map { it.meal.id })
        assertTrue(db.recipeDao().getPending().isEmpty() && db.mealPlanDao().getPending().isEmpty())
    }

    @Test
    fun unsyncedLocalEditIsNeverOverwritten() = runTest {
        val repository = OfflineFirstRecipeRepository(db.recipeDao())
        writer.write(listOf(serverRecipe("r1", 100)), emptyList())
        repository.saveRecipe(repository.observeRecipe("r1").first()!!.copy(title = "My edit"))

        val summary = writer.write(listOf(serverRecipe("r1", 9_999_999_999_999, title = "Other phone")), emptyList())

        assertEquals(0, summary.recipesChanged)
        assertEquals("My edit", recipeRow("r1")!!.recipe.title)
        assertTrue(recipeRow("r1")!!.recipe.pendingSync) // still uploaded by the next sync run
    }

    @Test
    fun copyThatIsNotNewerIsIgnored() = runTest {
        writer.write(listOf(serverRecipe("r1", 100)), emptyList())

        val summary = writer.write(listOf(serverRecipe("r1", 100, title = "Same version")), emptyList())

        assertEquals(0, summary.recipesChanged)
        assertEquals("Server r1", recipeRow("r1")!!.recipe.title)
    }

    @Test
    fun newerCopyReplacesASyncedRecipeAndKeepsTheFavorite() = runTest {
        writer.write(listOf(serverRecipe("r1", 100)), emptyList())
        db.recipeDao().setFavorite("r1", isFavorite = true, updatedAt = 150)

        writer.write(listOf(serverRecipe("r1", 200, title = "Edited elsewhere")), emptyList())

        val row = recipeRow("r1")!!.recipe
        assertEquals("Edited elsewhere", row.title)
        assertEquals(200L, row.updatedAt)
        // Favorites are synced on their own (#59): the tap is kept and still waits for upload.
        assertTrue(row.isFavorite && row.favoritePending)
    }

    @Test
    fun recipeDeletedOnServerIsRemovedWithItsMeals() = runTest {
        writer.write(listOf(serverRecipe("r1", 100)), listOf(serverMeal("m1", 100)))

        writer.write(listOf(deletedRecipe("r1", 200)), emptyList())

        assertNull(recipeRow("r1"))
        assertNull(db.mealPlanDao().getById("m1"))
    }

    @Test
    fun deletionOfAnUnknownRecipeChangesNothing() = runTest {
        val summary = writer.write(listOf(deletedRecipe("gone", 100)), listOf(deletedMeal("gone-meal", 100)))

        assertEquals(RefreshSummary(0, 0), summary)
        assertEquals(0, db.recipeDao().count())
    }

    @Test
    fun mealWhoseRecipeIsNotInRoomIsSkipped() = runTest {
        val summary = writer.write(emptyList(), listOf(serverMeal("m1", 100, recipeId = "missing")))

        assertEquals(0, summary.mealsChanged)
        assertNull(db.mealPlanDao().getById("m1"))
    }

    @Test
    fun slotWithAnUnsyncedLocalMealKeepsIt() = runTest {
        writer.write(listOf(serverRecipe("r1", 100), serverRecipe("r2", 100)), emptyList())
        db.mealPlanDao().assign(monday, MealSlot.LUNCH, "r2", newId = "local", updatedAt = 50)

        val summary = writer.write(emptyList(), listOf(serverMeal("m1", 100)))

        assertEquals(0, summary.mealsChanged)
        assertEquals("local", db.mealPlanDao().getSlot(monday, MealSlot.LUNCH)!!.id)
    }

    @Test
    fun syncedMealInTheSameSlotIsReplacedByTheServerOne() = runTest {
        writer.write(listOf(serverRecipe("r1", 100), serverRecipe("r2", 100)), listOf(serverMeal("old", 100, recipeId = "r2")))

        writer.write(emptyList(), listOf(serverMeal("new", 200)))

        val slot = db.mealPlanDao().getSlot(monday, MealSlot.LUNCH)!!
        assertEquals("new", slot.id)
        assertEquals("r1", slot.recipeId)
        assertNull(db.mealPlanDao().getById("old"))
    }

    @Test
    fun mealDeletionsAreAppliedBeforeNewMealsInTheSameSlot() = runTest {
        writer.write(listOf(serverRecipe("r1", 100)), listOf(serverMeal("old", 100)))

        // The server lists rows by updated_at: here the new meal comes before the deletion.
        val summary = writer.write(emptyList(), listOf(serverMeal("new", 150), deletedMeal("old", 160)))

        assertEquals(2, summary.mealsChanged)
        assertEquals("new", db.mealPlanDao().getSlot(monday, MealSlot.LUNCH)!!.id)
        assertNull(db.mealPlanDao().getById("old"))
    }

    @Test
    fun ingredientsGetTheirOwnUuids() = runTest {
        writer.write(listOf(serverRecipe("r1", 100), serverRecipe("r2", 100)), emptyList())

        val ids = listOf("r1", "r2").flatMap { id -> recipeRow(id)!!.ingredients.map { it.id } }
        assertEquals(4, ids.toSet().size)
        ids.forEach { UUID.fromString(it) }
    }
}
