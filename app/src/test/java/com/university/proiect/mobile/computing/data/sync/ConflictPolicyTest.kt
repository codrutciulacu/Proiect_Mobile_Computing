package com.university.proiect.mobile.computing.data.sync

import org.junit.Assert.assertEquals
import org.junit.Test

class ConflictPolicyTest {

    @Test
    fun newerLocalChangeWins() {
        assertEquals(ConflictWinner.LOCAL, resolveConflict(localUpdatedAt = 2_000, remoteUpdatedAt = 1_000))
    }

    @Test
    fun newerServerChangeWins() {
        assertEquals(ConflictWinner.REMOTE, resolveConflict(localUpdatedAt = 1_000, remoteUpdatedAt = 2_000))
    }

    @Test
    fun tieGoesToTheServer() {
        assertEquals(ConflictWinner.REMOTE, resolveConflict(localUpdatedAt = 1_500, remoteUpdatedAt = 1_500))
    }

    @Test
    fun sameInputAlwaysGivesSameWinner() {
        val first = resolveConflict(localUpdatedAt = 7, remoteUpdatedAt = 9)
        repeat(10) { assertEquals(first, resolveConflict(localUpdatedAt = 7, remoteUpdatedAt = 9)) }
    }
}
