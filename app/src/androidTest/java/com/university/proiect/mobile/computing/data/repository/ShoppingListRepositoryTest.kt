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
import com.university.proiect.mobile.computing.model.Quantity
import com.university.proiect.mobile.computing.model.Recipe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ShoppingListRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var recipes: OfflineFirstRecipeRepository
    private lateinit var plan: OfflineFirstMealPlanRepository
    private lateinit var shopping: OfflineFirstShoppingListRepository

    private val monday = 20_794L // 2026-12-07
    private lateinit var pasta: String
    private lateinit var stirFry: String

    @Before
    fun setUp() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        recipes = OfflineFirstRecipeRepository(db.recipeDao())
        plan = OfflineFirstMealPlanRepository(db.mealPlanDao(), today = { 0L })
        shopping = OfflineFirstShoppingListRepository(db.shoppingListDao())
        StarterRecipeSeeder(db.recipeDao()).seedIfEmpty()
        pasta = db.starterId(StarterTitles.PASTA)
        stirFry = db.starterId(StarterTitles.STIR_FRY)
    }

    @After
    fun tearDown() = db.close()

    private suspend fun weekText() = shopping.observeWeek(monday).first().map { it.toDisplayText() }

    @Test
    fun emptyWeekGivesEmptyList() = runTest {
        assertEquals(emptyList<String>(), weekText())
    }

    @Test
    fun ingredientsOfPlannedMealsAreMerged() = runTest {
        plan.assignRecipe(monday, MealSlot.LUNCH, pasta)
        plan.assignRecipe(monday + 1, MealSlot.DINNER, pasta)
        plan.assignRecipe(monday + 2, MealSlot.DINNER, stirFry)

        val list = shopping.observeWeek(monday).first()

        // Pasta planned twice: 2 x 250 g.
        assertEquals(listOf(Quantity(500.0, "g")), list.first { it.name == "Spaghetti" }.quantities)
        // Garlic from both recipes (4 + 4 + 2 cloves).
        assertEquals(listOf(Quantity(10.0, null)), list.first { it.name == "Garlic cloves" }.quantities)
        assertEquals(setOf(pasta, stirFry), list.first { it.name == "Garlic cloves" }.recipeIds)
    }

    @Test
    fun onlyMealsInsideTheRangeCount() = runTest {
        plan.assignRecipe(monday - 1, MealSlot.LUNCH, stirFry)
        plan.assignRecipe(monday + 7, MealSlot.LUNCH, stirFry)
        plan.assignRecipe(monday + 3, MealSlot.LUNCH, pasta)

        val names = shopping.observeWeek(monday).first().map { it.name }

        assertEquals(false, "Beef strips" in names)
        assertEquals(true, "Spaghetti" in names)
        assertEquals(true, "Beef strips" in shopping.observeShoppingList(monday - 1, monday + 7).first().map { it.name })
    }

    @Test
    fun userRecipeWithFreeTextIngredientsMergesWithStarterOnes() = runTest {
        recipes.saveRecipe(
            Recipe(
                id = "mine",
                title = "My Pasta",
                prepTimeMinutes = 10,
                calories = 400,
                ingredients = listOf("0.5 kg Spaghetti", "Salt"),
                steps = listOf("Cook.")
            )
        )
        plan.assignRecipe(monday, MealSlot.LUNCH, pasta)
        plan.assignRecipe(monday, MealSlot.DINNER, "mine")

        val spaghetti = shopping.observeWeek(monday).first().first { it.name == "Spaghetti" }

        assertEquals(listOf(Quantity(750.0, "g")), spaghetti.quantities)
    }

    @Test
    fun listFollowsPlanChanges() = runTest {
        val sizes = Channel<Int>(Channel.UNLIMITED)
        backgroundScope.launch(Dispatchers.IO) {
            shopping.observeWeek(monday).collect { sizes.send(it.size) }
        }
        assertEquals(0, sizes.receive())

        val meal = plan.assignRecipe(monday, MealSlot.LUNCH, pasta) as MealPlanResult.Success
        assertEquals(6, sizes.receive())

        plan.removeMeal(meal.mealId)
        assertEquals(0, sizes.receive())
    }

    @Test
    fun deletedRecipeLeavesTheList() = runTest {
        plan.assignRecipe(monday, MealSlot.LUNCH, pasta)

        recipes.deleteRecipe(pasta)

        assertEquals(emptyList<String>(), weekText())
    }
}
