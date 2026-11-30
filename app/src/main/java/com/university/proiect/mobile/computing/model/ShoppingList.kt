package com.university.proiect.mobile.computing.model

/** An amount of an ingredient. [unit] is null for a plain count ("2 eggs"). */
data class Quantity(
    val amount: Double,
    val unit: String?
) {
    /** "250 g", "1.5 kg", "2" */
    fun toDisplayText(): String = listOfNotNull(formatAmount(amount), unit).joinToString(" ")
}

/**
 * One line of the shopping list: every planned use of the same ingredient merged together.
 *
 * @param key stable identity of the line (normalized name). The same ingredient always gets
 *   the same key, so check-off state (#60) can be stored per key.
 * @param name display name, as written in the first recipe that uses it.
 * @param quantities merged amounts. Usually one entry; several when units cannot be
 *   converted into each other (e.g. "2 tbsp" and "50 g" of butter).
 * @param hasUnmeasuredUse true if some recipe lists the ingredient without an amount
 *   ("Fresh parsley"); the UI can show "+ some".
 * @param recipeIds the recipes that need this ingredient.
 * @param isChecked checked off in this period, for the current amount (#60).
 */
data class ShoppingListItem(
    val key: String,
    val name: String,
    val quantities: List<Quantity>,
    val hasUnmeasuredUse: Boolean,
    val recipeIds: Set<String>,
    val isChecked: Boolean = false
) {
    /** The amount text a check is tied to; when it changes, the item is unchecked again. */
    val amountSignature: String
        get() = (quantities.map { it.toDisplayText() }.sorted() + if (hasUnmeasuredUse) listOf("some") else emptyList())
            .joinToString("+")

    /** "Spaghetti: 500 g", "Butter: 3 tbsp + 50 g", "Parsley" */
    fun toDisplayText(): String {
        val parts = quantities.map { it.toDisplayText() } + if (hasUnmeasuredUse && quantities.isNotEmpty()) listOf("some") else emptyList()
        return if (parts.isEmpty()) name else "$name: ${parts.joinToString(" + ")}"
    }
}

/** 2.0 -> "2", 0.5 -> "0.5", 1.333.. -> "1.33" */
fun formatAmount(amount: Double): String {
    val rounded = Math.round(amount * 100) / 100.0
    return if (rounded % 1.0 == 0.0) rounded.toLong().toString() else rounded.toString()
}
