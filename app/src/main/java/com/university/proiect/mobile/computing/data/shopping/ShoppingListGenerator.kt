package com.university.proiect.mobile.computing.data.shopping

import com.university.proiect.mobile.computing.model.Quantity
import com.university.proiect.mobile.computing.model.ShoppingListItem

/** One ingredient of one planned meal, as stored in Room. */
data class PlannedIngredient(
    val recipeId: String,
    val name: String,
    val quantity: Double?,
    val unit: String?
)

/**
 * Turns the ingredients of every planned meal in a period into a shopping list.
 * Pure Kotlin with no Android or database code, so it is fully unit-tested.
 *
 * Rules:
 * 1. Lines with the same normalized name are merged into one item. The name is lowercased,
 *    preparation notes after a comma or in brackets are dropped ("Garlic, minced" ->
 *    "garlic") and a simple plural "s" is ignored ("Eggs" = "Egg").
 * 2. Amounts in the same dimension are added: g with kg, ml/l/tsp/tbsp/cup together.
 *    If all amounts use the same unit it is kept ("3 tbsp"); mixed units are shown in a
 *    readable base unit ("750 g", "1.2 l").
 * 3. Amounts that cannot be converted (different dimensions, unknown or count units) are
 *    added per unit and listed separately: "Butter: 3 tbsp + 50 g".
 * 4. Lines without an amount set [ShoppingListItem.hasUnmeasuredUse].
 * 5. A recipe planned twice counts twice.
 *
 * Lines that have no structured amount (recipes typed by users) are read with
 * [IngredientParser] first.
 */
object ShoppingListGenerator {

    fun generate(ingredients: List<PlannedIngredient>): List<ShoppingListItem> =
        ingredients
            .map { it.structured() }
            .groupBy { normalizeKey(it.name) }
            .filterKeys { it.isNotEmpty() }
            .map { (key, lines) -> merge(key, lines) }
            .sortedBy { it.name.lowercase() }

    private data class Line(val recipeId: String, val name: String, val amount: Double?, val unit: String?)

    private fun PlannedIngredient.structured(): Line {
        if (quantity != null) return Line(recipeId, name, quantity, Units.normalize(unit) ?: unit)
        val parsed = IngredientParser.parse(name)
        return Line(recipeId, parsed.name, parsed.amount, parsed.unit)
    }

    private fun merge(key: String, lines: List<Line>): ShoppingListItem {
        val measured = lines.filter { it.amount != null }
        val quantities = mutableListOf<Quantity>()

        // Convertible units, grouped by dimension.
        measured
            .filter { Units.convertible(it.unit) != null }
            .groupBy { Units.convertible(it.unit)!!.dimension }
            .forEach { (dimension, sameDimension) ->
                val units = sameDimension.map { it.unit }.toSet()
                if (units.size == 1) {
                    quantities += Quantity(sameDimension.sumOf { it.amount!! }, units.single())
                } else {
                    val base = sameDimension.sumOf { it.amount!! * Units.convertible(it.unit)!!.toBase }
                    val (amount, unit) = Units.readable(base, dimension)
                    quantities += Quantity(amount, unit)
                }
            }

        // Counts and units we cannot convert: add up per unit.
        measured
            .filter { Units.convertible(it.unit) == null }
            .groupBy { it.unit }
            .forEach { (unit, sameUnit) -> quantities += Quantity(sameUnit.sumOf { it.amount!! }, unit) }

        return ShoppingListItem(
            key = key,
            name = displayName(lines.first().name),
            quantities = quantities,
            hasUnmeasuredUse = lines.any { it.amount == null },
            recipeIds = lines.map { it.recipeId }.toSet()
        )
    }

    /** "Garlic cloves, minced" -> "Garlic cloves"; "Chicken Breast (sliced)" -> "Chicken Breast" */
    private fun displayName(name: String): String =
        name.substringBefore(',').replace(Regex("""\s*\([^)]*\)"""), "").trim()

    /** Identity used for merging and for check-off state (#60). */
    internal fun normalizeKey(name: String): String =
        displayName(name)
            .lowercase()
            .replace(Regex("""\s+"""), " ")
            .split(' ')
            .joinToString(" ") { word ->
                if (word.length > 3 && word.endsWith('s') && !word.endsWith("ss")) word.dropLast(1) else word
            }
            .trim()
}
