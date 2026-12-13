package com.university.proiect.mobile.computing.data.remote

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.university.proiect.mobile.computing.model.Recipe
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/**
 * Runs the review data source (#63) against the real Supabase project, signed in as the test
 * user from local.properties (skipped when it is missing, e.g. in CI). Needs 0004_reviews.sql.
 *
 * With one test user it checks the refusals and the error types; writing, editing and deleting
 * a review as another user is covered by supabase/tests/rls_tests.sql (users A and B).
 */
@RunWith(AndroidJUnit4::class)
class SupabaseReviewRemoteDataSourceTest {

    private val client get() = SupabaseProvider.client
    private lateinit var recipes: SupabaseRecipeRemoteDataSource
    private lateinit var reviews: SupabaseReviewRemoteDataSource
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
        reviews = SupabaseReviewRemoteDataSource(client)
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

    /** Uploads a recipe of the test user and makes it public (the app has no such button yet). */
    private suspend fun ownPublicRecipe(): Recipe {
        val recipe = Recipe(
            id = UUID.randomUUID().toString().also { createdRecipeIds += it },
            title = "Test reviews",
            prepTimeMinutes = 10,
            calories = 300,
            ingredients = listOf("Rice"),
            steps = listOf("Cook rice")
        )
        val now = System.currentTimeMillis()
        assertEquals(RemoteResult.Success(UploadOutcome.SAVED), recipes.upsertRecipe(recipe, now))
        client.from("recipes").update({
            set("is_public", true)
            set("updated_at", now + 1) // newer, so the last-write-wins trigger applies it
        }) { filter { eq("id", recipe.id) } }
        return recipe
    }

    private fun failure(error: RemoteError) = RemoteResult.Failure(error)

    @Test
    fun ownPublicRecipe_canBeReadButNotReviewed() = runBlocking {
        val recipe = ownPublicRecipe()

        assertEquals(RemoteResult.Success(emptyList<RemoteReview>()), reviews.fetchReviews(recipe.id))
        assertEquals(
            failure(RemoteError.Forbidden),
            reviews.submitReview(UUID.randomUUID().toString(), recipe.id, 5, "My own recipe")
        )
    }

    @Test
    fun missingOrDeletedRecipe_isRecipeUnavailable() = runBlocking {
        val missingId = UUID.randomUUID().toString()
        assertEquals(failure(RemoteError.RecipeUnavailable), reviews.fetchReviews(missingId))
        assertEquals(
            failure(RemoteError.RecipeUnavailable),
            reviews.submitReview(UUID.randomUUID().toString(), missingId, 4, "Nice")
        )

        val recipe = ownPublicRecipe()
        recipes.deleteRecipe(recipe.id, System.currentTimeMillis() + 10_000)
        assertEquals(failure(RemoteError.RecipeUnavailable), reviews.fetchReviews(recipe.id))
    }

    @Test
    fun badValuesAndMissingReviews_haveTypedErrors() = runBlocking {
        val recipe = ownPublicRecipe()
        val anyId = UUID.randomUUID().toString()

        assertEquals(failure(RemoteError.InvalidData), reviews.submitReview(anyId, recipe.id, 6, "Too good"))
        assertEquals(failure(RemoteError.InvalidData), reviews.submitReview(anyId, recipe.id, 3, "   "))
        assertEquals(failure(RemoteError.ReviewNotFound), reviews.updateReview(anyId, 3, "Edited"))
        // deleting a review that is not there is not an error, so a retry is safe
        assertEquals(RemoteResult.Success(Unit), reviews.deleteReview(anyId))
    }
}
