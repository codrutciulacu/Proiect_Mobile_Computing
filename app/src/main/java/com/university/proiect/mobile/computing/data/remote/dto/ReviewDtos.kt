package com.university.proiect.mobile.computing.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A row of `reviews`, read with `*, author:profiles(display_name)` (#63). */
@Serializable
data class ReviewDto(
    val id: String,
    @SerialName("recipe_id") val recipeId: String,
    @SerialName("author_id") val authorId: String,
    val rating: Int,
    val comment: String,
    @SerialName("created_at") val createdAt: Long,
    @SerialName("updated_at") val updatedAt: Long,
    /** The author's profile, embedded through the author_id foreign key. */
    val author: AuthorDto? = null
)

@Serializable
data class AuthorDto(
    @SerialName("display_name") val displayName: String? = null
)

/**
 * What the app sends for a new review: only the columns it is allowed to insert. The server
 * sets author_id (auth.uid()), created_at and updated_at.
 */
@Serializable
data class NewReviewDto(
    val id: String,
    @SerialName("recipe_id") val recipeId: String,
    val rating: Int,
    val comment: String
)

/** The recipe columns needed to decide whether it can be reviewed. */
@Serializable
data class RecipeAccessDto(
    val id: String,
    @SerialName("owner_id") val ownerId: String,
    @SerialName("is_public") val isPublic: Boolean,
    @SerialName("is_deleted") val isDeleted: Boolean
)
