package com.university.proiect.mobile.computing.data.repository

import com.university.proiect.mobile.computing.data.local.dao.ShoppingListDao
import com.university.proiect.mobile.computing.data.local.entity.ShoppingCheckEntity
import com.university.proiect.mobile.computing.data.shopping.ShoppingListGenerator
import com.university.proiect.mobile.computing.model.ShoppingListItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * [ShoppingListRepository] backed by Room. Merging runs on [dispatcher] (Default: it is CPU
 * work, not I/O), never on the main thread.
 */
class OfflineFirstShoppingListRepository(
    private val shoppingListDao: ShoppingListDao,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val clock: () -> Long = System::currentTimeMillis
) : ShoppingListRepository {

    override fun observeShoppingList(startDay: Long, endDay: Long): Flow<List<ShoppingListItem>> {
        require(startDay <= endDay) { "startDay must not be after endDay" }
        val generated = shoppingListDao.observeIngredients(startDay, endDay)
            .map { ShoppingListGenerator.generate(it) }
        val checks = shoppingListDao.observeChecks(startDay, endDay)
            .map { rows -> rows.associate { it.itemKey to it.checkedAmounts } }

        return combine(generated, checks) { items, checkedAmounts ->
            items.map { item ->
                // Checked only if it was checked for the amount needed now.
                item.copy(isChecked = checkedAmounts[item.key] == item.amountSignature)
            }
        }
            .distinctUntilChanged()
            .flowOn(dispatcher)
    }

    override suspend fun setChecked(
        startDay: Long,
        endDay: Long,
        item: ShoppingListItem,
        checked: Boolean
    ) = withContext(dispatcher) {
        if (checked) {
            shoppingListDao.upsertCheck(
                ShoppingCheckEntity(
                    itemKey = item.key,
                    startDay = startDay,
                    endDay = endDay,
                    checkedAmounts = item.amountSignature,
                    checkedAt = clock()
                )
            )
        } else {
            shoppingListDao.deleteCheck(item.key, startDay, endDay)
        }
    }

    override suspend fun clearChecked(startDay: Long, endDay: Long) = withContext(dispatcher) {
        shoppingListDao.clearChecks(startDay, endDay)
    }
}
