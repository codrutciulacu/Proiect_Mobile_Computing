package com.university.proiect.mobile.computing.data.repository

import com.university.proiect.mobile.computing.model.ShoppingListItem
import kotlinx.coroutines.flow.Flow

/**
 * Shopping list generated from the meal plan, for the shopping-list ViewModel (#55).
 *
 * The list is computed from local data only, so it works offline, and it updates by
 * itself when meals are planned or removed or when a planned recipe is edited.
 */
interface ShoppingListRepository {

    /**
     * Merged ingredients of all meals planned from [startDay] to [endDay] (epoch days,
     * both inclusive), sorted by name. See ShoppingListGenerator for the merge rules.
     */
    fun observeShoppingList(startDay: Long, endDay: Long): Flow<List<ShoppingListItem>>

    /** The shopping list for the seven days starting at [weekStartDay]. */
    fun observeWeek(weekStartDay: Long): Flow<List<ShoppingListItem>> =
        observeShoppingList(weekStartDay, weekStartDay + 6)
}
