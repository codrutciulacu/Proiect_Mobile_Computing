package com.university.proiect.mobile.computing.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.university.proiect.mobile.computing.data.local.AppDatabase
import com.university.proiect.mobile.computing.data.local.mapper.toEntity
import com.university.proiect.mobile.computing.data.local.mapper.toIngredientEntities
import com.university.proiect.mobile.computing.model.Recipe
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
class FavoritesTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db: AppDatabase
    private lateinit var repository: OfflineFirstRecipeRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        repository = OfflineFirstRecipeRepository(db.recipeDao(), clock = { 7L })
    }

    @After
    fun tearDown() = db.close()

    private fun recipe(id: String, title: String, isFavorite: Boolean = false) = Recipe(
        id = id,
        title = title,
        prepTimeMinutes = 10,
        calories = 300,
        ingredients = listOf("Eggs"),
        steps = listOf("Cook."),
        isFavorite = isFavorite
    )

    @Test
    fun markAndUnmarkFavorite() = runTest {
        repository.saveRecipe(recipe("1", "Pasta"))
        repository.saveRecipe(recipe("2", "Omelette"))

        assertTrue(repository.setFavorite("1", true))
        assertEquals(listOf("1"), repository.observeFavorites().first().map { it.id })
        assertTrue(repository.observeRecipe("1").first()!!.isFavorite)

        assertTrue(repository.setFavorite("1", false))
        assertEquals(emptyList<Recipe>(), repository.observeFavorites().first())
    }

    @Test
    fun favoritesAreSortedByTitle() = runTest {
        repository.saveRecipe(recipe("1", "Pasta", isFavorite = true))
        repository.saveRecipe(recipe("2", "avocado toast", isFavorite = true))

        assertEquals(
            listOf("avocado toast", "Pasta"),
            repository.observeFavorites().first().map { it.title }
        )
    }

    @Test
    fun markingTwiceIsHarmless() = runTest {
        repository.saveRecipe(recipe("1", "Pasta"))

        repository.setFavorite("1", true)
        repository.setFavorite("1", true)

        assertEquals(1, repository.observeFavorites().first().size)
    }

    @Test
    fun favoriteChangeIsMarkedPendingForSync() = runTest {
        // Start from a synced row (like a starter recipe): not pending, old timestamp.
        val synced = recipe("1", "Pasta")
        db.recipeDao().upsertWithIngredients(
            synced.toEntity(updatedAt = 0L, pendingSync = false),
            synced.toIngredientEntities()
        )

        repository.setFavorite("1", true)

        val row = db.recipeDao().getById("1")!!.recipe
        assertTrue(row.pendingSync)
        assertEquals(7L, row.updatedAt)
    }

    @Test
    fun deletedRecipeLeavesFavoritesAndCannotBeMarked() = runTest {
        repository.saveRecipe(recipe("1", "Pasta", isFavorite = true))

        repository.deleteRecipe("1")

        assertEquals(emptyList<Recipe>(), repository.observeFavorites().first())
        assertFalse(repository.setFavorite("1", true))
        assertFalse(repository.setFavorite("missing", true))
    }

    @Test
    fun favoritesSurviveClosingAndReopeningTheDatabase() = runTest {
        // A file database (not in-memory) behaves like the real app across restarts.
        val name = "favorites-restart-test.db"
        context.deleteDatabase(name)
        try {
            val first = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
            OfflineFirstRecipeRepository(first.recipeDao()).apply {
                saveRecipe(recipe("1", "Pasta"))
                setFavorite("1", true)
            }
            first.close()

            val reopened = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
            val favorites = OfflineFirstRecipeRepository(reopened.recipeDao())
                .observeFavorites().first()
            reopened.close()

            assertEquals(listOf("1"), favorites.map { it.id })
        } finally {
            context.deleteDatabase(name)
        }
    }
}
