package com.university.proiect.mobile.computing.data.shopping

/**
 * The units the shopping list knows how to convert. Amounts with units of the same
 * [Dimension] can be added up; anything else is kept separate.
 */
internal enum class Dimension { MASS, VOLUME }

internal data class KnownUnit(
    val symbol: String,
    val dimension: Dimension,
    /** How many base units (g or ml) one of this unit is. */
    val toBase: Double
)

internal object Units {

    private val units = listOf(
        KnownUnit("g", Dimension.MASS, 1.0),
        KnownUnit("kg", Dimension.MASS, 1000.0),
        KnownUnit("ml", Dimension.VOLUME, 1.0),
        KnownUnit("l", Dimension.VOLUME, 1000.0),
        KnownUnit("tsp", Dimension.VOLUME, 5.0),
        KnownUnit("tbsp", Dimension.VOLUME, 15.0),
        KnownUnit("cup", Dimension.VOLUME, 240.0)
    )

    /** Spellings people use, mapped to the symbols above. */
    private val aliases = mapOf(
        "gram" to "g", "grams" to "g", "gr" to "g",
        "kilogram" to "kg", "kilograms" to "kg", "kgs" to "kg",
        "milliliter" to "ml", "milliliters" to "ml", "millilitre" to "ml",
        "liter" to "l", "liters" to "l", "litre" to "l", "litres" to "l",
        "teaspoon" to "tsp", "teaspoons" to "tsp",
        "tablespoon" to "tbsp", "tablespoons" to "tbsp", "tbs" to "tbsp",
        "cups" to "cup"
    )

    /**
     * Words that are units but cannot be converted (e.g. "1 packet"). They are kept as a
     * unit so "1 packet" and "2 packets" still add up to "3 packet".
     */
    private val countUnits = mapOf(
        "packet" to "packet", "packets" to "packet",
        "pack" to "pack", "packs" to "pack",
        "can" to "can", "cans" to "can",
        "clove" to "clove", "cloves" to "clove",
        "slice" to "slice", "slices" to "slice",
        "head" to "head", "heads" to "head",
        "pinch" to "pinch",
        "bunch" to "bunch"
    )

    /** Canonical unit symbol for [word], or null if it is not a unit. */
    fun normalize(word: String?): String? {
        if (word == null) return null
        val w = word.lowercase().trimEnd('.')
        return when {
            units.any { it.symbol == w } -> w
            w in aliases -> aliases.getValue(w)
            w in countUnits -> countUnits.getValue(w)
            else -> null
        }
    }

    fun convertible(symbol: String?): KnownUnit? = units.firstOrNull { it.symbol == symbol }

    /** Chooses a readable unit for an amount in base units: 1500 g -> 1.5 kg. */
    fun readable(baseAmount: Double, dimension: Dimension): Pair<Double, String> = when (dimension) {
        Dimension.MASS -> if (baseAmount >= 1000) baseAmount / 1000 to "kg" else baseAmount to "g"
        Dimension.VOLUME -> if (baseAmount >= 1000) baseAmount / 1000 to "l" else baseAmount to "ml"
    }
}
