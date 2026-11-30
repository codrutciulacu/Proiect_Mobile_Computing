package com.university.proiect.mobile.computing.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.university.proiect.mobile.computing.data.local.AppDatabase
import com.university.proiect.mobile.computing.model.MealSlot
import com.university.proiect.mobile.computing.model.Recipe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Planner actions from #19: assign, replace, move, remove, with validation. */
@RunWith(AndroidJUnit4::class)
class MealPlanActionsTest {

    private lateinit var db: AppDatabase
    private lateinit var recipes: OfflineFirstRecipeRepository
    private lateinit var plan: OfflineFirstMealPlanRepository
    private var nextId = 0

    private val today = 20_792L // 2026-12-05, a Saturday
    private val monday = 20_794L // 2026-12-07

    @Before
    fun setUp() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        recipes = OfflineFirstRecipeRepository(db.recipeDao())
        plan = OfflineFirstMealPlanRepository(
            db.mealPlanDao(),
            idGenerator = { "meal-${nextId++}" },
            today = { today }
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

    private suspend fun titleIn(day: Long, slot: MealSlot) =
        plan.observeSlot(day, slot).first()?.recipe?.title

    // ---------- Assign / replace ----------

    @Test
    fun assignToTodayAndFutureSucceeds() = runTest {
        assertEquals(MealPlanResult.Success("meal-0"), plan.assignRecipe(today, MealSlot.DINNER, "pasta"))
        assertEquals(MealPlanResult.Success("meal-1"), plan.assignRecipe(monday, MealSlot.LUNCH, "soup"))
    }

    @Test
    fun assignToPastDayIsRejected() = runTest {
        assertEquals(MealPlanResult.DayInPast, plan.assignRecipe(today - 1, MealSlot.LUNCH, "pasta"))
        assertNull(titleIn(today - 1, MealSlot.LUNCH))
    }

    @Test
    fun assignUnknownOrDeletedRecipeIsRejected() = runTest {
        assertEquals(MealPlanResult.RecipeNotFound, plan.assignRecipe(monday, MealSlot.LUNCH, "missing"))

        recipes.deleteRecipe("soup")
        assertEquals(MealPlanResult.RecipeNotFound, plan.assignRecipe(monday, MealSlot.LUNCH, "soup"))
        assertNull(titleIn(monday, MealSlot.LUNCH))
    }

    @Test
    fun replaceKeepsTheSameMealAndChangesTheRecipe() = runTest {
        val first = plan.assignRecipe(monday, MealSlot.LUNCH, "pasta")
        val replaced = plan.assignRecipe(monday, MealSlot.LUNCH, "soup")

        assertEquals(first, replaced)
        assertEquals("Soup", titleIn(monday, MealSlot.LUNCH))
    }

    // ---------- Move ----------

    @Test
    fun moveToEmptySlotEmptiesTheOldSlot() = runTest {
        val id = (plan.assignRecipe(monday, MealSlot.LUNCH, "pasta") as MealPlanResult.Success).mealId

        val result = plan.moveMeal(id, monday + 1, MealSlot.DINNER)

        assertEquals(MealPlanResult.Success::class, result::class)
        assertNull(titleIn(monday, MealSlot.LUNCH))
        assertEquals("Pasta", titleIn(monday + 1, MealSlot.DINNER))
    }

    @Test
    fun moveToOccupiedSlotChangesNothing() = runTest {
        val id = (plan.assignRecipe(monday, MealSlot.LUNCH, "pasta") as MealPlanResult.Success).mealId
        plan.assignRecipe(monday, MealSlot.DINNER, "soup")

        assertEquals(MealPlanResult.SlotOccupied, plan.moveMeal(id, monday, MealSlot.DINNER))
        assertEquals("Pasta", titleIn(monday, MealSlot.LUNCH))
        assertEquals("Soup", titleIn(monday, MealSlot.DINNER))
    }

    @Test
    fun moveToPastDayIsRejected() = runTest {
        val id = (plan.assignRecipe(monday, MealSlot.LUNCH, "pasta") as MealPlanResult.Success).mealId

        assertEquals(MealPlanResult.DayInPast, plan.moveMeal(id, today - 2, MealSlot.LUNCH))
        assertEquals("Pasta", titleIn(monday, MealSlot.LUNCH))
    }

    @Test
    fun moveOfUnknownOrRemovedMealIsRejected() = runTest {
        assertEquals(MealPlanResult.MealNotFound, plan.moveMeal("missing", monday, MealSlot.LUNCH))

        val id = (plan.assignRecipe(monday, MealSlot.LUNCH, "pasta") as MealPlanResult.Success).mealId
        plan.removeMeal(id)
        assertEquals(MealPlanResult.MealNotFound, plan.moveMeal(id, monday + 1, MealSlot.LUNCH))
    }

    @Test
    fun moveIntoAPreviouslyEmptiedSlotWorks() = runTest {
        val lunch = (plan.assignRecipe(monday, MealSlot.LUNCH, "pasta") as MealPlanResult.Success).mealId
        val dinner = (plan.assignRecipe(monday, MealSlot.DINNER, "soup") as MealPlanResult.Success).mealId
        plan.removeMeal(dinner) // dinner slot now holds a soft-deleted row

        assertEquals(MealPlanResult.Success(dinner), plan.moveMeal(lunch, monday, MealSlot.DINNER))
        assertEquals("Pasta", titleIn(monday, MealSlot.DINNER))
    }

    // ---------- Remove ----------

    @Test
    fun removeEmptiesTheSlotAndSecondRemoveReportsNotFound() = runTest {
        val id = (plan.assignRecipe(monday, MealSlot.LUNCH, "pasta") as MealPlanResult.Success).mealId

        assertEquals(MealPlanResult.Success(id), plan.removeMeal(id))
        assertNull(titleIn(monday, MealSlot.LUNCH))
        assertEquals(MealPlanResult.MealNotFound, plan.removeMeal(id))
    }
}
