package com.university.proiect.mobile.computing.data.remote.mapper

import com.university.proiect.mobile.computing.data.remote.RemoteReview
import com.university.proiect.mobile.computing.data.remote.dto.ReviewDto
import com.university.proiect.mobile.computing.model.Review

/** Shown when a review has no author name. */
const val UNKNOWN_AUTHOR_NAME = "Anonymous cook"

/** Server row -> remote model; [currentUserId] decides [RemoteReview.isMine]. */
fun ReviewDto.toRemoteReview(currentUserId: String): RemoteReview = RemoteReview(
    id = id,
    recipeId = recipeId,
    authorId = authorId,
    authorName = author?.displayName?.takeIf { it.isNotBlank() },
    rating = rating,
    comment = comment,
    createdAt = createdAt,
    updatedAt = updatedAt,
    isMine = authorId == currentUserId
)

/** Remote model -> domain Review, as shown on the recipe screen. */
fun RemoteReview.toReview(): Review = Review(
    author = authorName ?: UNKNOWN_AUTHOR_NAME,
    rating = rating,
    comment = comment
)
