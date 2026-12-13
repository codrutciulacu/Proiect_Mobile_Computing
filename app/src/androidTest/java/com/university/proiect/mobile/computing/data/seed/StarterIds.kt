package com.university.proiect.mobile.computing.data.seed

import com.university.proiect.mobile.computing.data.local.AppDatabase
import kotlinx.coroutines.flow.first

/** Titles of the starter recipes used by tests. */
object StarterTitles {
    const val PASTA = "Lemon Garlic Butter Pasta"
    const val FAJITAS = "One-Pan Chicken Fajitas"
    const val TOAST = "Avocado Egg Toast"
    const val STIR_FRY = "Quick Beef Stir Fry"
}

/** Id of the seeded starter recipe called [title]. Starter ids are random since #25. */
suspend fun AppDatabase.starterId(title: String): String =
    recipeDao().observeAll().first().first { it.recipe.title == title }.recipe.id
