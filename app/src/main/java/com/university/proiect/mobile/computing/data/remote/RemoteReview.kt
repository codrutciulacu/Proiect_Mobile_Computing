package com.university.proiect.mobile.computing.data.remote

/**
 * A review as it is on the server (#63). It has more than the domain Review (id, recipe,
 * author id, dates) so the cache (#62) and the screen (#64) can store it, show "edited" and
 * offer edit/delete only on [isMine].
 */
data class RemoteReview(
    val id: String,
    val recipeId: String,
    val authorId: String,
    /** From profiles; null only if the author has no profile (should not happen after 0004). */
    val authorName: String?,
    val rating: Int,
    val comment: String,
    /** Epoch millis, set by the server. */
    val createdAt: Long,
    val updatedAt: Long,
    /** True when the signed-in user wrote it. */
    val isMine: Boolean
) {
    val isEdited: Boolean get() = updatedAt > createdAt
}
