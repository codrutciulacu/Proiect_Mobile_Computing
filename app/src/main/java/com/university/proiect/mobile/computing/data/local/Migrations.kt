package com.university.proiect.mobile.computing.data.local

import androidx.room.migration.Migration

/**
 * Migration strategy for [AppDatabase].
 *
 * Rules for a schema change:
 * 1. Bump AppDatabase.DATABASE_VERSION by one.
 * 2. Build once: Room writes `app/schemas/<package>.AppDatabase/<version>.json`. Commit it.
 * 3. Add a `Migration(old, new)` below and list it in [ALL]. Write the SQL by hand
 *    (ALTER TABLE / CREATE TABLE + copy) so existing rows are kept.
 * 4. Add a test in MigrationTest that migrates from the previous version and validates
 *    the result against the exported schema.
 *
 * We never use fallbackToDestructiveMigration(): it would drop local recipes, meal plans
 * and edits that were not synced yet.
 *
 * Version history:
 * - 1: recipes, ingredients, planned_meals (with sync fields).
 */
object Migrations {

    /** Every migration, oldest first. Empty while we are on version 1. */
    val ALL: Array<Migration> = arrayOf()
}
