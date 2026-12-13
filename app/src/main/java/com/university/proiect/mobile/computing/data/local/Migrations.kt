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
 * - 5: ingredients.id becomes a TEXT UUID, and starter recipes get random UUIDs instead of
 *      fixed `starter-…` ids (#25).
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

    /**
     * SQL expression for a random lowercase UUID (version 4 format), evaluated once per row.
     * `random() & 3` picks the variant digit without abs(), which overflows on the smallest integer.
     */
    private const val SQL_UUID =
        "lower(hex(randomblob(4))) || '-' || lower(hex(randomblob(2))) || '-4' || " +
            "substr(lower(hex(randomblob(2))), 2) || '-' || substr('89ab', 1 + (random() & 3), 1) || " +
            "substr(lower(hex(randomblob(2))), 2) || '-' || lower(hex(randomblob(6)))"

    /**
     * 4 -> 5: random UUIDs for ingredients and starter recipes (#25, agreed in PR #76).
     *
     * - `ingredients.id` changes from an auto-increment INTEGER to a TEXT UUID. SQLite cannot
     *   change a primary key in place, so the table is rebuilt and every row gets a new UUID.
     * - Starter recipes seeded before this version have fixed ids (`starter-…`) that are the same
     *   on every phone, so the server refuses them for a second user. Each one gets a random UUID,
     *   and its ingredients, planned meals and cached reviews follow it. They become pending, so
     *   the next sync uploads them once (PR #80); a starter favorite becomes pending as well (PR #92).
     *
     * The steps never leave a row pointing to a recipe that does not exist, so they are safe
     * whether or not foreign keys are enforced during the migration.
     */
    val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // 1. New ids for the starter recipes.
            db.execSQL(
                "CREATE TEMP TABLE `starter_ids` AS " +
                    "SELECT `id` AS `old_id`, $SQL_UUID AS `new_id` FROM `recipes` WHERE `id` LIKE 'starter-%'"
            )
            // 2. A copy of each starter recipe under its new id, pending upload. A favorite is
            //    pending too, even if it was uploaded for the old id: the server has no favorite
            //    for the new id yet, so it must be uploaded again (same as the seeder does).
            db.execSQL(
                """
                INSERT INTO `recipes` (`id`, `title`, `prep_time_minutes`, `calories`, `instructions`,
                    `category`, `rating`, `is_favorite`, `updated_at`, `pending_sync`, `is_deleted`,
                    `favorite_updated_at`, `favorite_pending`)
                SELECT s.`new_id`, r.`title`, r.`prep_time_minutes`, r.`calories`, r.`instructions`,
                    r.`category`, r.`rating`, r.`is_favorite`, r.`updated_at`, 1, r.`is_deleted`,
                    r.`favorite_updated_at`, MAX(r.`is_favorite`, r.`favorite_pending`)
                FROM `recipes` r JOIN `starter_ids` s ON r.`id` = s.`old_id`
                """.trimIndent()
            )
            // 3. Planned meals and cached reviews point to the new ids.
            for (table in listOf("planned_meals", "reviews")) {
                db.execSQL(
                    """
                    UPDATE `$table`
                    SET `recipe_id` = (SELECT `new_id` FROM `starter_ids` WHERE `old_id` = `$table`.`recipe_id`)
                    WHERE `recipe_id` IN (SELECT `old_id` FROM `starter_ids`)
                    """.trimIndent()
                )
            }
            // 4. Rebuild ingredients with UUID ids, moving starter ingredients to the new ids.
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ingredients_new` (`id` TEXT NOT NULL, `recipe_id` TEXT NOT NULL, `position` INTEGER NOT NULL, `name` TEXT NOT NULL, `quantity` REAL, `unit` TEXT, PRIMARY KEY(`id`), FOREIGN KEY(`recipe_id`) REFERENCES `recipes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO `ingredients_new` (`id`, `recipe_id`, `position`, `name`, `quantity`, `unit`)
                SELECT $SQL_UUID,
                    COALESCE((SELECT `new_id` FROM `starter_ids` WHERE `old_id` = i.`recipe_id`), i.`recipe_id`),
                    i.`position`, i.`name`, i.`quantity`, i.`unit`
                FROM `ingredients` i
                """.trimIndent()
            )
            db.execSQL("DROP TABLE `ingredients`")
            db.execSQL("ALTER TABLE `ingredients_new` RENAME TO `ingredients`")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ingredients_recipe_id` ON `ingredients` (`recipe_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ingredients_name` ON `ingredients` (`name`)")
            // 5. The old starter rows have nothing pointing to them any more.
            db.execSQL("DELETE FROM `recipes` WHERE `id` IN (SELECT `old_id` FROM `starter_ids`)")
            db.execSQL("DROP TABLE `starter_ids`")
        }
    }

    /** Every migration, oldest first. */
    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
}
