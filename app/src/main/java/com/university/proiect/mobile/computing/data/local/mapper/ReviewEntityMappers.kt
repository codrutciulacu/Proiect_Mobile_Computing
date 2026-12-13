package com.university.proiect.mobile.computing.data.local.mapper

import com.university.proiect.mobile.computing.data.local.entity.ReviewEntity
import com.university.proiect.mobile.computing.data.remote.RemoteReview

/** Cache row -> the review model the screens use (#64). */
fun ReviewEntity.toRemoteReview(): RemoteReview = RemoteReview(
    id = id,
    recipeId = recipeId,
    authorId = authorId,
    authorName = authorName,
    rating = rating,
    comment = comment,
    createdAt = createdAt,
    updatedAt = updatedAt,
    isMine = isMine
)

/** Review read from the server -> cache row. */
fun RemoteReview.toEntity(): ReviewEntity = ReviewEntity(
    id = id,
    recipeId = recipeId,
    authorId = authorId,
    authorName = authorName,
    rating = rating,
    comment = comment,
    createdAt = createdAt,
    updatedAt = updatedAt,
    isMine = isMine
)
