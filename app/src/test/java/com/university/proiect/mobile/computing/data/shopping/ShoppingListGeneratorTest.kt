package com.university.proiect.mobile.computing.data.shopping

import com.university.proiect.mobile.computing.model.Quantity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShoppingListGeneratorTest {

    private fun line(name: String, quantity: Double? = null, unit: String? = null, recipe: String = "r1") =
        PlannedIngredient(recipeId = recipe, name = name, quantity = quantity, unit = unit)

    private fun generate(vararg lines: PlannedIngredient) = ShoppingListGenerator.generate(lines.toList())

    @Test
    fun `same unit is summed and kept`() {
        val item = generate(
            line("Butter", 3.0, "tbsp", "pasta"),
            line("Butter", 1.0, "tbsp", "toast")
        ).single()

        assertEquals(listOf(Quantity(4.0, "tbsp")), item.quantities)
        assertEquals(setOf("pasta", "toast"), item.recipeIds)
    }

    @Test
    fun `compatible units are converted and shown readably`() {
        val mass = generate(line("Spaghetti", 250.0, "g"), line("Spaghetti", 1.0, "kg")).single()
        assertEquals(listOf(Quantity(1.25, "kg")), mass.quantities)

        val volume = generate(line("Olive oil", 2.0, "tbsp"), line("Olive oil", 1.0, "tsp")).single()
        assertEquals(listOf(Quantity(35.0, "ml")), volume.quantities)
    }

    @Test
    fun `incompatible units stay separate on the same item`() {
        val item = generate(line("Butter", 2.0, "tbsp"), line("Butter", 50.0, "g")).single()

        assertEquals(setOf(Quantity(2.0, "tbsp"), Quantity(50.0, "g")), item.quantities.toSet())
        assertEquals("Butter: 2 tbsp + 50 g", item.toDisplayText())
    }

    @Test
    fun `counts and count units add up per unit`() {
        val eggs = generate(line("Eggs", 2.0), line("Egg", 1.0)).single()
        assertEquals(listOf(Quantity(3.0, null)), eggs.quantities)

        val seasoning = generate(line("Fajita seasoning", 1.0, "packet"), line("Fajita seasoning", 2.0, "packets")).single()
        assertEquals(listOf(Quantity(3.0, "packet")), seasoning.quantities)
    }

    @Test
    fun `preparation notes and case do not split an ingredient`() {
        val items = generate(
            line("Garlic cloves, minced", 4.0),
            line("garlic cloves (crushed)", 2.0)
        )

        assertEquals(1, items.size)
        assertEquals("Garlic cloves", items.single().name)
        assertEquals(listOf(Quantity(6.0, null)), items.single().quantities)
    }

    @Test
    fun `lines without amount are flagged, not dropped`() {
        val parsley = generate(line("Fresh parsley")).single()
        assertTrue(parsley.hasUnmeasuredUse)
        assertEquals("Fresh parsley", parsley.toDisplayText())

        val salt = generate(line("Salt", 5.0, "g"), line("Salt")).single()
        assertEquals("Salt: 5 g + some", salt.toDisplayText())
    }

    @Test
    fun `free text lines from user recipes are parsed`() {
        val item = generate(
            line("Spaghetti", 250.0, "g", "starter"),
            line("250g Spaghetti", recipe = "mine")
        ).single()

        assertEquals(listOf(Quantity(500.0, "g")), item.quantities)
        assertFalse(item.hasUnmeasuredUse)
    }

    @Test
    fun `a recipe planned twice counts twice`() {
        val item = generate(line("Eggs", 2.0, recipe = "toast"), line("Eggs", 2.0, recipe = "toast")).single()

        assertEquals(listOf(Quantity(4.0, null)), item.quantities)
    }

    @Test
    fun `items are sorted by name and keys are stable`() {
        val items = generate(line("Spaghetti", 1.0), line("avocado", 1.0), line("Butter", 1.0))

        assertEquals(listOf("avocado", "Butter", "Spaghetti"), items.map { it.name })
        assertEquals(
            ShoppingListGenerator.normalizeKey("Spaghetti"),
            ShoppingListGenerator.normalizeKey("spaghetti (dry)")
        )
    }

    @Test
    fun `empty plan gives empty list`() {
        assertEquals(emptyList<Any>(), generate())
    }
}
