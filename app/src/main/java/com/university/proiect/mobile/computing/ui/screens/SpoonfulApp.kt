package com.university.proiect.mobile.computing.ui.screens

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.university.proiect.mobile.computing.ui.navigation.Favorites
import com.university.proiect.mobile.computing.ui.navigation.Home
import com.university.proiect.mobile.computing.ui.navigation.Planner
import com.university.proiect.mobile.computing.ui.navigation.RecipeDetail
import com.university.proiect.mobile.computing.ui.navigation.RecipeForm
import com.university.proiect.mobile.computing.ui.navigation.Recipes
import com.university.proiect.mobile.computing.ui.navigation.Shopping
import com.university.proiect.mobile.computing.ui.screens.favorites.FavoritesScreenView
import com.university.proiect.mobile.computing.ui.screens.home.HomeScreenView
import com.university.proiect.mobile.computing.ui.screens.mealplanner.MealPlannerScreenView
import com.university.proiect.mobile.computing.ui.screens.recipedetails.RecipeDetailScreenView
import com.university.proiect.mobile.computing.ui.screens.recipeform.RecipeFormScreenView
import com.university.proiect.mobile.computing.ui.screens.recipelist.RecipeScreenView
import com.university.proiect.mobile.computing.ui.screens.shoppinglist.ShoppingListScreenView
import com.university.proiect.mobile.computing.ui.theme.ProiectMobileComputingTheme
import kotlin.reflect.KClass

/** One tab of the bottom bar: its route, its bar item and the title shown in the top bar. */
private data class Tab(
    val route: Any,
    val label: String,
    val icon: ImageVector,
    val title: String
)

private val tabs = listOf(
    Tab(Home, "Home", Icons.Default.Home, "Spoonful"),
    Tab(Recipes, "Recipes", Icons.Default.RestaurantMenu, "Recipes Catalog"),
    Tab(Planner, "Planner", Icons.Default.CalendarMonth, "Meal Planner"),
    Tab(Favorites, "Favorites", Icons.Default.Favorite, "Go-To Favorites"),
    Tab(Shopping, "Shopping", Icons.Default.ShoppingCart, "Shopping List")
)

/**
 * The signed-in app: one NavHost for every screen (see ui/navigation/Routes.kt).
 *
 * The top bar, bottom bar and "Add recipe" button are shown only on the five tabs; the recipe
 * detail and the recipe form use the whole screen. The NavController and its back stack live
 * here, so signing out (MainActivity removes this composable) also clears the back stack.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpoonfulApp(
    modifier: Modifier = Modifier,
    accountEmail: String? = null,
    onSignOutClick: () -> Unit = {}
) {
    val navController = rememberNavController()
    val currentEntry by navController.currentBackStackEntryAsState()
    val currentTab = tabs.firstOrNull { currentEntry?.destination.isOn(it.route::class) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        // Only the bars add padding; the full-screen recipe screens handle the system bars themselves.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            if (currentTab != null) {
                TopAppBar(
                    title = { Text(text = currentTab.title, fontWeight = FontWeight.Bold, fontSize = 22.sp) },
                    actions = { ProfileMenu(accountEmail = accountEmail, onSignOutClick = onSignOutClick) },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    )
                )
            }
        },
        floatingActionButton = {
            if (currentTab?.route == Recipes) {
                ExtendedFloatingActionButton(
                    onClick = { navController.navigate(RecipeForm()) },
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("Add recipe") }
                )
            }
        },
        bottomBar = {
            if (currentTab != null) {
                NavigationBar {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                            selected = tab == currentTab,
                            onClick = { navController.navigateToTab(tab.route) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Home,
            modifier = Modifier.fillMaxSize().padding(innerPadding)
        ) {
            composable<Home> { entry ->
                HomeScreenView(
                    onRecipeClick = { id -> entry.ifResumed { navController.navigate(RecipeDetail(id)) } },
                    onSeeAllFavoritesClick = { navController.navigateToTab(Favorites) }
                )
            }
            composable<Recipes> { entry ->
                RecipeScreenView(
                    onRecipeClick = { id -> entry.ifResumed { navController.navigate(RecipeDetail(id)) } }
                )
            }
            composable<Planner> { entry ->
                MealPlannerScreenView(
                    onRecipeClick = { id -> entry.ifResumed { navController.navigate(RecipeDetail(id)) } }
                )
            }
            composable<Favorites> { entry ->
                FavoritesScreenView(
                    onRecipeClick = { id -> entry.ifResumed { navController.navigate(RecipeDetail(id)) } }
                )
            }
            composable<Shopping> {
                ShoppingListScreenView()
            }
            composable<RecipeDetail> { entry ->
                RecipeDetailScreenView(
                    onBackClick = { entry.ifResumed { navController.popBackStack() } },
                    onEditClick = { id -> entry.ifResumed { navController.navigate(RecipeForm(id)) } }
                )
            }
            composable<RecipeForm> { entry ->
                // A new recipe was opened from Recipes and an edit from its detail screen, so
                // going back after saving shows the list or the updated detail.
                RecipeFormScreenView(
                    onBackClick = { entry.ifResumed { navController.popBackStack() } },
                    onSaved = { entry.ifResumed { navController.popBackStack() } }
                )
            }
        }
    }
}

/** True when this destination is the route [route] (or inside it). */
private fun NavDestination?.isOn(route: KClass<*>): Boolean =
    this?.hierarchy?.any { it.hasRoute(route) } == true

/**
 * Switches tab like a bottom bar should: one copy of each tab, Back from any tab goes to Home,
 * and each tab keeps its state (scroll, search text) when you come back to it.
 */
private fun NavController.navigateToTab(route: Any) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/**
 * Runs [action] only while this screen is the one on top. A double tap, or a tap during the
 * transition to another screen, would otherwise open a screen twice or go back two screens.
 */
private inline fun NavBackStackEntry.ifResumed(action: () -> Unit) {
    if (lifecycle.currentState == Lifecycle.State.RESUMED) action()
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
