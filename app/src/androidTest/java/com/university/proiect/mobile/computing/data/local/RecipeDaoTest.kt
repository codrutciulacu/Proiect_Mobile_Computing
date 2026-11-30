package com.university.proiect.mobile.computing.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.university.proiect.mobile.computing.data.local.dao.RecipeDao
import com.university.proiect.mobile.computing.data.local.entity.IngredientEntity
import com.university.proiect.mobile.computing.data.local.entity.RecipeEntity
import com.university.proiect.mobile.computing.model.MealSlot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecipeDaoTest {

    private lateinit var db: AppDatabase
    private lateinit var dao: RecipeDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // In-memory: a fresh, empty database per test, deleted when closed.
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.recipeDao()
    }

    @After
    fun tearDown() = db.close()

    private fun recipe(id: String, title: String) = RecipeEntity(
        id = id,
        title = title,
        prepTimeMinutes = 10,
        calories = 300,
        instructions = "Step 1",
        category = "Quick Dinner",
        rating = 4.0,
        updatedAt = 0L
    )

    private fun ingredients(recipeId: String, vararg names: String) =
        names.mapIndexed { i, name -> IngredientEntity(recipeId = recipeId, position = i, name = name) }

    @Test
    fun savedRecipeIsReadBackWithIngredientsSortedByTitle() = runTest {
        dao.upsertWithIngredients(recipe("2", "pasta"), ingredients("2", "Spaghetti", "Butter"))
        dao.upsertWithIngredients(recipe("1", "Omelette"), ingredients("1", "Eggs"))

        val all = dao.observeAll().first()

        assertEquals(listOf("Omelette", "pasta"), all.map { it.recipe.title })
        assertEquals(2, all[1].ingredients.size)
    }

    @Test
    fun updatingRecipeReplacesIngredientsAndKeepsPlannedMeals() = runTest {
        dao.upsertWithIngredients(recipe("1", "Pasta"), ingredients("1", "Spaghetti", "Butter"))
        db.mealPlanDao().assign(20_788L, MealSlot.LUNCH, "1", newId = "m1", updatedAt = 0L)

        dao.upsertWithIngredients(recipe("1", "Pasta v2"), ingredients("1", "Penne"))

        val saved = dao.observeById("1").first()!!
        assertEquals("Pasta v2", saved.recipe.title)
        assertEquals(listOf("Penne"), saved.ingredients.map { it.name })
        // @Upsert updated the row in place, so the CASCADE did not remove the planned meal.
        assertNotNull(db.mealPlanDao().getById("m1"))
    }

    @Test
    fun searchIsCaseInsensitiveAndMatchesPartOfTitle() = runTest {
        dao.upsertWithIngredients(recipe("1", "Lemon Pasta"), emptyList())
        dao.upsertWithIngredients(recipe("2", "Chicken Fajitas"), emptyList())

        val result = dao.search(pattern = "%PAST%", category = null).first()

        assertEquals(listOf("1"), result.map { it.recipe.id })
    }

    @Test
    fun softDeletedRecipeIsHiddenButKeptForSync() = runTest {
        dao.upsertWithIngredients(recipe("1", "Pasta"), ingredients("1", "Spaghetti"))

        dao.markDeleted("1", updatedAt = 5L)

        assertEquals(emptyList<Any>(), dao.observeAll().first())
        assertNull(dao.observeById("1").first())
        val row = dao.getById("1")!!.recipe
        assertEquals(true, row.isDeleted)
        assertEquals(true, row.pendingSync)
    }

    @Test
    fun hardDeleteCascadesToIngredientsAndPlannedMeals() = runTest {
        dao.upsertWithIngredients(recipe("1", "Pasta"), ingredients("1", "Spaghetti"))
        db.mealPlanDao().assign(20_788L, MealSlot.DINNER, "1", newId = "m1", updatedAt = 0L)

        dao.deleteById("1")

        assertEquals(0, dao.count())
        assertNull(db.mealPlanDao().getById("m1"))
        val leftover = db.openHelper.readableDatabase
            .query("SELECT COUNT(*) FROM ingredients")
            .use { it.moveToFirst(); it.getInt(0) }
        assertEquals(0, leftover)
    }

    @Test
    fun observeAllEmitsAgainAfterAnInsert() = runTest {
        assertEquals(0, dao.observeAll().first().size)

        dao.upsertWithIngredients(recipe("1", "Pasta"), emptyList())

        assertEquals(1, dao.observeAll().first().size)
    }
}
