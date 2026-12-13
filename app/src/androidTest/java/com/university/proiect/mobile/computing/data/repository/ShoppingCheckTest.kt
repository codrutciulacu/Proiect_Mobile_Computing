package com.university.proiect.mobile.computing.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.university.proiect.mobile.computing.data.local.AppDatabase
import com.university.proiect.mobile.computing.data.seed.StarterRecipeSeeder
import com.university.proiect.mobile.computing.data.seed.StarterTitles
import com.university.proiect.mobile.computing.data.seed.starterId
import com.university.proiect.mobile.computing.model.MealSlot
import com.university.proiect.mobile.computing.model.ShoppingListItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Check-off state of the shopping list (#60). */
@RunWith(AndroidJUnit4::class)
class ShoppingCheckTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db: AppDatabase
    private lateinit var plan: OfflineFirstMealPlanRepository
    private lateinit var shopping: OfflineFirstShoppingListRepository

    private val monday = 20_794L // 2026-12-07
    private val sunday = monday + 6
    private lateinit var pasta: String
    private lateinit var toast: String

    @Before
    fun setUp() = runTest {
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        plan = OfflineFirstMealPlanRepository(db.mealPlanDao(), today = { 0L })
        shopping = OfflineFirstShoppingListRepository(db.shoppingListDao())
        StarterRecipeSeeder(db.recipeDao()).seedIfEmpty()
        pasta = db.starterId(StarterTitles.PASTA)
        toast = db.starterId(StarterTitles.TOAST)
    }

    @After
    fun tearDown() = db.close()

    private suspend fun week() = shopping.observeWeek(monday).first()
    private suspend fun item(name: String): ShoppingListItem = week().first { it.name == name }

    @Test
    fun checkAndUncheck() = runTest {
        plan.assignRecipe(monday, MealSlot.LUNCH, pasta)
        assertFalse(item("Spaghetti").isChecked)

        shopping.setChecked(monday, sunday, item("Spaghetti"), true)
        assertTrue(item("Spaghetti").isChecked)
        assertFalse(item("Butter").isChecked)

        shopping.setChecked(monday, sunday, item("Spaghetti"), false)
        assertFalse(item("Spaghetti").isChecked)
    }

    @Test
    fun checksBelongToTheirPeriod() = runTest {
        plan.assignRecipe(monday, MealSlot.LUNCH, pasta)
        shopping.setChecked(monday, sunday, item("Spaghetti"), true)

        // Same meal, but the user looks at a different range: not checked there.
        val otherRange = shopping.observeShoppingList(monday, monday + 2).first()
        assertFalse(otherRange.first { it.name == "Spaghetti" }.isChecked)
    }

    @Test
    fun needingMoreUnchecksTheItem() = runTest {
        plan.assignRecipe(monday, MealSlot.LUNCH, pasta)
        shopping.setChecked(monday, sunday, item("Spaghetti"), true)

        // Planning the pasta again doubles the spaghetti: the extra 250 g is not bought yet.
        plan.assignRecipe(monday + 1, MealSlot.DINNER, pasta)

        assertEquals("Spaghetti: 500 g", item("Spaghetti").toDisplayText())
        assertFalse(item("Spaghetti").isChecked)
    }

    @Test
    fun unrelatedPlanChangesKeepChecks() = runTest {
        plan.assignRecipe(monday, MealSlot.LUNCH, pasta)
        shopping.setChecked(monday, sunday, item("Spaghetti"), true)

        plan.assignRecipe(monday + 2, MealSlot.BREAKFAST, toast) // no spaghetti in toast

        assertTrue(item("Spaghetti").isChecked)
    }

    @Test
    fun itemThatComesBackWithSameAmountIsStillChecked() = runTest {
        val meal = plan.assignRecipe(monday, MealSlot.LUNCH, pasta) as MealPlanResult.Success
        shopping.setChecked(monday, sunday, item("Spaghetti"), true)

        plan.removeMeal(meal.mealId)
        assertEquals(emptyList<ShoppingListItem>(), week())

        plan.assignRecipe(monday + 3, MealSlot.LUNCH, pasta)
        assertTrue(item("Spaghetti").isChecked)
    }

    @Test
    fun clearCheckedUnchecksEverything() = runTest {
        plan.assignRecipe(monday, MealSlot.LUNCH, pasta)
        week().forEach { shopping.setChecked(monday, sunday, it, true) }
        assertTrue(week().all { it.isChecked })

        shopping.clearChecked(monday, sunday)

        assertTrue(week().none { it.isChecked })
    }

    @Test
    fun checksSurviveARestart() = runTest {
        val name = "checks-restart-test.db"
        context.deleteDatabase(name)
        try {
            val before = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
            StarterRecipeSeeder(before.recipeDao()).seedIfEmpty()
            OfflineFirstMealPlanRepository(before.mealPlanDao(), today = { 0L })
                .assignRecipe(monday, MealSlot.LUNCH, before.starterId(StarterTitles.PASTA))
            val beforeShopping = OfflineFirstShoppingListRepository(before.shoppingListDao())
            val spaghetti = beforeShopping.observeWeek(monday).first().first { it.name == "Spaghetti" }
            beforeShopping.setChecked(monday, sunday, spaghetti, true)
            before.close()

            val after = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
            val list = OfflineFirstShoppingListRepository(after.shoppingListDao()).observeWeek(monday).first()
            after.close()

            assertTrue(list.first { it.name == "Spaghetti" }.isChecked)
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun oldChecksAreCleanedUp() = runTest {
        plan.assignRecipe(monday, MealSlot.LUNCH, pasta)
        shopping.setChecked(monday, sunday, item("Spaghetti"), true)

        assertEquals(0, db.shoppingListDao().deleteChecksEndingBefore(sunday))
        assertEquals(1, db.shoppingListDao().deleteChecksEndingBefore(sunday + 1))
        assertFalse(item("Spaghetti").isChecked)
    }
}
