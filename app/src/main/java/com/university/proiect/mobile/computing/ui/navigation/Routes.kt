package com.university.proiect.mobile.computing.ui.navigation

import kotlinx.serialization.Serializable

/*
 * Every screen of the signed-in app is a route of the NavHost in SpoonfulApp.
 * Sign-in is not a route: MainActivity shows it instead of SpoonfulApp, so signing out
 * drops the whole back stack.
 *
 * A route's properties are its arguments. Navigation stores them in the destination's
 * SavedStateHandle under the property name, which is how the ViewModels read them.
 */

/** Name of the recipe id argument of [RecipeDetail] and [RecipeForm], as read from SavedStateHandle. */
const val RECIPE_ID_ARG = "recipeId"

// The five tabs of the bottom bar.
@Serializable object Home
@Serializable object Recipes
@Serializable object Planner
@Serializable object Favorites
@Serializable object Shopping

/** One recipe, opened from any list. */
@Serializable data class RecipeDetail(val recipeId: String)

/** The recipe form: a new recipe (#16) when [recipeId] is null, otherwise an edit (#17). */
@Serializable data class RecipeForm(val recipeId: String? = null)
