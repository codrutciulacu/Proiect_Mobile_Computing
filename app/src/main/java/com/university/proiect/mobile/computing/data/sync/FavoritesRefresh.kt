package com.university.proiect.mobile.computing.data.sync

import com.university.proiect.mobile.computing.data.local.dao.RecipeDao
import com.university.proiect.mobile.computing.data.remote.FavoriteRemoteDataSource
import com.university.proiect.mobile.computing.data.remote.RemoteFavorite
import com.university.proiect.mobile.computing.data.remote.RemoteResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Downloads the user's favorites from the server into Room (#59), e.g. favorites marked on
 * another phone or before a reinstall.
 *
 * Runs after the recipes are downloaded (#25), because a favorite is stored on its recipe
 * row: a favorite whose recipe is not in Room is skipped and applied by a later run.
 * A downloaded favorite never replaces a local one that is not uploaded yet, or that is
 * already as new (see [RecipeDao.applyDownloadedFavorite]).
 *
 * The whole favorites list of the user is read on every run: it is one small row per
 * favorite recipe, so a "changed since" bookmark is not worth it yet.
 */
class FavoritesRefresh(
    private val remote: FavoriteRemoteDataSource,
    private val applyDownloaded: suspend (RemoteFavorite) -> Boolean
) {

    /** Writes the favorites into Room and returns how many rows changed. */
    suspend fun refresh(): Int =
        when (val result = remote.fetchFavoritesChangedSince(0)) {
            // Thrown so the sync run (#27) asks for a retry, like a failed recipe refresh.
            is RemoteResult.Failure -> throw FavoritesRefreshException(result.error.toString())
            is RemoteResult.Success -> result.value.count { applyDownloaded(it) }
        }

    companion object {
        /** The Room version, used by the app. */
        fun forRoom(
            remote: FavoriteRemoteDataSource,
            recipeDao: RecipeDao,
            dispatcher: CoroutineDispatcher = Dispatchers.IO
        ) = FavoritesRefresh(remote) { favorite ->
            withContext(dispatcher) {
                recipeDao.applyDownloadedFavorite(favorite.recipeId, favorite.isFavorite, favorite.updatedAt) > 0
            }
        }
    }
}

class FavoritesRefreshException(message: String) : Exception("Favorites refresh failed: $message")
