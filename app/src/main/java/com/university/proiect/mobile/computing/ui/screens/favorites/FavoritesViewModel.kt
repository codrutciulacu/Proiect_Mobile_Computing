package com.university.proiect.mobile.computing.ui.screens.favorites

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.university.proiect.mobile.computing.data.repository.RecipeRepository
import com.university.proiect.mobile.computing.model.Recipe
import com.university.proiect.mobile.computing.ui.stateInUi
import dagger.hilt.android.lifecycle.HiltViewModel
import jakarta.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

@HiltViewModel
class FavoritesViewModel @Inject constructor(
    private val repository: RecipeRepository
) : ViewModel() {
    val favoriteRecipes: Flow<List<Recipe>> =
        repository.observeFavorites().stateInUi(viewModelScope, emptyList())

    fun onRemoveFavorite(recipeId: String) {
        viewModelScope.launch {
            repository.setFavorite(recipeId, false)
        }
    }
}