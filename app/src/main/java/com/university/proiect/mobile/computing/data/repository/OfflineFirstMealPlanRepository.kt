package com.university.proiect.mobile.computing.data.repository

import com.university.proiect.mobile.computing.data.local.dao.MealPlanDao
import com.university.proiect.mobile.computing.data.local.mapper.toDomain
import com.university.proiect.mobile.computing.model.MealPlanEntry
import com.university.proiect.mobile.computing.model.MealSlot
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * [MealPlanRepository] backed by Room. Constructor parameters have the same role as in
 * [OfflineFirstRecipeRepository].
 */
class OfflineFirstMealPlanRepository(
    private val mealPlanDao: MealPlanDao,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::currentTimeMillis,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() }
) : MealPlanRepository {

    override fun observeRange(startDay: Long, endDay: Long): Flow<List<MealPlanEntry>> {
        require(startDay <= endDay) { "startDay must not be after endDay" }
        return mealPlanDao.observeRange(startDay, endDay)
            .map { rows -> rows.map { it.toDomain() } }
            .distinctUntilChanged()
            .flowOn(dispatcher)
    }

    override fun observeSlot(day: Long, slot: MealSlot): Flow<MealPlanEntry?> =
        mealPlanDao.observeSlot(day, slot)
            .map { it?.toDomain() }
            .distinctUntilChanged()
            .flowOn(dispatcher)

    override suspend fun assignRecipe(day: Long, slot: MealSlot, recipeId: String): String =
        withContext(dispatcher) {
            mealPlanDao.assign(
                day = day,
                slot = slot,
                recipeId = recipeId,
                newId = idGenerator(),
                updatedAt = clock()
            )
        }

    override suspend fun removeMeal(mealId: String) = withContext(dispatcher) {
        mealPlanDao.markDeleted(mealId, updatedAt = clock())
    }
}
