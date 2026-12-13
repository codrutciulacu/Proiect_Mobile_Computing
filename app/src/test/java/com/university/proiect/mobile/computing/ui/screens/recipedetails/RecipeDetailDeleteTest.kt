package com.university.proiect.mobile.computing.ui.screens.recipedetails

import androidx.lifecycle.SavedStateHandle
import com.university.proiect.mobile.computing.ui.navigation.RECIPE_ID_ARG
import com.university.proiect.mobile.computing.model.Recipe
import com.university.proiect.mobile.computing.commons.utils.FakeRecipeRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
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

/** Delete with confirmation on the recipe detail screen (#17). */
@OptIn(ExperimentalCoroutinesApi::class)
class RecipeDetailDeleteTest {

    private val soup = Recipe(
        id = "soup", title = "Tomato soup", prepTimeMinutes = 25, calories = 300,
        ingredients = listOf("Tomatoes"), steps = listOf("Cook.")
    )
    private val repository = FakeRecipeRepository(listOf(soup))
    private lateinit var viewModel: RecipeDetailViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = RecipeDetailViewModel(SavedStateHandle(mapOf(RECIPE_ID_ARG to "soup")), repository)
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun cancellingTheDialogDeletesNothing() = runTest {
        viewModel.isDeleteDialogOpen = true

        viewModel.isDeleteDialogOpen = false

        assertFalse(viewModel.isDeleted)
        assertTrue(repository.deleted.isEmpty())
    }

    @Test
    fun confirmingDeletesTheRecipeOnce() = runTest {
        viewModel.isDeleteDialogOpen = true

        viewModel.deleteRecipe()
        viewModel.deleteRecipe() // a second tap must not delete twice

        assertEquals(listOf("soup"), repository.deleted)
        assertTrue(viewModel.isDeleted)
        assertFalse(viewModel.isDeleteDialogOpen)
        assertNull(repository.observeRecipe("soup").first())
    }
}
