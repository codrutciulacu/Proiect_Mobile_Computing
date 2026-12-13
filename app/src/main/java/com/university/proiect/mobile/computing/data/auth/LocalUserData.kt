package com.university.proiect.mobile.computing.data.auth

import com.university.proiect.mobile.computing.data.local.AppDatabase
import com.university.proiect.mobile.computing.data.sync.PendingChangeStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * The signed-in user's data on this phone. Cleared on sign out (#78), so the next account on the
 * same phone neither sees it nor uploads it as its own.
 */
interface LocalUserData {
    /** True when some edits are not uploaded yet and would be lost by [clear]. */
    suspend fun hasPendingChanges(): Boolean

    /** Deletes recipes, meal plan, shopping checks and pending changes. */
    suspend fun clear()
}

class RoomLocalUserData(
    private val database: AppDatabase,
    private val pendingChangeStore: PendingChangeStore,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) : LocalUserData {

    override suspend fun hasPendingChanges(): Boolean =
        pendingChangeStore.observePendingCount().first() > 0

    // clearAllTables() blocks, so it must not run on the main thread.
    override suspend fun clear() = withContext(dispatcher) { database.clearAllTables() }
}
