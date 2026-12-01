package com.university.proiect.mobile.computing.data.repository

/**
 * What the user typed and selected on the recipe list.
 *
 * @param query matched against recipe titles and ingredient names; blank means no filter.
 * @param category exact category to show, or null for all categories ("All" chip).
 */
data class RecipeFilter(
    val query: String = "",
    val category: String? = null
)
