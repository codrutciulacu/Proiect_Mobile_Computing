package com.university.proiect.mobile.computing.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity

/**
 * "This shopping-list item is checked off", stored on the device only (not synced).
 *
 * Behaviour rules (#60):
 * - Checks belong to one period: the same item in another week, or in a different date
 *   range, starts unchecked. That is why the period is part of the primary key.
 * - [checkedAmounts] is the item's amount text when it was checked. If planning more meals
 *   later changes the amount (e.g. 250 g -> 500 g of spaghetti), the item shows as
 *   unchecked again, because the user has not bought the extra amount yet.
 * - An item that disappears from the list (its meals were removed) keeps its row; if it
 *   comes back with the same amount it is still checked.
 */
@Entity(
    tableName = "shopping_checks",
    primaryKeys = ["item_key", "start_day", "end_day"]
)
data class ShoppingCheckEntity(
    @ColumnInfo(name = "item_key")
    val itemKey: String,
    @ColumnInfo(name = "start_day")
    val startDay: Long,
    @ColumnInfo(name = "end_day")
    val endDay: Long,
    @ColumnInfo(name = "checked_amounts")
    val checkedAmounts: String,
    @ColumnInfo(name = "checked_at")
    val checkedAt: Long
)
