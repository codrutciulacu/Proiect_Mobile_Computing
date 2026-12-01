package com.university.proiect.mobile.computing.data.seed

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.university.proiect.mobile.computing.data.local.AppDatabase
import com.university.proiect.mobile.computing.data.repository.OfflineFirstRecipeRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StarterRecipeSeederTest {

    private lateinit var db: AppDatabase
    private lateinit var seeder: StarterRecipeSeeder
    private lateinit var repository: OfflineFirstRecipeRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        seeder = StarterRecipeSeeder(db.recipeDao(), clock = { 0L })
        repository = OfflineFirstRecipeRepository(db.recipeDao())
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun emptyDatabaseGetsStarterRecipesWithIngredientsAndSteps() = runTest {
        assertTrue(seeder.seedIfEmpty())

        val recipes = repository.observeRecipes().first()
        assertEquals(4, recipes.size)
        recipes.forEach {
            assertTrue(it.ingredients.isNotEmpty())
            assertTrue(it.steps.isNotEmpty())
        }
        val pasta = recipes.first { it.title == "Lemon Garlic Butter Pasta" }
        assertEquals("250 g Spaghetti", pasta.ingredients.first())
    }

    @Test
    fun starterRecipesAreNotPendingSync() = runTest {
        seeder.seedIfEmpty()

        val row = db.recipeDao().getById("starter-chicken-fajitas")!!.recipe
        assertFalse(row.pendingSync)
    }

    @Test
    fun seedingTwiceInsertsOnce() = runTest {
        assertTrue(seeder.seedIfEmpty())
        assertFalse(seeder.seedIfEmpty())

        assertEquals(4, db.recipeDao().count())
    }

    @Test
    fun concurrentSeedingInsertsOnce() = runTest {
        // Dispatchers.IO so the calls really run in parallel on different threads.
        val results = List(5) { async(Dispatchers.IO) { seeder.seedIfEmpty() } }.awaitAll()

        assertEquals(1, results.count { it })
        assertEquals(4, db.recipeDao().count())
    }

    @Test
    fun userEditsAreNotOverwritten() = runTest {
        seeder.seedIfEmpty()
        val pasta = repository.observeRecipe("starter-lemon-garlic-pasta").first()!!
        repository.saveRecipe(pasta.copy(title = "My Pasta"))

        seeder.seedIfEmpty()

        assertEquals("My Pasta", repository.observeRecipe("starter-lemon-garlic-pasta").first()!!.title)
    }

    @Test
    fun deletedStarterRecipesAreNotBroughtBack() = runTest {
        seeder.seedIfEmpty()
        repository.observeRecipes().first().forEach { repository.deleteRecipe(it.id) }

        assertFalse(seeder.seedIfEmpty())
        assertEquals(0, repository.observeRecipes().first().size)
    }

    @Test
    fun databaseWithUserRecipeIsNotSeeded() = runTest {
        val pasta = StarterRecipes.asEntities(0L).first()
        db.recipeDao().upsertWithIngredients(
            pasta.recipe.copy(id = "user-recipe", title = "Mine"),
            pasta.ingredients
        )

        assertFalse(seeder.seedIfEmpty())
        assertEquals(1, db.recipeDao().count())
    }
}
