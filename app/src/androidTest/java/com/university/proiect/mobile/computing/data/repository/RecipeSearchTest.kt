package com.university.proiect.mobile.computing.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.university.proiect.mobile.computing.data.local.AppDatabase
import com.university.proiect.mobile.computing.model.Recipe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecipeSearchTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: OfflineFirstRecipeRepository

    @Before
    fun setUp() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        repository = OfflineFirstRecipeRepository(db.recipeDao())
        repository.saveRecipe(recipe("pasta", "Lemon Garlic Pasta", "Quick Dinner", "Spaghetti", "Garlic"))
        repository.saveRecipe(recipe("fajitas", "Chicken Fajitas", "High Protein", "Chicken breast", "Garlic"))
        repository.saveRecipe(recipe("toast", "Avocado Toast", "Breakfast", "Bread", "Avocado"))
    }

    @After
    fun tearDown() = db.close()

    private fun recipe(id: String, title: String, category: String, vararg ingredients: String) =
        Recipe(
            id = id,
            title = title,
            prepTimeMinutes = 10,
            calories = 300,
            ingredients = ingredients.toList(),
            steps = listOf("Cook."),
            category = category
        )

    private suspend fun ids(filter: RecipeFilter) =
        repository.searchRecipes(filter).first().map { it.id }

    @Test
    fun emptyQueryReturnsAllRecipesSortedByTitle() = runTest {
        assertEquals(listOf("toast", "fajitas", "pasta"), ids(RecipeFilter()))
    }

    @Test
    fun queryMatchesTitleIgnoringCase() = runTest {
        assertEquals(listOf("toast"), ids(RecipeFilter(query = "AVOCADO t")))
    }

    @Test
    fun queryMatchesIngredientName() = runTest {
        assertEquals(listOf("pasta"), ids(RecipeFilter(query = "spaghetti")))
        // Garlic is in two recipes; each recipe is returned once.
        assertEquals(listOf("fajitas", "pasta"), ids(RecipeFilter(query = "garlic")))
    }

    @Test
    fun categoryFilterCombinesWithQuery() = runTest {
        assertEquals(listOf("pasta"), ids(RecipeFilter(category = "Quick Dinner")))
        assertEquals(listOf("fajitas"), ids(RecipeFilter(query = "garlic", category = "High Protein")))
        assertEquals(emptyList<String>(), ids(RecipeFilter(query = "bread", category = "Quick Dinner")))
    }

    @Test
    fun wildcardCharactersAreSearchedLiterally() = runTest {
        repository.saveRecipe(recipe("percent", "100% Rye Bread", "Breakfast", "Rye flour"))

        assertEquals(listOf("percent"), ids(RecipeFilter(query = "100%")))
        assertEquals(emptyList<String>(), ids(RecipeFilter(query = "_")))
    }

    @Test
    fun deletedRecipesAreNotFound() = runTest {
        repository.deleteRecipe("pasta")

        assertEquals(emptyList<String>(), ids(RecipeFilter(query = "spaghetti")))
    }

    @Test
    fun categoriesComeFromTheData() = runTest {
        assertEquals(
            listOf("Breakfast", "High Protein", "Quick Dinner"),
            repository.observeCategories().first()
        )

        repository.deleteRecipe("toast")

        assertEquals(listOf("High Protein", "Quick Dinner"), repository.observeCategories().first())
    }

    @Test
    fun resultsFollowFilterChanges() = runTest {
        val filters = MutableStateFlow(RecipeFilter(query = "pasta"))

        val results = repository.observeSearch(filters)

        assertEquals(listOf("pasta"), results.first().map { it.id })
        filters.value = RecipeFilter(query = "chicken")
        assertEquals(listOf("fajitas"), results.first().map { it.id })
    }

    @Test
    fun resultsFollowDataChanges() = runTest {
        val filters = MutableStateFlow(RecipeFilter(query = "soup"))
        val emissions = Channel<List<String>>(Channel.UNLIMITED)

        // Collect on a real background thread, like a ViewModel collecting for the screen.
        backgroundScope.launch(Dispatchers.IO) {
            repository.observeSearch(filters).collect { list -> emissions.send(list.map { it.id }) }
        }

        // First emission: nothing matches yet.
        assertEquals(emptyList<String>(), emissions.receive())

        repository.saveRecipe(recipe("soup", "Tomato Soup", "Quick Dinner", "Tomatoes"))

        // Same filter, new data: the search re-emits by itself.
        assertEquals(listOf("soup"), emissions.receive())
    }
}
