package com.university.proiect.mobile.computing.data.shopping

import org.junit.Assert.assertEquals
import org.junit.Test

class IngredientParserTest {

    @Test
    fun `number glued to unit`() {
        assertEquals(ParsedIngredient(250.0, "g", "Spaghetti"), IngredientParser.parse("250g Spaghetti"))
    }

    @Test
    fun `unit as a separate word and spelled out`() {
        assertEquals(ParsedIngredient(2.0, "tbsp", "Olive Oil"), IngredientParser.parse("2 tbsp Olive Oil"))
        assertEquals(ParsedIngredient(3.0, "tbsp", "Butter"), IngredientParser.parse("3 tablespoons Butter"))
    }

    @Test
    fun `plain count without unit`() {
        assertEquals(ParsedIngredient(4.0, null, "Flour Tortillas"), IngredientParser.parse("4 Flour Tortillas"))
    }

    @Test
    fun `fractions and decimals`() {
        assertEquals(0.5, IngredientParser.parse("1/2 Lemon (juiced)").amount!!, 1e-9)
        assertEquals(1.5, IngredientParser.parse("1 1/2 cup Milk").amount!!, 1e-9)
        assertEquals(1.5, IngredientParser.parse("1,5 kg Potatoes").amount!!, 1e-9)
    }

    @Test
    fun `count units are kept`() {
        assertEquals(ParsedIngredient(2.0, "clove", "Garlic (minced)"), IngredientParser.parse("2 cloves Garlic (minced)"))
    }

    @Test
    fun `text without a leading number keeps everything in the name`() {
        assertEquals(ParsedIngredient(null, null, "Fresh Parsley & Black Pepper"), IngredientParser.parse("Fresh Parsley & Black Pepper"))
    }

    @Test
    fun `a number with nothing after it is not an ingredient amount`() {
        assertEquals(ParsedIngredient(null, null, "250"), IngredientParser.parse("250"))
        assertEquals(ParsedIngredient(null, null, "1/0 cup"), IngredientParser.parse("1/0 cup"))
    }
}
