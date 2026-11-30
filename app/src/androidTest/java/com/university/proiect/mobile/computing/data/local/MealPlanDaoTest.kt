package com.university.proiect.mobile.computing.data.local

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.university.proiect.mobile.computing.data.local.dao.MealPlanDao
import com.university.proiect.mobile.computing.data.local.dao.MoveOutcome
import com.university.proiect.mobile.computing.data.local.entity.RecipeEntity
import com.university.proiect.mobile.computing.model.MealSlot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MealPlanDaoTest {

    private lateinit var db: AppDatabase
    private lateinit var dao: MealPlanDao

    private val monday = 20_794L // 2026-12-07

    @Before
    fun setUp() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.mealPlanDao()
        listOf("pasta" to "Pasta", "soup" to "Soup", "salad" to "Salad").forEach { (id, title) ->
            db.recipeDao().upsertWithIngredients(
                RecipeEntity(
                    id = id, title = title, prepTimeMinutes = 10, calories = 300,
                    instructions = "Cook", category = "Lunch", rating = 4.0, updatedAt = 0L
                ),
                emptyList()
            )
        }
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun weekIsReturnedInDayThenMealOrder() = runTest {
        dao.assign(monday + 1, MealSlot.BREAKFAST, "salad", "m1", 0L)
        dao.assign(monday, MealSlot.DINNER, "pasta", "m2", 0L)
        dao.assign(monday, MealSlot.BREAKFAST, "soup", "m3", 0L)
        dao.assign(monday, MealSlot.LUNCH, "salad", "m4", 0L)
        dao.assign(monday + 7, MealSlot.LUNCH, "soup", "next-week", 0L)

        val week = dao.observeRange(monday, monday + 6).first()

        assertEquals(listOf("m3", "m4", "m2", "m1"), week.map { it.meal.id })
        assertEquals("Soup", week.first().recipe.recipe.title)
    }

    @Test
    fun assigningAnOccupiedSlotReplacesTheRecipe() = runTest {
        val first = dao.assign(monday, MealSlot.LUNCH, "pasta", "m1", 0L)
        val second = dao.assign(monday, MealSlot.LUNCH, "soup", "m2", 1L)

        assertEquals(first, second)
        val slot = dao.observeSlot(monday, MealSlot.LUNCH).first()!!
        assertEquals("soup", slot.meal.recipeId)
        assertTrue(slot.meal.pendingSync)
    }

    @Test(expected = SQLiteConstraintException::class)
    fun databaseRejectsTwoRowsInTheSameSlot() {
        // Bypasses assign() on purpose: the unique index itself must block the duplicate.
        val sql = "INSERT INTO planned_meals " +
            "(id, epoch_day, slot, recipe_id, updated_at, pending_sync, is_deleted) " +
            "VALUES (?, $monday, 'LUNCH', ?, 0, 0, 0)"
        db.openHelper.writableDatabase.execSQL(sql, arrayOf("a", "pasta"))
        db.openHelper.writableDatabase.execSQL(sql, arrayOf("b", "soup"))
    }

    @Test
    fun moveToEmptySlotMovesTheMeal() = runTest {
        dao.assign(monday, MealSlot.LUNCH, "pasta", "m1", 0L)

        val moved = dao.move("m1", monday + 2, MealSlot.DINNER, newId = "m2", updatedAt = 1L)

        assertEquals(MoveOutcome.Moved("m2"), moved)
        assertNull(dao.observeSlot(monday, MealSlot.LUNCH).first())
        assertEquals("pasta", dao.observeSlot(monday + 2, MealSlot.DINNER).first()!!.meal.recipeId)
    }

    @Test
    fun moveToOccupiedSlotChangesNothing() = runTest {
        dao.assign(monday, MealSlot.LUNCH, "pasta", "m1", 0L)
        dao.assign(monday, MealSlot.DINNER, "soup", "m2", 0L)

        val moved = dao.move("m1", monday, MealSlot.DINNER, newId = "m3", updatedAt = 1L)

        assertEquals(MoveOutcome.TargetOccupied, moved)
        assertEquals("pasta", dao.observeSlot(monday, MealSlot.LUNCH).first()!!.meal.recipeId)
        assertEquals("soup", dao.observeSlot(monday, MealSlot.DINNER).first()!!.meal.recipeId)
    }

    @Test
    fun softDeletedSlotCanBeReused() = runTest {
        dao.assign(monday, MealSlot.LUNCH, "pasta", "m1", 0L)
        dao.markDeleted("m1", 1L)
        assertNull(dao.observeSlot(monday, MealSlot.LUNCH).first())

        val id = dao.assign(monday, MealSlot.LUNCH, "soup", "m2", 2L)

        assertEquals("m1", id)
        assertEquals("soup", dao.observeSlot(monday, MealSlot.LUNCH).first()!!.meal.recipeId)
    }

    @Test
    fun mealsOfASoftDeletedRecipeAreHidden() = runTest {
        dao.assign(monday, MealSlot.LUNCH, "pasta", "m1", 0L)

        db.recipeDao().markDeleted("pasta", 1L)

        assertEquals(emptyList<Any>(), dao.observeRange(monday, monday + 6).first())
    }
}
