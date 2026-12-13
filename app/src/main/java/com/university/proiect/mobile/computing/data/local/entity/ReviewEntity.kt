package com.university.proiect.mobile.computing.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A review as last read from the server (#62), so reviews can be shown offline.
 *
 * Rules:
 * - Cache only: reviews are written straight to Supabase (#63), so there is no
 *   pending_sync / is_deleted here. A refresh replaces the whole list of a recipe.
 * - No foreign key to recipes: a public recipe of another user may not be in Room.
 * - [isMine] is decided when the list is read. Sign out clears all tables, so it
 *   cannot leak to another account on the same phone.
 */
@Entity(
    tableName = "reviews",
    indices = [Index("recipe_id")]
)
data class ReviewEntity(
    @PrimaryKey
    val id: String,
    @ColumnInfo(name = "recipe_id")
    val recipeId: String,
    @ColumnInfo(name = "author_id")
    val authorId: String,
    @ColumnInfo(name = "author_name")
    val authorName: String?,
    val rating: Int,
    val comment: String,
    /** Epoch millis, set by the server. */
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
    @ColumnInfo(name = "is_mine")
    val isMine: Boolean
)
