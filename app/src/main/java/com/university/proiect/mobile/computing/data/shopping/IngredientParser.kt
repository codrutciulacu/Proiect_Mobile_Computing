package com.university.proiect.mobile.computing.data.shopping

/** An ingredient line split into amount, unit and name. */
internal data class ParsedIngredient(
    val amount: Double?,
    val unit: String?,
    val name: String
)

/**
 * Reads free-text ingredient lines written by users, e.g. "250g Spaghetti",
 * "1/2 Lemon (juiced)", "2 tbsp Olive Oil", "Fresh parsley".
 *
 * Deliberately simple: a number at the start, then an optional known unit, then the name.
 * Anything it does not understand stays in the name with no amount, so nothing is lost.
 */
internal object IngredientParser {

    // "250", "0.5", "1,5", "1/2", "1 1/2", optionally followed directly by letters ("250g").
    private val leadingAmount = Regex("""^\s*(\d+\s+\d+/\d+|\d+/\d+|\d+(?:[.,]\d+)?)\s*(.*)$""")

    fun parse(line: String): ParsedIngredient {
        val match = leadingAmount.matchEntire(line) ?: return ParsedIngredient(null, null, line.trim())
        val amount = parseAmount(match.groupValues[1]) ?: return ParsedIngredient(null, null, line.trim())
        val rest = match.groupValues[2].trim()

        val firstWord = rest.substringBefore(' ')
        val unit = Units.normalize(firstWord)
        val name = if (unit != null) rest.substringAfter(' ', "").trim() else rest
        return if (name.isEmpty()) ParsedIngredient(null, null, line.trim()) else ParsedIngredient(amount, unit, name)
    }

    private fun parseAmount(text: String): Double? {
        val parts = text.trim().split(Regex("""\s+"""))
        return parts.sumOf { part ->
            if ('/' in part) {
                val (num, den) = part.split('/').map { it.toDoubleOrNull() ?: return null }
                if (den == 0.0) return null
                num / den
            } else {
                part.replace(',', '.').toDoubleOrNull() ?: return null
            }
        }
    }
}
