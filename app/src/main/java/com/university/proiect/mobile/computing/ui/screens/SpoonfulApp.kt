package com.university.proiect.mobile.computing.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.sp
import com.university.proiect.mobile.computing.model.Recipe
import com.university.proiect.mobile.computing.ui.screens.favorites.FavoritesScreenView
import com.university.proiect.mobile.computing.ui.screens.mealplanner.MealPlannerScreenView
import com.university.proiect.mobile.computing.ui.screens.recipedetails.RecipeDetailScreenView
import com.university.proiect.mobile.computing.ui.screens.recipeform.RecipeFormScreenView
import com.university.proiect.mobile.computing.ui.screens.favorites.FavoritesScreenView
import com.university.proiect.mobile.computing.ui.screens.shoppinglist.ShoppingListScreenView
import com.university.proiect.mobile.computing.ui.screens.recipelist.RecipeScreenView
import com.university.proiect.mobile.computing.ui.theme.ProiectMobileComputingTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpoonfulApp(
    modifier: Modifier = Modifier,
    accountEmail: String? = null,
    onSignOutClick: () -> Unit = {}
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedRecipeForDetail by remember { mutableStateOf<Recipe?>(null) }
    var isCreatingRecipe by remember { mutableStateOf(false) }
    var editingRecipeId by remember { mutableStateOf<String?>(null) }

    if (isCreatingRecipe) {
        // Create-recipe form (#16); a saved recipe goes to Room and the user is back on Recipes.
        BackHandler { isCreatingRecipe = false }
        RecipeFormScreenView(
            modifier = modifier,
            onBackClick = { isCreatingRecipe = false },
            onSaved = {
                isCreatingRecipe = false
                selectedTab = 1
            }
        )
    } else if (editingRecipeId != null) {
        // Edit form (#17), opened from the recipe detail; closing it goes back to the detail,
        // which reads the recipe from Room and so already shows the change.
        BackHandler { editingRecipeId = null }
        RecipeFormScreenView(
            recipeId = editingRecipeId,
            modifier = modifier,
            onBackClick = { editingRecipeId = null },
            onSaved = { editingRecipeId = null }
        )
    } else if (selectedRecipeForDetail != null) {
        BackHandler {
            selectedRecipeForDetail = null
        }
        RecipeDetailScreenView(
            recipeId = selectedRecipeForDetail!!.id,
            modifier = modifier,
            onBackClick = { selectedRecipeForDetail = null },
            onEditClick = { id -> editingRecipeId = id }
        )
    } else {
        Scaffold(
            modifier = modifier.fillMaxSize(),
            topBar = {
                TopAppBar(
                    title = {
                        val titleText = when (selectedTab) {
                            0 -> "Spoonful"
                            1 -> "Recipes Catalog"
                            2 -> "Meal Planner"
                            3 -> "Go-To Favorites"
                            4 -> "Shopping List"
                            else -> "Spoonful"
                        }
                        Text(text = titleText, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                    },
                    actions = {
                        ProfileMenu(accountEmail = accountEmail, onSignOutClick = onSignOutClick)
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    )
                )
            },
            floatingActionButton = {
                if (selectedTab == 1) {
                    ExtendedFloatingActionButton(
                        onClick = { isCreatingRecipe = true },
                        icon = { Icon(Icons.Default.Add, contentDescription = null) },
                        text = { Text("Add recipe") }
                    )
                }
            },
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(
                        icon = { Icon(Icons.Default.Home, contentDescription = "Home") },
                        label = { Text("Home") },
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 }
                    )
                    NavigationBarItem(
                        icon = { Icon(Icons.Default.RestaurantMenu, contentDescription = "Recipes") },
                        label = { Text("Recipes") },
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 }
                    )
                    NavigationBarItem(
                        icon = { Icon(Icons.Default.CalendarMonth, contentDescription = "Planner") },
                        label = { Text("Planner") },
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 }
                    )
                    NavigationBarItem(
                        icon = { Icon(Icons.Default.Favorite, contentDescription = "Favorites") },
                        label = { Text("Favorites") },
                        selected = selectedTab == 3,
                        onClick = { selectedTab = 3 }
                    )
                    NavigationBarItem(
                        icon = { Icon(Icons.Default.ShoppingCart, contentDescription = "Shopping") },
                        label = { Text("Shopping") },
                        selected = selectedTab == 4,
                        onClick = { selectedTab = 4 }
                    )
                }
            }
        ) { innerPadding ->
            val contentModifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)

            when (selectedTab) {
                0 -> HomeScreenView(
                    modifier = contentModifier,
                    onRecipeClick = { recipe -> selectedRecipeForDetail = recipe },
                    onSeeAllFavoritesClick = { selectedTab = 3 }
                )
                1 -> RecipeScreenView(
                    modifier = contentModifier,
                    onRecipeClick = { recipe -> selectedRecipeForDetail = recipe }
                )
                2 -> MealPlannerScreenView(
                    modifier = contentModifier,
                    onRecipeClick = { recipe -> selectedRecipeForDetail = recipe }
                )
                3 -> FavoritesScreenView(
                    modifier = contentModifier,
                    onRecipeClick = { recipe -> selectedRecipeForDetail = recipe }
                )
                4 -> ShoppingListScreenView(modifier = contentModifier)
            }
        }
    }
}

/** Profile icon in the top bar: shows who is signed in and the "Sign out" action (#78). */
@Composable
private fun ProfileMenu(accountEmail: String?, onSignOutClick: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    IconButton(onClick = { expanded = true }) {
        Icon(
            Icons.Default.AccountCircle,
            contentDescription = "Profile",
            tint = MaterialTheme.colorScheme.secondary
        )
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        DropdownMenuItem(
            text = { Text(accountEmail ?: "Signed in") },
            onClick = {},
            enabled = false
        )
        DropdownMenuItem(
            text = { Text("Sign out") },
            leadingIcon = { Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null) },
            onClick = {
                expanded = false
                onSignOutClick()
            }
        )
    }
}

@Preview(showBackground = true)
@Composable
fun SpoonfulAppPreview() {
    ProiectMobileComputingTheme {
        SpoonfulApp()
    }
}
