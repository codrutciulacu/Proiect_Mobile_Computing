package com.university.proiect.mobile.computing.commons.utils

import com.university.proiect.mobile.computing.data.repository.RecipeFilter
import com.university.proiect.mobile.computing.data.repository.RecipeRepository
import com.university.proiect.mobile.computing.model.Recipe
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * In-memory [RecipeRepository] for ViewModel tests. Reads are Flows over [recipes], so a save
 * or delete is seen by every reader, like with Room. Deleted recipes disappear from reads.
 */
class FakeRecipeRepository(initial: List<Recipe> = emptyList()) : RecipeRepository {

    val recipes = MutableStateFlow(initial.associateBy { it.id })
    val saved = mutableListOf<Recipe>()
    val deleted = mutableListOf<String>()
    val categories = MutableStateFlow(listOf("Breakfast", "Lunch"))
    private var ids = 0

    override fun newRecipeId() = "new-${++ids}"

    override suspend fun saveRecipe(recipe: Recipe) {
        saved += recipe
        recipes.update { it + (recipe.id to recipe) }
    }

    override suspend fun deleteRecipe(id: String) {
        deleted += id
        recipes.update { it - id }
    }

    override suspend fun setFavorite(id: String, isFavorite: Boolean): Boolean {
        val recipe = recipes.value[id] ?: return false
        recipes.update { it + (id to recipe.copy(isFavorite = isFavorite)) }
        return true
    }

    override fun observeRecipe(id: String): Flow<Recipe?> = recipes.map { it[id] }
    override fun observeRecipes(): Flow<List<Recipe>> = recipes.map { it.values.sortedBy { r -> r.title } }
    override fun observeCategories(): Flow<List<String>> = categories
    override fun observeFavorites(): Flow<List<Recipe>> = observeRecipes().map { list -> list.filter { it.isFavorite } }
    override fun searchRecipes(filter: RecipeFilter): Flow<List<Recipe>> = observeRecipes()
    override fun observeSearch(filters: Flow<RecipeFilter>): Flow<List<Recipe>> = observeRecipes()
}
