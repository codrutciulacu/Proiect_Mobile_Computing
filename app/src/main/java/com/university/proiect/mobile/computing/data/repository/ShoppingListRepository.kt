package com.university.proiect.mobile.computing.data.repository

import com.university.proiect.mobile.computing.model.ShoppingListItem
import kotlinx.coroutines.flow.Flow

/**
 * Shopping list generated from the meal plan, for the shopping-list ViewModel (#55).
 *
 * The list is computed from local data only, so it works offline, and it updates by
 * itself when meals are planned or removed, when a planned recipe is edited, and when an
 * item is checked or unchecked.
 *
 * Check-off state is stored on the device per period (startDay..endDay); see
 * ShoppingCheckEntity for what happens when the range or the planned meals change.
 */
interface ShoppingListRepository {

    /**
     * Merged ingredients of all meals planned from [startDay] to [endDay] (epoch days,
     * both inclusive), sorted by name, with [ShoppingListItem.isChecked] filled in.
     */
    fun observeShoppingList(startDay: Long, endDay: Long): Flow<List<ShoppingListItem>>

    /** The shopping list for the seven days starting at [weekStartDay]. */
    fun observeWeek(weekStartDay: Long): Flow<List<ShoppingListItem>> =
        observeShoppingList(weekStartDay, weekStartDay + 6)

    /** Checks or unchecks [item] in the period it was generated for. */
    suspend fun setChecked(startDay: Long, endDay: Long, item: ShoppingListItem, checked: Boolean)

    /** Unchecks every item of the period. */
    suspend fun clearChecked(startDay: Long, endDay: Long)
}
