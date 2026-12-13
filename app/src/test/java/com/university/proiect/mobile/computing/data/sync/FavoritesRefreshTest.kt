package com.university.proiect.mobile.computing.data.sync

import com.university.proiect.mobile.computing.data.remote.FavoriteRemoteDataSource
import com.university.proiect.mobile.computing.data.remote.RemoteError
import com.university.proiect.mobile.computing.data.remote.RemoteFavorite
import com.university.proiect.mobile.computing.data.remote.RemoteResult
import com.university.proiect.mobile.computing.data.remote.UploadOutcome
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Download of favorites (#59), with a fake server and a fake "write into Room". */
class FavoritesRefreshTest {

    private class FakeRemote(var answer: RemoteResult<List<RemoteFavorite>>) : FavoriteRemoteDataSource {
        var askedSince: Long? = null
        override suspend fun fetchFavoritesChangedSince(sinceMillis: Long): RemoteResult<List<RemoteFavorite>> {
            askedSince = sinceMillis
            return answer
        }
        override suspend fun fetchFavorite(recipeId: String) = RemoteResult.Success<RemoteFavorite?>(null)
        override suspend fun upsertFavorite(recipeId: String, isFavorite: Boolean, updatedAt: Long) =
            RemoteResult.Success(UploadOutcome.SAVED)
    }

    private val onServer = listOf(
        RemoteFavorite("r1", isFavorite = true, updatedAt = 1_000),
        RemoteFavorite("r2", isFavorite = false, updatedAt = 2_000),
        RemoteFavorite("not-in-room", isFavorite = true, updatedAt = 3_000)
    )

    @Test
    fun everyServerFavoriteIsOfferedToRoomAndChangedRowsAreCounted() = runTest {
        val remote = FakeRemote(RemoteResult.Success(onServer))
        val offered = mutableListOf<RemoteFavorite>()
        val refresh = FavoritesRefresh(remote) { favorite ->
            offered += favorite
            favorite.recipeId != "not-in-room" // Room has no row for that recipe
        }

        val changed = refresh.refresh()

        assertEquals(0L, remote.askedSince) // the whole list, every time
        assertEquals(onServer, offered)
        assertEquals(2, changed)
    }

    @Test
    fun serverErrorIsThrownSoTheSyncRunRetries() = runTest {
        val refresh = FavoritesRefresh(FakeRemote(RemoteResult.Failure(RemoteError.NoNetwork))) { true }

        val error = runCatching { refresh.refresh() }.exceptionOrNull()

        assertTrue(error is FavoritesRefreshException)
    }
}
