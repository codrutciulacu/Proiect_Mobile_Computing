package com.university.proiect.mobile.computing.data.local

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Checks the database against the schema JSON files exported to `app/schemas/`.
 *
 * When version 2 is added, add a test here that creates version 1, inserts a row,
 * runs MIGRATION_1_2 with runMigrationsAndValidate and checks the row survived.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    private val testDb = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java
    )

    @Test
    fun exportedSchemaMatchesTheCurrentEntities() {
        // Create the database from the exported 1.json, then open it with the real Room
        // database: Room validates that the tables match the entities exactly.
        helper.createDatabase(testDb, 1).close()

        val db = Room.databaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            AppDatabase::class.java,
            testDb
        )
            .addMigrations(*Migrations.ALL)
            .build()
        db.openHelper.writableDatabase // opening triggers Room's schema validation
        db.close()
    }

    @Test
    fun everyVersionUpToCurrentHasAMigration() {
        // Version 1 needs no migration; from version 2 on, each step must be in Migrations.ALL.
        val covered = Migrations.ALL.map { it.endVersion }.toSet()
        val missing = (2..AppDatabase.DATABASE_VERSION).filterNot { it in covered }
        assertTrue("No migration to version(s) $missing", missing.isEmpty())
    }
}
