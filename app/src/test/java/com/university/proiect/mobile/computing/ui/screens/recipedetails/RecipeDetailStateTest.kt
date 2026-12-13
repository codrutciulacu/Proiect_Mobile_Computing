package com.university.proiect.mobile.computing.ui.screens.recipedetails

import androidx.lifecycle.SavedStateHandle
import com.university.proiect.mobile.computing.ui.navigation.RECIPE_ID_ARG
import com.university.proiect.mobile.computing.model.Recipe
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** What the recipe detail screen shows (#15): the recipe from Room, or that it is missing. */
@OptIn(ExperimentalCoroutinesApi::class)
class RecipeDetailStateTest {

    private val soup = Recipe(
        id = "soup", title = "Tomato soup", prepTimeMinutes = 25, calories = 300,
        ingredients = listOf("Tomatoes", "Salt"), steps = listOf("Chop.", "Simmer."), category = "Lunch"
    )
    private val repository = FakeRecipeRepository(listOf(soup))
    private lateinit var viewModel: RecipeDetailViewModel

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.open(recipeId: String) {
        viewModel = RecipeDetailViewModel(SavedStateHandle(mapOf(RECIPE_ID_ARG to recipeId)), repository)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    @Test
    fun startsLoadingBeforeRoomAnswers() {
        assertTrue(RecipeDetailUiState().isLoading)
        assertFalse(RecipeDetailUiState().isMissing)
    }

    @Test
    fun showsTheRecipeWithItsIngredientsStepsAndCategory() = runTest {
        open("soup")

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertFalse(state.isMissing)
        assertEquals(listOf("Tomatoes", "Salt"), state.recipe?.ingredients)
        assertEquals(listOf("Chop.", "Simmer."), state.recipe?.steps)
        assertEquals("Lunch", state.recipe?.category)
    }

    @Test
    fun unknownIdIsShownAsMissing() = runTest {
        open("gone")

        assertTrue(viewModel.uiState.value.isMissing)
    }

    @Test
    fun recipeDeletedWhileOpenBecomesMissing() = runTest {
        open("soup")

        repository.deleteRecipe("soup") // e.g. deleted on another device and synced

        assertTrue(viewModel.uiState.value.isMissing)
    }

    @Test
    fun anEditIsShownAtOnce() = runTest {
        open("soup")

        repository.saveRecipe(soup.copy(title = "Roasted tomato soup"))

        assertEquals("Roasted tomato soup", viewModel.uiState.value.recipe?.title)
    }
}
