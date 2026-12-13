package com.university.proiect.mobile.computing.ui.screens.mealplanner

import com.university.proiect.mobile.computing.data.repository.localEpochDay
import com.university.proiect.mobile.computing.model.MealSlot
import com.university.proiect.mobile.computing.model.Recipe
import com.university.proiect.mobile.computing.commons.utils.FakeMealPlanRepository
import com.university.proiect.mobile.computing.commons.utils.FakeRecipeRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Replace and Move actions of the meal planner (#19). */
@OptIn(ExperimentalCoroutinesApi::class)
class MealPlannerMoveTest {

    private val today = localEpochDay(System.currentTimeMillis())
    private val soup = Recipe(
        id = "soup", title = "Tomato soup", prepTimeMinutes = 25, calories = 300,
        ingredients = listOf("Tomatoes"), steps = listOf("Cook.")
    )
    private val pasta = soup.copy(id = "pasta", title = "Pasta")
    private val meals = FakeMealPlanRepository(today, mapOf(soup.id to soup, pasta.id to pasta))
    private lateinit var viewModel: MealPlannerViewModel

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.open() {
        viewModel = MealPlannerViewModel(meals, FakeRecipeRepository(listOf(soup, pasta)))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    private fun state() = viewModel.uiState.value

    private fun entryOf(mealId: String) =
        state().days.values.flatMap { it.values }.first { it.meal.id == mealId }

    @Test
    fun moveDialogOffersTheNextSevenDaysAndMarksTakenSlots() = runTest {
        val lunch = meals.plan(today, MealSlot.LUNCH, soup.id)
        meals.plan(today + 6, MealSlot.DINNER, pasta.id) // may be in next week: still known
        open()

        viewModel.openMove(entryOf(lunch.id))

        assertEquals((today until today + 7).toList(), state().moveDays)
        assertFalse(state().canMoveTo(today, MealSlot.LUNCH))
        assertFalse(state().canMoveTo(today + 6, MealSlot.DINNER))
        assertTrue(state().canMoveTo(today + 1, MealSlot.LUNCH))
        assertFalse(state().canMoveTo(today - 1, MealSlot.BREAKFAST))
    }

    @Test
    fun movingToAFreeSlotMovesTheMealAndSaysWhere() = runTest {
        val lunch = meals.plan(today, MealSlot.LUNCH, soup.id)
        open()
        viewModel.openMove(entryOf(lunch.id))

        viewModel.moveTo(today + 1, MealSlot.DINNER)

        assertNull(state().movingMeal)
        val moved = meals.meals.value.single()
        assertEquals(lunch.id, moved.id) // the same meal, not a copy
        assertEquals(today + 1, moved.epochDay)
        assertEquals(MealSlot.DINNER, moved.slot)
        assertTrue(state().message!!.startsWith("Tomato soup moved to"))
    }

    @Test
    fun movingToASlotTakenMeanwhileChangesNothing() = runTest {
        val lunch = meals.plan(today, MealSlot.LUNCH, soup.id)
        open()
        viewModel.openMove(entryOf(lunch.id))
        meals.plan(today + 1, MealSlot.LUNCH, pasta.id) // e.g. planned on another device

        viewModel.moveTo(today + 1, MealSlot.LUNCH)

        assertEquals("That slot already has a meal", state().message)
        assertEquals(today, meals.meals.value.first { it.id == lunch.id }.epochDay)
    }

    @Test
    fun aMealRemovedWhileTheDialogIsOpenIsNotMoved() = runTest {
        val lunch = meals.plan(today, MealSlot.LUNCH, soup.id)
        open()
        viewModel.openMove(entryOf(lunch.id))
        meals.removeMeal(lunch.id)

        viewModel.moveTo(today + 1, MealSlot.LUNCH)

        assertEquals("That meal was already removed", state().message)
        assertTrue(meals.meals.value.isEmpty())
    }

    @Test
    fun cancellingTheMoveDialogChangesNothing() = runTest {
        val lunch = meals.plan(today, MealSlot.LUNCH, soup.id)
        open()
        viewModel.openMove(entryOf(lunch.id))

        viewModel.closeMove()

        assertNull(state().movingMeal)
        assertTrue(state().moveDays.isEmpty())
        assertEquals(today, meals.meals.value.single().epochDay)
    }

    @Test
    fun replacePutsAnotherRecipeInTheSameSlot() = runTest {
        val lunch = meals.plan(today, MealSlot.LUNCH, soup.id)
        open()

        viewModel.openPicker(MealSlot.LUNCH)
        viewModel.pickRecipe(pasta.id)

        val meal = meals.meals.value.single()
        assertEquals(lunch.id, meal.id)
        assertEquals(pasta.id, meal.recipeId)
        assertEquals("Pasta", state().selectedDayMeals[MealSlot.LUNCH]?.recipe?.title)
    }
}
