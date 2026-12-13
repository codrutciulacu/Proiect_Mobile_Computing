package com.university.proiect.mobile.computing.ui.screens.recipedetails

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.university.proiect.mobile.computing.data.repository.RecipeRepository
import com.university.proiect.mobile.computing.model.Recipe
import com.university.proiect.mobile.computing.model.Review
import com.university.proiect.mobile.computing.ui.stateInUi
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.collections.plus

data class RecipeDetailUiState(
    val isLoading: Boolean = true,
    val recipe: Recipe? = null,
) {
    /**
     * Room has no such recipe, or it was deleted (#15): the id came from an old screen, or the
     * recipe was deleted here or on another device while it was open. The screen says so.
     */
    val isMissing: Boolean get() = !isLoading && recipe == null
}

@HiltViewModel(assistedFactory = RecipeDetailViewModel.Factory::class)
class RecipeDetailViewModel @AssistedInject constructor(
    @Assisted private val recipeId: String,
    private val repository: RecipeRepository,
) : ViewModel() {

    val uiState: StateFlow<RecipeDetailUiState> = repository.observeRecipe(recipeId)
        .map { RecipeDetailUiState(isLoading = false, recipe = it) }
        .stateInUi(viewModelScope, RecipeDetailUiState())

    var checkedIngredients by mutableStateOf(setOf<Int>())
    var completedSteps by mutableStateOf(setOf<Int>())

    var newReviewAuthor by mutableStateOf("")
    var newReviewComment by mutableStateOf("")
    var newReviewRating by mutableStateOf(5)
    var reviewList by mutableStateOf(emptyList<Review>())
    var isReviewDialogOpen by mutableStateOf(false)

    val snackbarHostState = SnackbarHostState()

    fun onToggleFavorite() {
        val recipe = uiState.value.recipe ?: return
        viewModelScope.launch { repository.setFavorite(recipe.id, !recipe.isFavorite) }
    }

    fun addReview() {
        if (newReviewAuthor.isNotBlank() && newReviewComment.isNotBlank()) {
            reviewList += Review(
                author = newReviewAuthor.trim(),
                rating = newReviewRating,
                comment = newReviewComment.trim()
            )
            newReviewAuthor = ""
            newReviewComment = ""
            isReviewDialogOpen = false
        }
    }

    /** The "Delete recipe?" confirmation is open (#17). */
    var isDeleteDialogOpen by mutableStateOf(false)

    /** Set after a confirmed delete; the screen then closes. */
    var isDeleted by mutableStateOf(false)
        private set

    /**
     * Deletes the recipe after the user confirmed (#17). Soft delete in Room, marked for sync:
     * the recipe disappears from every list at once, and its planned meals are hidden from the
     * planner and the shopping list (they are removed with the recipe once the deletion is synced).
     */
    fun deleteRecipe() {
        isDeleteDialogOpen = false
        if (isDeleted) return
        isDeleted = true
        viewModelScope.launch { repository.deleteRecipe(recipeId) }
    }

    @AssistedFactory
    interface Factory {
        fun create(recipeId: String): RecipeDetailViewModel
    }

}
