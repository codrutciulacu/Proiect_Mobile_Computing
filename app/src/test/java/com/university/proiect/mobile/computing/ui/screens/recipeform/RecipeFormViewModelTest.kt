package com.university.proiect.mobile.computing.ui.screens.recipeform

import com.university.proiect.mobile.computing.data.repository.RecipeFilter
import com.university.proiect.mobile.computing.data.repository.RecipeRepository
import com.university.proiect.mobile.computing.model.Recipe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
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

    private class FakeRepository : RecipeRepository {
        val saved = mutableListOf<Recipe>()
        val categories = MutableStateFlow(listOf("Breakfast", "Lunch"))
        private var ids = 0

        override fun newRecipeId() = "new-${++ids}"
        override suspend fun saveRecipe(recipe: Recipe) { saved += recipe }
        override fun observeCategories(): Flow<List<String>> = categories

        override fun observeRecipes(): Flow<List<Recipe>> = emptyFlow()
        override fun observeRecipe(id: String): Flow<Recipe?> = emptyFlow()
        override fun searchRecipes(filter: RecipeFilter): Flow<List<Recipe>> = emptyFlow()
        override fun observeSearch(filters: Flow<RecipeFilter>): Flow<List<Recipe>> = emptyFlow()
        override fun observeFavorites(): Flow<List<Recipe>> = emptyFlow()
        override suspend fun setFavorite(id: String, isFavorite: Boolean) = false
        override suspend fun deleteRecipe(id: String) = Unit
    }

    private val repository = FakeRepository()
    private lateinit var viewModel: RecipeFormViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = RecipeFormViewModel(repository)
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun state() = viewModel.uiState.value

    private fun fillValidForm() {
        viewModel.onTitleChange("Tomato soup")
        viewModel.onPrepTimeChange("25")
        viewModel.onCategoryChange("Lunch")
        viewModel.onIngredientChange(0, "500 g tomatoes")
        viewModel.onInstructionsChange("Chop.\nSimmer.")
    }

    @Test
    fun newFormShowsNoErrorsUntilTheFirstSave() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        assertTrue(state().visibleErrors.isValid)

        viewModel.save()

        assertEquals("Enter a title", state().visibleErrors.title)
        assertTrue(repository.saved.isEmpty())
    }

    @Test
    fun validFormIsSavedOnceWithANewId() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        fillValidForm()

        viewModel.save()
        viewModel.save() // a second tap must not save a copy

        assertEquals(1, repository.saved.size)
        assertEquals("new-1", repository.saved.single().id)
        assertEquals("Tomato soup", repository.saved.single().title)
        assertEquals("new-1", state().savedRecipeId)
        assertFalse(state().isSaving)
    }

    @Test
    fun ingredientRowsCanBeAddedEditedAndRemoved() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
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
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        viewModel.save()
        assertEquals("Enter a title", state().visibleErrors.title)

        viewModel.onTitleChange("Soup")

        assertNull(state().visibleErrors.title)
    }

    @Test
    fun existingCategoriesAreOffered() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        assertEquals(listOf("Breakfast", "Lunch"), state().categories)
    }
}
