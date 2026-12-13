package com.university.proiect.mobile.computing.data.repository

import com.university.proiect.mobile.computing.data.local.dao.ReviewDao
import com.university.proiect.mobile.computing.data.local.mapper.toEntity
import com.university.proiect.mobile.computing.data.local.mapper.toRemoteReview
import com.university.proiect.mobile.computing.data.remote.RemoteError
import com.university.proiect.mobile.computing.data.remote.RemoteResult
import com.university.proiect.mobile.computing.data.remote.RemoteReview
import com.university.proiect.mobile.computing.data.remote.ReviewRemoteDataSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * [ReviewRepository] that keeps the last list read from Supabase in Room (#62).
 *
 * @param idGenerator id of a new review, made on the phone so a retried submit cannot
 *   create a second review (#63); injected so tests get fixed ids.
 */
class OfflineFirstReviewRepository(
    private val reviewDao: ReviewDao,
    private val remote: ReviewRemoteDataSource,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() }
) : ReviewRepository {

    override fun observeReviews(recipeId: String): Flow<List<RemoteReview>> =
        reviewDao.observeForRecipe(recipeId)
            .map { rows -> rows.map { it.toRemoteReview() } }
            .distinctUntilChanged()
            .flowOn(dispatcher)

    override suspend fun refresh(recipeId: String): RemoteResult<Unit> = withContext(dispatcher) {
        when (val result = remote.fetchReviews(recipeId)) {
            is RemoteResult.Success -> {
                reviewDao.replaceForRecipe(recipeId, result.value.map { it.toEntity() })
                RemoteResult.Success(Unit)
            }
            is RemoteResult.Failure -> {
                // Offline or server error: keep the cached list so the screen still shows it.
                if (result.error == RemoteError.RecipeUnavailable) reviewDao.deleteForRecipe(recipeId)
                result
            }
        }
    }

    override suspend fun submitReview(recipeId: String, rating: Int, comment: String): RemoteResult<RemoteReview> =
        withContext(dispatcher) {
            remote.submitReview(idGenerator(), recipeId, rating, comment)
                .also { if (it is RemoteResult.Success) reviewDao.upsert(it.value.toEntity()) }
        }

    override suspend fun updateReview(id: String, rating: Int, comment: String): RemoteResult<RemoteReview> =
        withContext(dispatcher) {
            val result = remote.updateReview(id, rating, comment)
            when {
                result is RemoteResult.Success -> reviewDao.upsert(result.value.toEntity())
                // Deleted on the server (e.g. from another phone): drop the stale copy.
                result is RemoteResult.Failure && result.error == RemoteError.ReviewNotFound -> reviewDao.deleteById(id)
            }
            result
        }

    override suspend fun deleteReview(id: String): RemoteResult<Unit> = withContext(dispatcher) {
        remote.deleteReview(id)
            .also { if (it is RemoteResult.Success) reviewDao.deleteById(id) }
    }
}
