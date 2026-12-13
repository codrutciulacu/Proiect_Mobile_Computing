package com.university.proiect.mobile.computing.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One row per recipe. Ingredients live in their own table ([IngredientEntity]).
 *
 * The id is a String (UUID for recipes created on the device) so the same id can be used
 * locally and in Supabase without remapping during sync.
 */
@Entity(
    tableName = "recipes",
    indices = [Index("title")]
)
data class RecipeEntity(
    @PrimaryKey
    val id: String,
    val title: String,
    @ColumnInfo(name = "prep_time_minutes")
    val prepTimeMinutes: Int,
    val calories: Int,
    /** Steps joined with a newline; split back into a list by the mapper. */
    val instructions: String,
    val category: String,
    val rating: Double,
    @ColumnInfo(name = "is_favorite")
    val isFavorite: Boolean = false,

    // Sync bookkeeping (used by #24). Added now so the schema does not need a migration later.
    /** Last local change, in epoch millis. */
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
    /** True while a local create/edit/delete has not been uploaded yet. */
    @ColumnInfo(name = "pending_sync")
    val pendingSync: Boolean = false,
    /** Soft delete: the row is hidden from the UI but kept until the deletion is synced. */
    @ColumnInfo(name = "is_deleted")
    val isDeleted: Boolean = false,

    // Favorite sync (#59). The favorite has its own version and pending flag, so marking a
    // favorite does not re-upload the recipe, and editing the recipe does not upload the favorite.
    /** Last local (or downloaded) change of [isFavorite], in epoch millis. */
    @ColumnInfo(name = "favorite_updated_at", defaultValue = "0")
    val favoriteUpdatedAt: Long = 0,
    /** True while a favorite mark/unmark has not been uploaded to the `favorites` table yet. */
    @ColumnInfo(name = "favorite_pending", defaultValue = "0")
    val favoritePending: Boolean = false
)
