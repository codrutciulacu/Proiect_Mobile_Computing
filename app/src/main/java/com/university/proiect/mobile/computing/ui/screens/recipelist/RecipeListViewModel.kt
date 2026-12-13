package com.university.proiect.mobile.computing.ui.screens.recipelist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.university.proiect.mobile.computing.data.repository.RecipeFilter
import com.university.proiect.mobile.computing.data.repository.RecipeRepository
import com.university.proiect.mobile.computing.model.Recipe
import com.university.proiect.mobile.computing.ui.stateInUi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

const val ALL_CATEGORIES = "All"

data class RecipeListUiState(
    val isLoading: Boolean = true,
    val recipes: List<Recipe> = emptyList(),
    val query: String = "",
    val selectedCategory: String = ALL_CATEGORIES
)

@HiltViewModel
class RecipeListViewModel @Inject constructor(
    private val repository: RecipeRepository
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val selectedCategory = MutableStateFlow(ALL_CATEGORIES)

    private val filter = combine(searchQuery, selectedCategory) { query, category ->
        RecipeFilter(query = query, category = category.takeUnless { it == ALL_CATEGORIES })
    }

    val uiState = combine(
        repository.observeSearch(filter),
        searchQuery,
        selectedCategory
    ) { recipes, query, category ->
        RecipeListUiState(
            isLoading = false,
            recipes = recipes,
            query = query,
            selectedCategory = category
        )
    }.stateInUi(viewModelScope, RecipeListUiState())

    fun onQueryChange(query: String) {
        searchQuery.value = query
    }

    fun onCategorySelected(category: String) {
        selectedCategory.value = category
    }

    fun toggleFavorite(recipe: Recipe){
        viewModelScope.launch {
            repository.setFavorite(recipe.id, !recipe.isFavorite)
        }
    }
}
