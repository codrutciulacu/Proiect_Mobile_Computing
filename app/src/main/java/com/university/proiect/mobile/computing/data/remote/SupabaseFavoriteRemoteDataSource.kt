package com.university.proiect.mobile.computing.data.remote

import com.university.proiect.mobile.computing.data.remote.dto.FavoriteDto
import com.university.proiect.mobile.computing.data.remote.mapper.favoriteDto
import com.university.proiect.mobile.computing.data.remote.mapper.toRemoteFavorite
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.Serializable

/**
 * [FavoriteRemoteDataSource] on the Supabase table `favorites` (#59).
 *
 * Last write wins is enforced by the keep_newer_version trigger on the server: an upload with
 * an older (or equal) updated_at is ignored and the upsert returns no row.
 */
class SupabaseFavoriteRemoteDataSource(
    private val client: SupabaseClient,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : FavoriteRemoteDataSource {

    override suspend fun fetchFavoritesChangedSince(sinceMillis: Long): RemoteResult<List<RemoteFavorite>> =
        client.callAsUser(ioDispatcher) { userId ->
            client.from(FAVORITES).select {
                filter {
                    eq("user_id", userId)
                    gt("updated_at", sinceMillis)
                }
                order("updated_at", Order.ASCENDING)
            }.decodeList<FavoriteDto>().map { it.toRemoteFavorite() }
        }

    override suspend fun fetchFavorite(recipeId: String): RemoteResult<RemoteFavorite?> =
        client.callAsUser(ioDispatcher) { userId -> findFavoriteRow(userId, recipeId)?.toRemoteFavorite() }

    override suspend fun upsertFavorite(
        recipeId: String,
        isFavorite: Boolean,
        updatedAt: Long
    ): RemoteResult<UploadOutcome> {
        val result = client.callAsUser(ioDispatcher) { userId ->
            // The primary key (user_id, recipe_id) is the conflict target, so this is
            // "insert, or update the row this user already has for the recipe".
            val saved = client.from(FAVORITES).upsert(favoriteDto(userId, recipeId, isFavorite, updatedAt)) {
                defaultToNull = false
                select()
            }.decodeList<FavoriteDto>()

            if (saved.isNotEmpty()) return@callAsUser UploadOutcome.SAVED
            // The trigger kept the server row. If it is exactly what we sent, it is our own
            // earlier upload (e.g. the answer was lost), so it counts as saved.
            val onServer = findFavoriteRow(userId, recipeId)
            if (onServer?.updatedAt == updatedAt && onServer.isFavorite == isFavorite) UploadOutcome.SAVED
            else UploadOutcome.SERVER_IS_NEWER
        }
        // RLS only accepts favorites on a recipe the user can see (own or public). A recipe
        // that is not uploaded yet shows up as Forbidden: report it as MissingReference, which
        // can be retried after the recipe is uploaded (same as planned meals).
        if (result is RemoteResult.Failure && result.error == RemoteError.Forbidden &&
            !isRecipeVisibleOnServer(recipeId)
        ) {
            return RemoteResult.Failure(RemoteError.MissingReference)
        }
        return result
    }

    private suspend fun findFavoriteRow(userId: String, recipeId: String): FavoriteDto? =
        client.from(FAVORITES).select {
            filter {
                eq("user_id", userId)
                eq("recipe_id", recipeId)
            }
        }.decodeSingleOrNull<FavoriteDto>()

    /** False also when the check itself fails, so the upload is treated as retryable. */
    private suspend fun isRecipeVisibleOnServer(recipeId: String): Boolean {
        val check = client.callAsUser(ioDispatcher) {
            client.from(RECIPES).select(Columns.raw("id")) { filter { eq("id", recipeId) } }
                .decodeList<IdRow>().isNotEmpty()
        }
        return check is RemoteResult.Success && check.value
    }

    @Serializable
    private data class IdRow(val id: String)

    private companion object {
        const val FAVORITES = "favorites"
        const val RECIPES = "recipes"
    }
}
