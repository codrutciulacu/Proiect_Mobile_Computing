package com.university.proiect.mobile.computing.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.university.proiect.mobile.computing.data.local.AppDatabase
import com.university.proiect.mobile.computing.model.MealSlot
import com.university.proiect.mobile.computing.model.Recipe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OfflineFirstMealPlanRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var recipes: OfflineFirstRecipeRepository
    private lateinit var plan: OfflineFirstMealPlanRepository
    private var nextId = 0

    private val monday = 20_794L // 2026-12-07

    @Before
    fun setUp() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        recipes = OfflineFirstRecipeRepository(db.recipeDao())
        plan = OfflineFirstMealPlanRepository(
            db.mealPlanDao(),
            clock = { 99L },
            idGenerator = { "meal-${nextId++}" },
            today = { monday - 7 }
        )
        recipes.saveRecipe(recipe("pasta", "Pasta"))
        recipes.saveRecipe(recipe("soup", "Soup"))
    }

    @After
    fun tearDown() = db.close()

    private fun recipe(id: String, title: String) = Recipe(
        id = id,
        title = title,
        prepTimeMinutes = 10,
        calories = 300,
        ingredients = listOf("Water"),
        steps = listOf("Cook.")
    )

    @Test
    fun weekContainsOnlyItsSevenDaysWithRecipes() = runTest {
        plan.assignRecipe(monday - 1, MealSlot.DINNER, "pasta") // Sunday before
        plan.assignRecipe(monday, MealSlot.LUNCH, "pasta")
        plan.assignRecipe(monday + 6, MealSlot.DINNER, "soup") // Sunday
        plan.assignRecipe(monday + 7, MealSlot.LUNCH, "soup") // next Monday

        val week = plan.observeWeek(monday).first()

        assertEquals(listOf(monday, monday + 6), week.map { it.meal.epochDay })
        assertEquals(listOf("Pasta", "Soup"), week.map { it.recipe.title })
    }

    @Test
    fun assigningAgainReplacesTheRecipeInTheSameSlot() = runTest {
        val first = plan.assignRecipe(monday, MealSlot.LUNCH, "pasta")
        val second = plan.assignRecipe(monday, MealSlot.LUNCH, "soup")

        assertEquals(first, second)
        assertEquals("Soup", plan.observeSlot(monday, MealSlot.LUNCH).first()!!.recipe.title)
        assertEquals(1, plan.observeWeek(monday).first().size)
    }

    @Test
    fun editsAreSavedLocallyAndMarkedPending() = runTest {
        val id = plan.assignRecipe(monday, MealSlot.BREAKFAST, "pasta").mealId()

        val row = db.mealPlanDao().getById(id)!!
        assertTrue(row.pendingSync)
        assertEquals(99L, row.updatedAt)
    }

    @Test
    fun removedMealLeavesTheWeekButIsKeptForSync() = runTest {
        val id = plan.assignRecipe(monday, MealSlot.LUNCH, "pasta").mealId()

        plan.removeMeal(id)

        assertNull(plan.observeSlot(monday, MealSlot.LUNCH).first())
        assertEquals(0, plan.observeWeek(monday).first().size)
        val row = db.mealPlanDao().getById(id)!!
        assertTrue(row.isDeleted && row.pendingSync)
    }

    @Test
    fun weekUpdatesWhenAMealIsAdded() = runTest {
        val emissions = Channel<Int>(Channel.UNLIMITED)
        backgroundScope.launch(Dispatchers.IO) {
            plan.observeWeek(monday).collect { emissions.send(it.size) }
        }
        assertEquals(0, emissions.receive())

        plan.assignRecipe(monday + 2, MealSlot.DINNER, "soup")

        assertEquals(1, emissions.receive())
    }

    @Test
    fun weekUpdatesWhenARecipeIsRenamed() = runTest {
        plan.assignRecipe(monday, MealSlot.LUNCH, "pasta")

        recipes.saveRecipe(recipe("pasta", "Pasta Carbonara"))

        assertEquals("Pasta Carbonara", plan.observeWeek(monday).first().single().recipe.title)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rangeWithStartAfterEndIsRejected() {
        plan.observeRange(monday + 1, monday)
    }

    private fun MealPlanResult.mealId(): String = (this as MealPlanResult.Success).mealId
}
