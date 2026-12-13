package com.university.proiect.mobile.computing.data.sync

/** Which copy is kept when the phone and the server both changed the same row. */
enum class ConflictWinner { LOCAL, REMOTE }

/**
 * Conflict policy from docs/backend-contract.md: last write wins by updated_at
 * (epoch millis), and on a tie the server wins.
 *
 * A deletion is a write like any other: a newer delete beats an older edit, and a newer
 * edit brings back a recipe deleted earlier. The server applies the same rule
 * (trigger keep_newer_version), so the phone and the server always agree on the result.
 */
fun resolveConflict(localUpdatedAt: Long, remoteUpdatedAt: Long): ConflictWinner =
    if (localUpdatedAt > remoteUpdatedAt) ConflictWinner.LOCAL else ConflictWinner.REMOTE
