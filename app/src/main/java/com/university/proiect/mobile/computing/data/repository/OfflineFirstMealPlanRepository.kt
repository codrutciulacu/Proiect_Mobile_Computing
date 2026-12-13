package com.university.proiect.mobile.computing.data.repository

import com.university.proiect.mobile.computing.data.local.dao.MealPlanDao
import com.university.proiect.mobile.computing.data.local.dao.MoveOutcome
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
import java.util.TimeZone
import java.util.UUID

/**
 * [MealPlanRepository] backed by Room. Constructor parameters have the same role as in
 * [OfflineFirstRecipeRepository].
 *
 * @param today the current day as an epoch day in the user's time zone; injected so tests
 *   do not depend on the real date.
 * @param requestSync called after every successful write (#28). A rejected action (day in the
 *   past, slot occupied, ...) changed nothing, so it does not ask for a sync.
 */
class OfflineFirstMealPlanRepository(
    private val mealPlanDao: MealPlanDao,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::currentTimeMillis,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
    private val today: () -> Long = { localEpochDay(System.currentTimeMillis()) },
    private val requestSync: () -> Unit = {}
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

    override suspend fun assignRecipe(day: Long, slot: MealSlot, recipeId: String): MealPlanResult =
        withContext(dispatcher) {
            val result = when {
                day < today() -> MealPlanResult.DayInPast
                !mealPlanDao.isRecipeAvailable(recipeId) -> MealPlanResult.RecipeNotFound
                else -> MealPlanResult.Success(
                    mealPlanDao.assign(
                        day = day,
                        slot = slot,
                        recipeId = recipeId,
                        newId = idGenerator(),
                        updatedAt = clock()
                    )
                )
            }
            result.alsoRequestSyncOnSuccess()
        }

    override suspend fun moveMeal(mealId: String, toDay: Long, toSlot: MealSlot): MealPlanResult =
        withContext(dispatcher) {
            if (toDay < today()) return@withContext MealPlanResult.DayInPast
            val result = when (val outcome = mealPlanDao.move(mealId, toDay, toSlot, idGenerator(), clock())) {
                is MoveOutcome.Moved -> MealPlanResult.Success(outcome.mealId)
                MoveOutcome.SourceMissing -> MealPlanResult.MealNotFound
                MoveOutcome.TargetOccupied -> MealPlanResult.SlotOccupied
            }
            result.alsoRequestSyncOnSuccess()
        }

    override suspend fun removeMeal(mealId: String): MealPlanResult = withContext(dispatcher) {
        val result = if (mealPlanDao.markDeleted(mealId, updatedAt = clock()) > 0) {
            MealPlanResult.Success(mealId)
        } else {
            MealPlanResult.MealNotFound
        }
        result.alsoRequestSyncOnSuccess()
    }

    private fun MealPlanResult.alsoRequestSyncOnSuccess(): MealPlanResult {
        if (this is MealPlanResult.Success) requestSync()
        return this
    }
}

private const val MILLIS_PER_DAY = 86_400_000L

/**
 * Epoch day of [millis] in the device's time zone. Same value as
 * `LocalDate.now().toEpochDay()`, written without java.time because minSdk is 24.
 */
internal fun localEpochDay(millis: Long, zone: TimeZone = TimeZone.getDefault()): Long =
    Math.floorDiv(millis + zone.getOffset(millis), MILLIS_PER_DAY)
