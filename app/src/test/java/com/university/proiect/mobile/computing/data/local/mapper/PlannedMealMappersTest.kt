package com.university.proiect.mobile.computing.data.local.mapper

import com.university.proiect.mobile.computing.model.MealSlot
import com.university.proiect.mobile.computing.model.PlannedMeal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PlannedMealMappersTest {

    // 2026-12-01 is day 20788 since 1970-01-01.
    private val meal = PlannedMeal(
        id = "m1",
        epochDay = 20_788L,
        slot = MealSlot.LUNCH,
        recipeId = "r1"
    )

    @Test
    fun `domain to entity and back keeps the planned meal`() {
        val entity = meal.toEntity(updatedAt = 1_000L, pendingSync = true)

        assertEquals(meal, entity.toDomain())
        assertEquals(1_000L, entity.updatedAt)
        assertEquals(true, entity.pendingSync)
        assertFalse(entity.isDeleted)
    }

    @Test
    fun `slots keep their display order`() {
        assertEquals(
            listOf("Breakfast", "Lunch", "Dinner"),
            MealSlot.entries.map { it.label }
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `planned meal without a recipe is rejected`() {
        meal.copy(recipeId = " ")
    }
}
