package com.university.proiect.mobile.computing.ui.screens.recipeform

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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RecipeFormViewModelTest {

    private val soup = Recipe(
        id = "soup", title = "Tomato soup", prepTimeMinutes = 25, calories = 300,
        ingredients = listOf("500 g tomatoes", "Salt"), steps = listOf("Chop.", "Simmer."),
        isFavorite = true, category = "Lunch", rating = 4.5
    )
    private val repository = FakeRecipeRepository(listOf(soup))
    private lateinit var viewModel: RecipeFormViewModel

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.open(recipeId: String? = null) {
        viewModel = RecipeFormViewModel(SavedStateHandle(mapOf(RECIPE_ID_ARG to recipeId)), repository)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    private fun state() = viewModel.uiState.value

    private fun fillValidForm() {
        viewModel.onTitleChange("Pea soup")
        viewModel.onPrepTimeChange("25")
        viewModel.onCategoryChange("Lunch")
        viewModel.onIngredientChange(0, "500 g peas")
        viewModel.onInstructionsChange("Cook.\nBlend.")
    }

    // ---------- New recipe (#16) ----------

    @Test
    fun newFormShowsNoErrorsUntilTheFirstSave() = runTest {
        open()
        assertFalse(state().isEditing)
        assertTrue(state().visibleErrors.isValid)

        viewModel.save()

        assertEquals("Enter a title", state().visibleErrors.title)
        assertTrue(repository.saved.isEmpty())
    }

    @Test
    fun validFormIsSavedOnceWithANewId() = runTest {
        open()
        fillValidForm()

        viewModel.save()
        viewModel.save() // a second tap must not save a copy

        assertEquals(1, repository.saved.size)
        assertEquals("new-1", repository.saved.single().id)
        assertEquals("Pea soup", repository.saved.single().title)
        assertEquals("new-1", state().savedRecipeId)
        assertFalse(state().isSaving)
    }

    @Test
    fun ingredientRowsCanBeAddedEditedAndRemoved() = runTest {
        open()
        viewModel.onIngredientChange(0, "Rice")
        viewModel.addIngredient()
        val second = state().form.ingredients.last().id
        viewModel.onIngredientChange(second, "Peas")

        assertEquals(listOf("Rice", "Peas"), state().form.ingredients.map { it.text })

        viewModel.removeIngredient(0)
        assertEquals(listOf("Peas"), state().form.ingredients.map { it.text })

        // Removing the last row leaves one empty row to type in.
        viewModel.removeIngredient(second)
        assertEquals(listOf(""), state().form.ingredients.map { it.text })
    }

    @Test
    fun errorsDisappearAsTheUserFixesTheFields() = runTest {
        open()
        viewModel.save()
        assertEquals("Enter a title", state().visibleErrors.title)

        viewModel.onTitleChange("Soup")

        assertNull(state().visibleErrors.title)
    }

    @Test
    fun existingCategoriesAreOffered() = runTest {
        open()

        assertEquals(listOf("Breakfast", "Lunch"), state().categories)
    }

    // ---------- Edit (#17) ----------

    @Test
    fun editFormStartsFilledWithTheRecipe() = runTest {
        open("soup")

        assertTrue(state().isEditing)
        assertFalse(state().isLoading)
        assertEquals("Tomato soup", state().form.title)
        assertEquals("25", state().form.prepTimeMinutes)
        assertEquals("300", state().form.calories)
        assertEquals(listOf("500 g tomatoes", "Salt"), state().form.ingredients.map { it.text })
        assertEquals("Chop.\nSimmer.", state().form.instructions)
    }

    @Test
    fun savingAnEditKeepsTheIdFavoriteAndRating() = runTest {
        open("soup")
        viewModel.onTitleChange("Roasted tomato soup")
        viewModel.addIngredient()
        viewModel.onIngredientChange(state().form.ingredients.last().id, "Basil")

        viewModel.save()

        val saved = repository.saved.single()
        assertEquals("soup", saved.id) // same row in Room, so every screen shows the change
        assertEquals("Roasted tomato soup", saved.title)
        assertEquals(listOf("500 g tomatoes", "Salt", "Basil"), saved.ingredients)
        assertTrue(saved.isFavorite)
        assertEquals(4.5, saved.rating, 0.0)
        assertEquals("soup", state().savedRecipeId)
    }

    @Test
    fun editOfARecipeThatNoLongerExistsSaysSoAndSavesNothing() = runTest {
        open("gone")

        assertTrue(state().recipeNotFound)
        viewModel.save()
        assertTrue(repository.saved.isEmpty())
    }
}
