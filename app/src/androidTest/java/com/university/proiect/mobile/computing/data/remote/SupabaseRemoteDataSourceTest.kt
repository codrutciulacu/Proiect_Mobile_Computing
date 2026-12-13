package com.university.proiect.mobile.computing.data.remote

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.university.proiect.mobile.computing.model.MealSlot
import com.university.proiect.mobile.computing.model.PlannedMeal
import com.university.proiect.mobile.computing.model.Recipe
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import kotlin.random.Random

/**
 * Runs the remote data sources against the real Supabase project, signed in as the test user
 * from local.properties (SUPABASE_TEST_EMAIL / SUPABASE_TEST_PASSWORD). Skipped when they are
 * missing, e.g. in CI. Every recipe it creates is removed at the end (meals, ingredients and
 * favorites go with it through on delete cascade).
 */
@RunWith(AndroidJUnit4::class)
class SupabaseRemoteDataSourceTest {

    private val client get() = SupabaseProvider.client
    private lateinit var recipes: SupabaseRecipeRemoteDataSource
    private lateinit var meals: SupabaseMealPlanRemoteDataSource
    private lateinit var favorites: SupabaseFavoriteRemoteDataSource
    private val createdRecipeIds = mutableListOf<String>()

    @Before
    fun signIn() = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        val testEmail = args.getString("supabaseTestEmail").orEmpty()
        val testPassword = args.getString("supabaseTestPassword").orEmpty()
        assumeTrue(
            "Supabase or the test user is not configured in local.properties",
            SupabaseProvider.isConfigured && testEmail.isNotBlank() && testPassword.isNotBlank()
        )
        client.auth.signInWith(Email) {
            email = testEmail
            password = testPassword
        }
        recipes = SupabaseRecipeRemoteDataSource(client)
        meals = SupabaseMealPlanRemoteDataSource(client)
        favorites = SupabaseFavoriteRemoteDataSource(client)
    }

    @After
    fun cleanUp() = runBlocking {
        if (!SupabaseProvider.isConfigured) return@runBlocking
        if (client.auth.currentUserOrNull() == null) return@runBlocking
        for (id in createdRecipeIds) {
            client.from("recipes").delete { filter { eq("id", id) } }
        }
        client.auth.signOut()
    }

    private fun newRecipe(title: String = "Test pasta"): Recipe {
        val id = UUID.randomUUID().toString()
        createdRecipeIds += id
        return Recipe(
            id = id,
            title = title,
            prepTimeMinutes = 10,
            calories = 300,
            ingredients = listOf("Spaghetti", "Salt"),
            steps = listOf("Boil water", "Cook pasta")
        )
    }

    private fun <T> RemoteResult<T>.value(): T {
        assertTrue("Expected success but was $this", this is RemoteResult.Success)
        return (this as RemoteResult.Success).value
    }

    @Test
    fun recipeRoundTrip_lastWriteWins_andSoftDelete() = runBlocking {
        val recipe = newRecipe()
        val start = System.currentTimeMillis()

        assertEquals(UploadOutcome.SAVED, recipes.upsertRecipe(recipe, start).value())
        assertEquals(recipe, recipes.fetchRecipe(recipe.id).value()?.recipe)
        assertTrue(recipes.fetchRecipesChangedSince(start - 1).value().any { it.id == recipe.id })

        // An older version is ignored by the server (last write wins).
        assertEquals(
            UploadOutcome.SERVER_IS_NEWER,
            recipes.upsertRecipe(recipe.copy(title = "Old title"), start - 1_000).value()
        )

        // A newer edit replaces the whole ingredient list.
        val edited = recipe.copy(title = "Edited pasta", ingredients = listOf("Rice"))
        assertEquals(UploadOutcome.SAVED, recipes.upsertRecipe(edited, start + 1_000).value())
        assertEquals(edited, recipes.fetchRecipe(recipe.id).value()?.recipe)

        // Soft delete: the row stays, marked as deleted.
        assertEquals(UploadOutcome.SAVED, recipes.deleteRecipe(recipe.id, start + 2_000).value())
        assertEquals(true, recipes.fetchRecipe(recipe.id).value()?.isDeleted)

        // Deleting something that was never uploaded.
        assertEquals(
            UploadOutcome.NOT_ON_SERVER,
            recipes.deleteRecipe(UUID.randomUUID().toString(), start).value()
        )
    }

    @Test
    fun mealNeedsItsRecipeOnServer_thenRoundTripAndSoftDelete() = runBlocking {
        val recipe = newRecipe()
        val now = System.currentTimeMillis()
        // a random far-future day, so leftovers from older runs never block the slot
        val meal = PlannedMeal(
            id = UUID.randomUUID().toString(),
            epochDay = 40_000L + Random.nextInt(10_000),
            slot = MealSlot.DINNER,
            recipeId = recipe.id
        )

        assertEquals(
            RemoteResult.Failure(RemoteError.MissingReference),
            meals.upsertMeal(meal, now)
        )

        recipes.upsertRecipe(recipe, now).value()
        assertEquals(UploadOutcome.SAVED, meals.upsertMeal(meal, now).value())
        assertEquals(meal, meals.fetchMeal(meal.id).value()?.meal)
        assertTrue(meals.fetchMealsChangedSince(now - 1).value().any { it.id == meal.id })

        // A second meal in the same day and slot is refused.
        assertEquals(
            RemoteResult.Failure(RemoteError.Conflict),
            meals.upsertMeal(meal.copy(id = UUID.randomUUID().toString()), now)
        )

        assertEquals(UploadOutcome.SAVED, meals.deleteMeal(meal.id, now + 1_000).value())
        assertEquals(true, meals.fetchMeal(meal.id).value()?.isDeleted)
        assertEquals(null, meals.fetchMeal(UUID.randomUUID().toString()).value())
    }

    @Test
    fun favoriteNeedsItsRecipeOnServer_thenSetUnsetAndLastWriteWins() = runBlocking {
        val recipe = newRecipe()
        val now = System.currentTimeMillis()

        assertEquals(
            RemoteResult.Failure(RemoteError.MissingReference),
            favorites.upsertFavorite(recipe.id, isFavorite = true, updatedAt = now)
        )

        recipes.upsertRecipe(recipe, now).value()
        assertEquals(UploadOutcome.SAVED, favorites.upsertFavorite(recipe.id, true, now).value())
        assertEquals(RemoteFavorite(recipe.id, true, now), favorites.fetchFavorite(recipe.id).value())
        // The same upload again (e.g. a retry after a lost answer) still counts as saved.
        assertEquals(UploadOutcome.SAVED, favorites.upsertFavorite(recipe.id, true, now).value())

        // Unmarking keeps the row, with is_favorite = false.
        assertEquals(UploadOutcome.SAVED, favorites.upsertFavorite(recipe.id, false, now + 1_000).value())
        assertTrue(favorites.fetchFavoritesChangedSince(now).value().any { it == RemoteFavorite(recipe.id, false, now + 1_000) })

        // An older tap from another phone is ignored (last write wins).
        assertEquals(UploadOutcome.SERVER_IS_NEWER, favorites.upsertFavorite(recipe.id, true, now + 500).value())
        assertEquals(false, favorites.fetchFavorite(recipe.id).value()?.isFavorite)
    }

    @Test
    fun withoutSessionNothingIsSent() = runBlocking {
        client.auth.signOut()
        assertEquals(RemoteResult.Failure(RemoteError.NotSignedIn), recipes.fetchRecipe("any-id"))
    }
}
