package com.university.proiect.mobile.computing.data.repository

import com.university.proiect.mobile.computing.data.local.dao.ReviewDao
import com.university.proiect.mobile.computing.data.local.entity.ReviewEntity
import com.university.proiect.mobile.computing.data.remote.RemoteError
import com.university.proiect.mobile.computing.data.remote.RemoteResult
import com.university.proiect.mobile.computing.data.remote.RemoteReview
import com.university.proiect.mobile.computing.data.remote.ReviewRemoteDataSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Cache rules of #62, with an in-memory DAO and a fake server. */
class OfflineFirstReviewRepositoryTest {

    private val dispatcher = StandardTestDispatcher()
    private val dao = FakeReviewDao()
    private val remote = FakeReviewRemote()
    private val repository = OfflineFirstReviewRepository(dao, remote, dispatcher, idGenerator = { "new-id" })

    private fun review(id: String, recipeId: String = "r1", createdAt: Long = 1L, rating: Int = 5) =
        RemoteReview(
            id = id, recipeId = recipeId, authorId = "u-$id", authorName = "Cook $id",
            rating = rating, comment = "Nice", createdAt = createdAt, updatedAt = createdAt, isMine = false
        )

    private fun test(block: suspend TestScope.() -> Unit) = runTest(dispatcher) { block() }

    @Test
    fun refreshReplacesTheCachedList() = test {
        dao.replaceForRecipe("r1", listOf(review("old").toRow()))
        remote.fetchResult = RemoteResult.Success(listOf(review("a", createdAt = 2), review("b", createdAt = 1)))

        assertEquals(RemoteResult.Success(Unit), repository.refresh("r1"))

        assertEquals(listOf("a", "b"), repository.observeReviews("r1").first().map { it.id })
    }

    @Test
    fun offlineRefreshKeepsTheCache() = test {
        dao.replaceForRecipe("r1", listOf(review("a").toRow()))
        remote.fetchResult = RemoteResult.Failure(RemoteError.NoNetwork)

        assertEquals(RemoteResult.Failure(RemoteError.NoNetwork), repository.refresh("r1"))

        assertEquals(listOf("a"), repository.observeReviews("r1").first().map { it.id })
    }

    @Test
    fun unavailableRecipeDropsOnlyItsReviews() = test {
        dao.replaceForRecipe("r1", listOf(review("a").toRow()))
        dao.replaceForRecipe("r2", listOf(review("b", recipeId = "r2").toRow()))
        remote.fetchResult = RemoteResult.Failure(RemoteError.RecipeUnavailable)

        repository.refresh("r1")

        assertTrue(repository.observeReviews("r1").first().isEmpty())
        assertEquals(listOf("b"), repository.observeReviews("r2").first().map { it.id })
    }

    @Test
    fun submitSendsAPhoneIdAndCachesTheSavedReview() = test {
        assertTrue(repository.submitReview("r1", 4, "Good") is RemoteResult.Success)

        assertEquals("new-id", remote.submittedIds.single())
        assertEquals(listOf("new-id"), repository.observeReviews("r1").first().map { it.id })
    }

    @Test
    fun failedSubmitChangesNothing() = test {
        remote.writeError = RemoteError.NoNetwork

        assertEquals(RemoteResult.Failure(RemoteError.NoNetwork), repository.submitReview("r1", 4, "Good"))
        assertTrue(repository.observeReviews("r1").first().isEmpty())
    }

    @Test
    fun updateCachesTheNewRating() = test {
        dao.replaceForRecipe("r1", listOf(review("a").toRow()))

        repository.updateReview("a", 2, "Changed")

        assertEquals(2, repository.observeReviews("r1").first().single().rating)
    }

    @Test
    fun updateOfAReviewGoneFromTheServerDropsIt() = test {
        dao.replaceForRecipe("r1", listOf(review("a").toRow()))
        remote.writeError = RemoteError.ReviewNotFound

        repository.updateReview("a", 2, "Changed")

        assertTrue(repository.observeReviews("r1").first().isEmpty())
    }

    @Test
    fun deleteRemovesFromCacheOnlyAfterTheServerAgrees() = test {
        dao.replaceForRecipe("r1", listOf(review("a").toRow()))
        remote.writeError = RemoteError.NoNetwork
        repository.deleteReview("a")
        assertEquals(1, repository.observeReviews("r1").first().size)

        remote.writeError = null
        repository.deleteReview("a")
        assertTrue(repository.observeReviews("r1").first().isEmpty())
    }

    private fun RemoteReview.toRow() = ReviewEntity(
        id, recipeId, authorId, authorName, rating, comment, createdAt, updatedAt, isMine
    )

    /** Keeps rows in a map; same order as the real query (newest first). */
    private class FakeReviewDao : ReviewDao() {
        private val rows = MutableStateFlow<Map<String, ReviewEntity>>(emptyMap())

        override fun observeForRecipe(recipeId: String): Flow<List<ReviewEntity>> = rows.map { all ->
            all.values.filter { it.recipeId == recipeId }
                .sortedWith(compareByDescending<ReviewEntity> { it.createdAt }.thenBy { it.id })
        }

        override suspend fun upsert(review: ReviewEntity) { rows.value = rows.value + (review.id to review) }
        override suspend fun upsertAll(reviews: List<ReviewEntity>) { reviews.forEach { upsert(it) } }
        override suspend fun deleteById(id: String) { rows.value = rows.value - id }
        override suspend fun deleteForRecipe(recipeId: String) {
            rows.value = rows.value.filterValues { it.recipeId != recipeId }
        }
    }

    private inner class FakeReviewRemote : ReviewRemoteDataSource {
        var fetchResult: RemoteResult<List<RemoteReview>> = RemoteResult.Success(emptyList())
        var writeError: RemoteError? = null
        val submittedIds = mutableListOf<String>()

        override suspend fun fetchReviews(recipeId: String) = fetchResult

        override suspend fun submitReview(id: String, recipeId: String, rating: Int, comment: String): RemoteResult<RemoteReview> {
            writeError?.let { return RemoteResult.Failure(it) }
            submittedIds += id
            return RemoteResult.Success(review(id, recipeId, rating = rating).copy(comment = comment, isMine = true))
        }

        override suspend fun updateReview(id: String, rating: Int, comment: String): RemoteResult<RemoteReview> {
            writeError?.let { return RemoteResult.Failure(it) }
            return RemoteResult.Success(review(id, rating = rating).copy(comment = comment, updatedAt = 9L, isMine = true))
        }

        override suspend fun deleteReview(id: String): RemoteResult<Unit> =
            writeError?.let { RemoteResult.Failure(it) } ?: RemoteResult.Success(Unit)
    }
}
