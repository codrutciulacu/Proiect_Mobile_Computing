package com.university.proiect.mobile.computing.ui.screens.recipeform

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.university.proiect.mobile.computing.data.repository.RecipeRepository
import com.university.proiect.mobile.computing.model.Recipe
import com.university.proiect.mobile.computing.ui.stateInUi
import androidx.lifecycle.SavedStateHandle
import com.university.proiect.mobile.computing.ui.navigation.RECIPE_ID_ARG
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the recipe form shows. */
data class RecipeFormUiState(
    val form: RecipeForm = RecipeForm(),
    /** True when an existing recipe is edited (#17), false for a new one (#16). */
    val isEditing: Boolean = false,
    /** True while the recipe to edit is read from Room. */
    val isLoading: Boolean = false,
    /** The recipe to edit no longer exists (e.g. deleted meanwhile); the screen says so. */
    val recipeNotFound: Boolean = false,
    /** False until the first "Save" tap, so an empty new form does not start full of errors. */
    val showErrors: Boolean = false,
    val isSaving: Boolean = false,
    /** Set once the recipe is in Room; the screen then closes. */
    val savedRecipeId: String? = null,
    /** Existing categories, offered as quick choices. */
    val categories: List<String> = emptyList()
) {
    val errors: RecipeFormErrors get() = RecipeFormRules.validate(form)

    /** The errors to show next to the fields. */
    val visibleErrors: RecipeFormErrors get() = if (showErrors) errors else RecipeFormErrors()
}

/**
 * Recipe form: creates a recipe (#16) when [recipeId] is null, otherwise edits that recipe (#17).
 * The id comes from the [RecipeForm][com.university.proiect.mobile.computing.ui.navigation.RecipeForm]
 * route through [SavedStateHandle].
 *
 * Title, prep time, calories, category, ingredient rows that can be added, edited and removed,
 * and the steps. Saving validates first ([RecipeFormRules]); a valid recipe is written to Room
 * through [RecipeRepository.saveRecipe], which marks it for sync. An edit keeps the recipe's id,
 * so every screen reading it from Room shows the change at once.
 */
@HiltViewModel
class RecipeFormViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: RecipeRepository
) : ViewModel() {

    /** Null opens an empty form for a new recipe. */
    private val recipeId: String? = savedStateHandle[RECIPE_ID_ARG]

    private val state = MutableStateFlow(RecipeFormUiState(isEditing = recipeId != null, isLoading = recipeId != null))
    private var nextRowId = 1L // row 0 is the empty row of a new form

    /** The recipe as it was before editing; keeps what the form does not show. */
    private var original: Recipe? = null

    val uiState: StateFlow<RecipeFormUiState> = combine(state, repository.observeCategories()) { s, categories ->
        s.copy(categories = categories)
    }.stateInUi(viewModelScope, state.value)

    init {
        if (recipeId != null) viewModelScope.launch { load(recipeId) }
    }

    private suspend fun load(id: String) {
        val recipe = repository.observeRecipe(id).first()
        original = recipe
        if (recipe == null) {
            state.update { it.copy(isLoading = false, recipeNotFound = true) }
            return
        }
        nextRowId = recipe.ingredients.size.toLong()
        state.update { it.copy(isLoading = false, form = RecipeFormRules.formOf(recipe)) }
    }

    private fun editForm(change: (RecipeForm) -> RecipeForm) = state.update { it.copy(form = change(it.form)) }

    fun onTitleChange(value: String) = editForm { it.copy(title = value) }
    fun onPrepTimeChange(value: String) = editForm { it.copy(prepTimeMinutes = value) }
    fun onCaloriesChange(value: String) = editForm { it.copy(calories = value) }
    fun onCategoryChange(value: String) = editForm { it.copy(category = value) }
    fun onInstructionsChange(value: String) = editForm { it.copy(instructions = value) }

    fun addIngredient() = editForm { it.copy(ingredients = it.ingredients + IngredientRow(nextRowId++, "")) }

    fun onIngredientChange(rowId: Long, value: String) = editForm { form ->
        form.copy(ingredients = form.ingredients.map { if (it.id == rowId) it.copy(text = value) else it })
    }

    /** Removes a row; the last row is emptied instead, so there is always one to type in. */
    fun removeIngredient(rowId: Long) = editForm { form ->
        val left = form.ingredients.filterNot { it.id == rowId }
        form.copy(ingredients = left.ifEmpty { listOf(IngredientRow(nextRowId++, "")) })
    }

    /** Validates and saves. Shows the errors instead when something is missing or wrong. */
    fun save() {
        val current = state.value
        if (current.isLoading || current.recipeNotFound || current.isSaving || current.savedRecipeId != null) return
        if (!current.errors.isValid) {
            state.update { it.copy(showErrors = true) }
            return
        }
        state.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val id = recipeId ?: repository.newRecipeId()
            repository.saveRecipe(RecipeFormRules.toRecipe(current.form, id, base = original))
            state.update { it.copy(isSaving = false, savedRecipeId = id) }
        }
    }
}
