package com.university.proiect.mobile.computing.data.remote

/**
 * Favorite operations on the remote tier (#59), on the `favorites` table of the signed-in
 * user. Like the other remote data sources, calls never throw: they return a [RemoteResult].
 */
interface FavoriteRemoteDataSource {

    /**
     * The user's favorites (marked and unmarked) changed after [sinceMillis], oldest first.
     * Pass 0 to download all of them.
     */
    suspend fun fetchFavoritesChangedSince(sinceMillis: Long): RemoteResult<List<RemoteFavorite>>

    /** The user's favorite row for one recipe, or null if there is none. */
    suspend fun fetchFavorite(recipeId: String): RemoteResult<RemoteFavorite?>

    /**
     * Sets the favorite of [recipeId] to [isFavorite] with version [updatedAt]. It is a "set",
     * never a "toggle", so a retried upload gives the same result.
     *
     * Fails with [RemoteError.MissingReference] when the recipe is not on the server (yet):
     * the favorite can be uploaded after its recipe.
     */
    suspend fun upsertFavorite(recipeId: String, isFavorite: Boolean, updatedAt: Long): RemoteResult<UploadOutcome>
}
