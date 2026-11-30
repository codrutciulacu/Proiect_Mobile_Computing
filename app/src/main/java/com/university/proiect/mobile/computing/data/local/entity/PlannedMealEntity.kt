package com.university.proiect.mobile.computing.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.university.proiect.mobile.computing.model.MealSlot

/**
 * One recipe assigned to a (day, slot) pair in the weekly planner.
 *
 * Rules:
 * - One recipe per slot: the unique index on (epoch_day, slot) rejects a second row for the
 *   same slot. Replacing or moving a meal updates the existing row instead of inserting.
 *   A soft-deleted row still occupies its slot, so re-assigning that slot reuses the row
 *   and clears [isDeleted].
 * - Deleting a recipe row also deletes its planned meals ([ForeignKey.CASCADE]), so the
 *   planner never points at a missing recipe.
 *
 * [slot] is stored as the enum name ("BREAKFAST", ...), which Room handles without a converter.
 */
@Entity(
    tableName = "planned_meals",
    foreignKeys = [
        ForeignKey(
            entity = RecipeEntity::class,
            parentColumns = ["id"],
            childColumns = ["recipe_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["epoch_day", "slot"], unique = true),
        Index("recipe_id")
    ]
)
data class PlannedMealEntity(
    @PrimaryKey
    val id: String,
    /** Days since 1970-01-01, see [com.university.proiect.mobile.computing.model.PlannedMeal]. */
    @ColumnInfo(name = "epoch_day")
    val epochDay: Long,
    val slot: MealSlot,
    @ColumnInfo(name = "recipe_id")
    val recipeId: String,

    // Sync bookkeeping, same meaning as in RecipeEntity (#24).
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
    @ColumnInfo(name = "pending_sync")
    val pendingSync: Boolean = false,
    @ColumnInfo(name = "is_deleted")
    val isDeleted: Boolean = false
)
