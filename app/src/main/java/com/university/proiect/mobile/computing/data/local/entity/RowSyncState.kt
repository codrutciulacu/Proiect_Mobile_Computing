package com.university.proiect.mobile.computing.data.local.entity

import androidx.room.ColumnInfo

/**
 * The sync columns of a recipe or planned-meal row: its version and whether a local change
 * is still waiting for upload. Read before a downloaded copy is written into Room (#25).
 */
data class RowSyncState(
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "pending_sync") val pendingSync: Boolean
)
