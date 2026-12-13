package com.university.proiect.mobile.computing.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * One ingredient line of a recipe.
 *
 * Deleting a recipe row deletes its ingredients too ([ForeignKey.CASCADE]); an ingredient
 * has no meaning without its recipe.
 */
@Entity(
    tableName = "ingredients",
    foreignKeys = [
        ForeignKey(
            entity = RecipeEntity::class,
            parentColumns = ["id"],
            childColumns = ["recipe_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    // Index on the foreign key avoids a full table scan on every recipe delete/update,
    // and makes ingredient-name search (#14) cheaper.
    indices = [Index("recipe_id"), Index("name")]
)
data class IngredientEntity(
    /**
     * Random UUID made on the phone when the ingredient row is created (#25, agreed in #76),
     * so ingredients from two phones never clash on the server. Was an auto-increment Long
     * before database version 5.
     */
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    @ColumnInfo(name = "recipe_id")
    val recipeId: String,
    /** Keeps ingredients in the order the user entered them. */
    val position: Int,
    /** Display text, e.g. "Spaghetti" or "250g Spaghetti" when quantity is unknown. */
    val name: String,
    /** Optional structured amount, used to merge lines in the shopping list (#20). */
    val quantity: Double? = null,
    val unit: String? = null
)
