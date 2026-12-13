package com.university.proiect.mobile.computing.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.university.proiect.mobile.computing.data.local.dao.ReviewDao
import com.university.proiect.mobile.computing.data.local.entity.ReviewEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The review cache (#62) on a real in-memory Room database. */
@RunWith(AndroidJUnit4::class)
class ReviewDaoTest {

    private lateinit var db: AppDatabase
    private lateinit var dao: ReviewDao

    private fun row(id: String, recipeId: String = "r1", createdAt: Long = 1L) = ReviewEntity(
        id = id, recipeId = recipeId, authorId = "u-$id", authorName = null, rating = 5,
        comment = "Nice", createdAt = createdAt, updatedAt = createdAt, isMine = false
    )

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.reviewDao()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun reviewsOfARecipeComeNewestFirst() = runTest {
        // No recipe row is needed: the cache has no foreign key to recipes.
        dao.replaceForRecipe("r1", listOf(row("old", createdAt = 1), row("new", createdAt = 5)))

        assertEquals(listOf("new", "old"), dao.observeForRecipe("r1").first().map { it.id })
    }

    @Test
    fun replaceDropsReviewsGoneFromTheServerAndKeepsOtherRecipes() = runTest {
        dao.replaceForRecipe("r1", listOf(row("a"), row("b")))
        dao.replaceForRecipe("r2", listOf(row("c", recipeId = "r2")))

        dao.replaceForRecipe("r1", listOf(row("b")))

        assertEquals(listOf("b"), dao.observeForRecipe("r1").first().map { it.id })
        assertEquals(listOf("c"), dao.observeForRecipe("r2").first().map { it.id })
    }

    @Test
    fun clearAllTablesEmptiesTheCache() = runTest {
        // Sign out (LocalUserData.clear) uses clearAllTables, so cached reviews go too.
        dao.upsert(row("a"))

        db.clearAllTables()

        assertTrue(dao.observeForRecipe("r1").first().isEmpty())
    }
}
