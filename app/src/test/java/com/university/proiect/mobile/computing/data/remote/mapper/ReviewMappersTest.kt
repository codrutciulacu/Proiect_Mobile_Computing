package com.university.proiect.mobile.computing.data.remote.mapper

import com.university.proiect.mobile.computing.data.remote.RemoteReview
import com.university.proiect.mobile.computing.data.remote.dto.AuthorDto
import com.university.proiect.mobile.computing.data.remote.dto.NewReviewDto
import com.university.proiect.mobile.computing.data.remote.dto.ReviewDto
import com.university.proiect.mobile.computing.model.Review
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewMappersTest {

    private val json = Json { ignoreUnknownKeys = true }

    private fun dto(authorName: String? = "Cook 4f2a9c", updatedAt: Long = 1_000L) = ReviewDto(
        id = "rev1",
        recipeId = "r1",
        authorId = "user-b",
        rating = 4,
        comment = "Nice",
        createdAt = 1_000L,
        updatedAt = updatedAt,
        author = AuthorDto(authorName)
    )

    @Test
    fun serverJsonIsReadWithTheEmbeddedAuthor() {
        // the shape PostgREST returns for `*, author:profiles(display_name)`
        val row = """
            {"id":"rev1","recipe_id":"r1","author_id":"user-b","rating":4,"comment":"Nice",
             "created_at":1000,"updated_at":1000,"author":{"display_name":"Cook 4f2a9c"}}
        """.trimIndent()

        assertEquals(dto(), json.decodeFromString(ReviewDto.serializer(), row))
    }

    @Test
    fun newReviewSendsOnlyTheColumnsTheAppMayInsert() {
        val sent = json.encodeToJsonElement(NewReviewDto.serializer(), NewReviewDto("rev1", "r1", 5, "Great"))

        assertEquals(setOf("id", "recipe_id", "rating", "comment"), sent.jsonObject.keys)
    }

    @Test
    fun rowBecomesRemoteReview_markedAsMineOnlyForItsAuthor() {
        val mine = dto().toRemoteReview(currentUserId = "user-b")
        val other = dto().toRemoteReview(currentUserId = "user-a")

        assertEquals(
            RemoteReview(
                id = "rev1",
                recipeId = "r1",
                authorId = "user-b",
                authorName = "Cook 4f2a9c",
                rating = 4,
                comment = "Nice",
                createdAt = 1_000L,
                updatedAt = 1_000L,
                isMine = true
            ),
            mine
        )
        assertFalse(other.isMine)
    }

    @Test
    fun reviewIsEditedOnlyWhenUpdatedAfterCreation() {
        assertFalse(dto(updatedAt = 1_000L).toRemoteReview("x").isEdited)
        assertTrue(dto(updatedAt = 2_000L).toRemoteReview("x").isEdited)
    }

    @Test
    fun missingOrBlankAuthorNameFallsBackToAGenericName() {
        val noName = dto(authorName = "  ").toRemoteReview("x")

        assertNull(noName.authorName)
        assertEquals(Review(UNKNOWN_AUTHOR_NAME, 4, "Nice"), noName.toReview())
        assertEquals(Review("Cook 4f2a9c", 4, "Nice"), dto().toRemoteReview("x").toReview())
    }
}
