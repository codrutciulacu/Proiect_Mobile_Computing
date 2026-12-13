package com.university.proiect.mobile.computing.data.remote

import com.university.proiect.mobile.computing.data.remote.dto.RecipeDto
import com.university.proiect.mobile.computing.data.remote.mapper.toDto
import com.university.proiect.mobile.computing.data.remote.mapper.toIngredientDtos
import com.university.proiect.mobile.computing.data.remote.mapper.toRemoteRecipe
import com.university.proiect.mobile.computing.model.Recipe
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * [RecipeRemoteDataSource] on the Supabase tables `recipes` and `ingredients` (#22).
 * The client and the dispatcher come through the constructor, so tests and DI (Hilt, #67)
 * can pass their own.
 */
class SupabaseRecipeRemoteDataSource(
    private val client: SupabaseClient,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : RecipeRemoteDataSource {

    override suspend fun fetchRecipesChangedSince(sinceMillis: Long): RemoteResult<List<RemoteRecipe>> =
        client.callAsUser(ioDispatcher) { userId ->
            client.from(RECIPES).select(RECIPE_WITH_INGREDIENTS) {
                filter {
                    eq("owner_id", userId) // public recipes of others are not synced here (#59)
                    gt("updated_at", sinceMillis)
                }
                order("updated_at", Order.ASCENDING)
            }.decodeList<RecipeDto>().map { it.toRemoteRecipe() }
        }

    override suspend fun fetchRecipe(id: String): RemoteResult<RemoteRecipe?> =
        client.callAsUser(ioDispatcher) {
            findRecipeRow(id, RECIPE_WITH_INGREDIENTS)?.toRemoteRecipe()
        }

    override suspend fun upsertRecipe(recipe: Recipe, updatedAt: Long): RemoteResult<UploadOutcome> =
        client.callAsUser(ioDispatcher) {
            val saved = client.from(RECIPES).upsert(recipe.toDto(updatedAt)) {
                defaultToNull = false // columns we do not send (owner_id) keep their default
                select()
            }.decodeList<RecipeDto>()

            if (saved.isEmpty()) {
                // The trigger kept the server row. If it has exactly our version, it is our own
                // earlier upload that stopped before the ingredients, so we finish it below.
                val onServer = findRecipeRow(recipe.id, Columns.ALL)
                if (onServer?.updatedAt != updatedAt) return@callAsUser UploadOutcome.SERVER_IS_NEWER
            }

            // The ingredient list is replaced as a whole (docs/backend-contract.md).
            client.from(INGREDIENTS).delete { filter { eq("recipe_id", recipe.id) } }
            client.from(INGREDIENTS).insert(recipe.toIngredientDtos()) { defaultToNull = false }
            UploadOutcome.SAVED
        }

    override suspend fun deleteRecipe(id: String, updatedAt: Long): RemoteResult<UploadOutcome> =
        client.callAsUser(ioDispatcher) {
            val changed = client.from(RECIPES).update({
                set("is_deleted", true)
                set("updated_at", updatedAt)
            }) {
                select()
                filter { eq("id", id) }
            }.decodeList<RecipeDto>()

            when {
                changed.isNotEmpty() -> UploadOutcome.SAVED
                findRecipeRow(id, Columns.ALL) == null -> UploadOutcome.NOT_ON_SERVER
                else -> UploadOutcome.SERVER_IS_NEWER
            }
        }

    private suspend fun findRecipeRow(id: String, columns: Columns): RecipeDto? =
        client.from(RECIPES).select(columns) { filter { eq("id", id) } }
            .decodeSingleOrNull<RecipeDto>()

    private companion object {
        const val RECIPES = "recipes"
        const val INGREDIENTS = "ingredients"
        val RECIPE_WITH_INGREDIENTS = Columns.raw("*, ingredients(*)")
    }
}
