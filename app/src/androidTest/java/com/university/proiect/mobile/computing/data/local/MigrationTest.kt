package com.university.proiect.mobile.computing.data.local

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/**
 * Checks the database against the schema JSON files exported to `app/schemas/`, and that
 * every migration keeps existing data.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    private val testDb = "migration-test.db"
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java
    )

    private fun openWithRoom(): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, testDb)
            .addMigrations(*Migrations.ALL)
            .build()

    @Test
    fun exportedSchemaMatchesTheCurrentEntities() {
        // Create the database from the latest exported JSON, then open it with the real
        // Room database: Room validates that the tables match the entities exactly.
        helper.createDatabase(testDb, AppDatabase.DATABASE_VERSION).close()

        val db = openWithRoom()
        db.openHelper.writableDatabase // opening triggers Room's schema validation
        db.close()
    }

    @Test
    fun migrate1To2KeepsRecipesAndPlannedMeals() {
        // A user on version 1 with one recipe, one ingredient and one planned meal.
        helper.createDatabase(testDb, 1).apply {
            insert("recipes", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
                put("id", "r1"); put("title", "Pasta"); put("prep_time_minutes", 15)
                put("calories", 500); put("instructions", "Boil.\nServe."); put("category", "Quick Dinner")
                put("rating", 4.5); put("is_favorite", 1); put("updated_at", 10L)
                put("pending_sync", 1); put("is_deleted", 0)
            })
            insert("ingredients", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
                put("recipe_id", "r1"); put("position", 0); put("name", "Spaghetti")
                put("quantity", 250.0); put("unit", "g")
            })
            insert("planned_meals", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
                put("id", "m1"); put("epoch_day", 20_794L); put("slot", "LUNCH"); put("recipe_id", "r1")
                put("updated_at", 10L); put("pending_sync", 1); put("is_deleted", 0)
            })
            close()
        }

        // Runs MIGRATION_1_2 and checks the result against 2.json.
        helper.runMigrationsAndValidate(testDb, 2, true, Migrations.MIGRATION_1_2).close()

        // The data is still there and readable through the DAOs.
        val db = openWithRoom()
        runBlocking {
            val recipe = db.recipeDao().getById("r1")!!
            assertEquals("Pasta", recipe.recipe.title)
            assertTrue(recipe.recipe.isFavorite && recipe.recipe.pendingSync)
            assertEquals(250.0, recipe.ingredients.single().quantity!!, 0.0)
            assertEquals("r1", db.mealPlanDao().getById("m1")!!.recipeId)
            // The new table exists and is empty.
            assertEquals(0, db.shoppingListDao().observeChecks(0, Long.MAX_VALUE).first().size)
        }
        db.close()
    }

    @Test
    fun migrate2To3KeepsRecipesAndAddsAnEmptyReviewCache() {
        // A user on version 2 with one recipe.
        helper.createDatabase(testDb, 2).apply {
            insert("recipes", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
                put("id", "r1"); put("title", "Pasta"); put("prep_time_minutes", 15)
                put("calories", 500); put("instructions", "Boil."); put("category", "Quick Dinner")
                put("rating", 4.5); put("is_favorite", 0); put("updated_at", 10L)
                put("pending_sync", 0); put("is_deleted", 0)
            })
            close()
        }

        // Runs MIGRATION_2_3 and checks the result against 3.json.
        helper.runMigrationsAndValidate(testDb, 3, true, Migrations.MIGRATION_2_3).close()

        val db = openWithRoom()
        runBlocking {
            assertEquals("Pasta", db.recipeDao().getById("r1")!!.recipe.title)
            assertTrue(db.reviewDao().observeForRecipe("r1").first().isEmpty())
        }
        db.close()
    }

    @Test
    fun everyVersionUpToCurrentHasAMigration() {
        // Version 1 needs no migration; from version 2 on, each step must be in Migrations.ALL.
        val covered = Migrations.ALL.map { it.endVersion }.toSet()
        val missing = (2..AppDatabase.DATABASE_VERSION).filterNot { it in covered }
        assertTrue("No migration to version(s) $missing", missing.isEmpty())
    }

    @Test
    fun migrate3To4MakesExistingFavoritesPending() {
        // A user on version 3 with one favorite and one normal recipe, never synced.
        helper.createDatabase(testDb, 3).apply {
            listOf("r1" to 1, "r2" to 0).forEach { (id, favorite) ->
                insert("recipes", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
                    put("id", id); put("title", "Recipe $id"); put("prep_time_minutes", 15)
                    put("calories", 500); put("instructions", "Boil."); put("category", "Quick Dinner")
                    put("rating", 4.5); put("is_favorite", favorite); put("updated_at", 10L)
                    put("pending_sync", 0); put("is_deleted", 0)
                })
            }
            close()
        }

        // Runs MIGRATION_3_4 and checks the result against 4.json.
        helper.runMigrationsAndValidate(testDb, 4, true, Migrations.MIGRATION_3_4).close()

        val db = openWithRoom()
        runBlocking {
            val favorite = db.recipeDao().getById("r1")!!.recipe
            assertTrue(favorite.isFavorite && favorite.favoritePending)
            assertEquals(10L, favorite.favoriteUpdatedAt) // the recipe's last change
            assertTrue(!favorite.pendingSync) // the recipe itself is not uploaded again

            val normal = db.recipeDao().getById("r2")!!.recipe
            assertTrue(!normal.favoritePending)
            assertEquals(0L, normal.favoriteUpdatedAt)
        }
        db.close()
    }

    @Test
    fun migrate4To5GivesUuidsToIngredientsAndStarterRecipes() {
        val oldStarterId = "starter-lemon-garlic-pasta"
        val otherStarterId = "starter-overnight-oats"
        // A user on version 4: a starter recipe (fixed id, favorite, planned, with a cached
        // review), a starter that is not a favorite and an own recipe, all already synced
        // (favorites uploaded too), with auto-increment ingredient ids.
        helper.createDatabase(testDb, 4).apply {
            listOf(
                oldStarterId to "Lemon Garlic Butter Pasta",
                otherStarterId to "Overnight Oats",
                "r1" to "Own soup"
            ).forEach { (id, title) ->
                insert("recipes", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
                    put("id", id); put("title", title); put("prep_time_minutes", 15)
                    put("calories", 500); put("instructions", "Boil."); put("category", "Quick Dinner")
                    put("rating", 4.5); put("is_favorite", if (id == oldStarterId) 1 else 0)
                    put("updated_at", 10L); put("pending_sync", 0); put("is_deleted", 0)
                    put("favorite_updated_at", if (id == oldStarterId) 10L else 0L)
                    put("favorite_pending", 0) // the favorite was already uploaded for the old id
                })
            }
            listOf(oldStarterId to "Spaghetti", oldStarterId to "Butter", "r1" to "Water").forEachIndexed { i, (recipeId, name) ->
                insert("ingredients", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
                    put("recipe_id", recipeId); put("position", i); put("name", name)
                })
            }
            insert("planned_meals", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
                put("id", "m1"); put("epoch_day", 20_794L); put("slot", "LUNCH"); put("recipe_id", oldStarterId)
                put("updated_at", 10L); put("pending_sync", 0); put("is_deleted", 0)
            })
            insert("reviews", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
                put("id", "rev1"); put("recipe_id", oldStarterId); put("author_id", "u2"); put("author_name", "Cook")
                put("rating", 5); put("comment", "Nice"); put("created_at", 1L); put("updated_at", 1L); put("is_mine", 0)
            })
            close()
        }

        // Runs MIGRATION_4_5 and checks the result against 5.json.
        helper.runMigrationsAndValidate(testDb, 5, true, Migrations.MIGRATION_4_5).close()

        val db = openWithRoom()
        runBlocking {
            val recipes = db.recipeDao().observeAll().first()
            assertEquals(3, recipes.size)
            assertTrue(recipes.none { it.recipe.id.startsWith("starter-") })

            // The starter has a new random id, is pending upload and kept its favorite and data.
            // The favorite is pending again: the server only has it for the old id (PR #92).
            val pasta = recipes.first { it.recipe.title == "Lemon Garlic Butter Pasta" }
            val newId = pasta.recipe.id
            UUID.fromString(newId)
            assertTrue(pasta.recipe.pendingSync)
            assertTrue(pasta.recipe.isFavorite && pasta.recipe.favoritePending)

            // A starter that is not a favorite gets a new id too, but no favorite to upload.
            val oats = recipes.first { it.recipe.title == "Overnight Oats" }
            UUID.fromString(oats.recipe.id)
            assertTrue(oats.recipe.pendingSync)
            assertTrue(!oats.recipe.isFavorite && !oats.recipe.favoritePending)
            assertEquals(listOf("Spaghetti", "Butter"), pasta.ingredients.sortedBy { it.position }.map { it.name })
            // Its planned meal and cached review follow it.
            assertEquals(newId, db.mealPlanDao().getById("m1")!!.recipeId)
            assertEquals(listOf("rev1"), db.reviewDao().observeForRecipe(newId).first().map { it.id })

            // An own recipe keeps its id and is not uploaded again.
            val soup = db.recipeDao().getById("r1")!!
            assertTrue(!soup.recipe.pendingSync)
            assertEquals(listOf("Water"), soup.ingredients.map { it.name })

            // Every ingredient has its own UUID.
            val ingredientIds = recipes.flatMap { r -> r.ingredients.map { it.id } }
            ingredientIds.forEach { UUID.fromString(it) }
            assertEquals(3, ingredientIds.toSet().size)
        }
        // No row points to a recipe that does not exist.
        db.openHelper.writableDatabase.query("PRAGMA foreign_key_check").use { assertEquals(0, it.count) }
        db.close()
    }
}
