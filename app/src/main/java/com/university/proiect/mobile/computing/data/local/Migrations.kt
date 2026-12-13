package com.university.proiect.mobile.computing.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Migration strategy for [AppDatabase].
 *
 * Rules for a schema change:
 * 1. Bump AppDatabase.DATABASE_VERSION by one.
 * 2. Build once: Room writes `app/schemas/<package>.AppDatabase/<version>.json`. Commit it.
 * 3. Add a `Migration(old, new)` below and list it in [ALL]. Write the SQL by hand
 *    (ALTER TABLE / CREATE TABLE + copy) so existing rows are kept. The CREATE TABLE
 *    statement must match the `createSql` of the new JSON exactly.
 * 4. Add a test in MigrationTest that migrates from the previous version and validates
 *    the result against the exported schema.
 *
 * We never use fallbackToDestructiveMigration(): it would drop local recipes, meal plans
 * and edits that were not synced yet.
 *
 * Version history:
 * - 1: recipes, ingredients, planned_meals (with sync fields).
 * - 2: shopping_checks, the device-local check-off state of the shopping list (#60).
 * - 3: reviews, the cached copy of the reviews read from Supabase (#62).
 * - 4: recipes.favorite_updated_at and recipes.favorite_pending, the sync state of the
 *      favorite flag (#59).
 */
object Migrations {

    /** 1 -> 2: adds the shopping_checks table. Existing tables are not touched. */
    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `shopping_checks` (
                    `item_key` TEXT NOT NULL,
                    `start_day` INTEGER NOT NULL,
                    `end_day` INTEGER NOT NULL,
                    `checked_amounts` TEXT NOT NULL,
                    `checked_at` INTEGER NOT NULL,
                    PRIMARY KEY(`item_key`, `start_day`, `end_day`)
                )
                """.trimIndent()
            )
        }
    }

    /** 2 -> 3: adds the reviews cache table (#62). Existing tables are not touched. */
    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `reviews` (
                    `id` TEXT NOT NULL,
                    `recipe_id` TEXT NOT NULL,
                    `author_id` TEXT NOT NULL,
                    `author_name` TEXT,
                    `rating` INTEGER NOT NULL,
                    `comment` TEXT NOT NULL,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    `is_mine` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_reviews_recipe_id` ON `reviews` (`recipe_id`)")
        }
    }

    /**
     * 3 -> 4: the favorite flag gets its own sync state (#59).
     *
     * Favorites marked before this version were never uploaded, so they become pending, with
     * the recipe's last change as their version. Unmarked recipes stay as they are: the server
     * has no favorite row for them, which already means "not a favorite".
     */
    val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `recipes` ADD COLUMN `favorite_updated_at` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `recipes` ADD COLUMN `favorite_pending` INTEGER NOT NULL DEFAULT 0")
            db.execSQL(
                """
                UPDATE `recipes` SET `favorite_pending` = 1, `favorite_updated_at` = `updated_at`
                WHERE `is_favorite` = 1 AND `is_deleted` = 0
                """.trimIndent()
            )
        }
    }

    /** Every migration, oldest first. */
    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
}
