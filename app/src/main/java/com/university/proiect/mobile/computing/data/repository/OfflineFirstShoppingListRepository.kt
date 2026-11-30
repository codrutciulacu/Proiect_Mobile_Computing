package com.university.proiect.mobile.computing.data.repository

import com.university.proiect.mobile.computing.data.local.dao.ShoppingListDao
import com.university.proiect.mobile.computing.data.shopping.ShoppingListGenerator
import com.university.proiect.mobile.computing.model.ShoppingListItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/**
 * [ShoppingListRepository] backed by Room. Merging runs on [dispatcher] (Default: it is CPU
 * work, not I/O), never on the main thread.
 */
class OfflineFirstShoppingListRepository(
    private val shoppingListDao: ShoppingListDao,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default
) : ShoppingListRepository {

    override fun observeShoppingList(startDay: Long, endDay: Long): Flow<List<ShoppingListItem>> {
        require(startDay <= endDay) { "startDay must not be after endDay" }
        return shoppingListDao.observeIngredients(startDay, endDay)
            .map { ShoppingListGenerator.generate(it) }
            .distinctUntilChanged()
            .flowOn(dispatcher)
    }
}
