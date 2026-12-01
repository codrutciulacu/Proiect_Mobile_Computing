package com.university.proiect.mobile.computing.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.university.proiect.mobile.computing.data.local.AppDatabase
import com.university.proiect.mobile.computing.model.Recipe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OfflineFirstRecipeRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: OfflineFirstRecipeRepository
    private var now = 1_000L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        repository = OfflineFirstRecipeRepository(db.recipeDao(), clock = { now })
    }

    @After
    fun tearDown() = db.close()

    private fun recipe(id: String, title: String = "Pasta") = Recipe(
        id = id,
        title = title,
        prepTimeMinutes = 15,
        calories = 500,
        ingredients = listOf("250g Spaghetti", "3 tbsp Butter"),
        steps = listOf("Boil water.", "Cook pasta.")
    )

    @Test
    fun savedRecipeIsEmittedAsDomainModel() = runTest {
        val pasta = recipe("1")

        repository.saveRecipe(pasta)

        assertEquals(listOf(pasta), repository.observeRecipes().first())
        assertEquals(pasta, repository.observeRecipe("1").first())
    }

    @Test
    fun editReplacesTitleAndIngredients() = runTest {
        repository.saveRecipe(recipe("1"))

        val edited = recipe("1", title = "Pasta v2").copy(ingredients = listOf("Penne"))
        repository.saveRecipe(edited)

        assertEquals(edited, repository.observeRecipe("1").first())
        assertEquals(1, repository.observeRecipes().first().size)
    }

    @Test
    fun writesAreStoredLocallyAndMarkedPendingWithTimestamp() = runTest {
        now = 42L
        repository.saveRecipe(recipe("1"))

        val row = db.recipeDao().getById("1")!!.recipe
        assertTrue(row.pendingSync)
        assertEquals(42L, row.updatedAt)
    }

    @Test
    fun deletedRecipeDisappearsFromReadsButStaysForSync() = runTest {
        repository.saveRecipe(recipe("1"))
        now = 2_000L

        repository.deleteRecipe("1")

        assertEquals(emptyList<Recipe>(), repository.observeRecipes().first())
        assertNull(repository.observeRecipe("1").first())
        val row = db.recipeDao().getById("1")!!.recipe
        assertTrue(row.isDeleted && row.pendingSync)
        assertEquals(2_000L, row.updatedAt)
    }

    @Test
    fun missingRecipeEmitsNull() = runTest {
        assertNull(repository.observeRecipe("does-not-exist").first())
    }

    @Test
    fun newIdsAreUnique() {
        val real = OfflineFirstRecipeRepository(db.recipeDao())
        assertNotEquals(real.newRecipeId(), real.newRecipeId())
    }
}
