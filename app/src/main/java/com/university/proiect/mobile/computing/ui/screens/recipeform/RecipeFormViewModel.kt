package com.university.proiect.mobile.computing.ui.screens.recipeform

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.university.proiect.mobile.computing.data.repository.RecipeRepository
import com.university.proiect.mobile.computing.ui.stateInUi
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the recipe form shows. */
data class RecipeFormUiState(
    val form: RecipeForm = RecipeForm(),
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
 * Create-recipe form (#16): title, prep time, calories, category, ingredient rows that can be
 * added, edited and removed, and the steps. Saving validates first ([RecipeFormRules]); a valid
 * recipe is written to Room through [RecipeRepository.saveRecipe], which marks it for sync.
 */
@HiltViewModel
class RecipeFormViewModel @Inject constructor(
    private val repository: RecipeRepository
) : ViewModel() {

    private val state = MutableStateFlow(RecipeFormUiState())
    private var nextRowId = 1L // row 0 is the empty row of a new form

    val uiState: StateFlow<RecipeFormUiState> = combine(state, repository.observeCategories()) { s, categories ->
        s.copy(categories = categories)
    }.stateInUi(viewModelScope, RecipeFormUiState())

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
        if (current.isSaving || current.savedRecipeId != null) return
        if (!current.errors.isValid) {
            state.update { it.copy(showErrors = true) }
            return
        }
        state.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val id = repository.newRecipeId()
            repository.saveRecipe(RecipeFormRules.toRecipe(current.form, id))
            state.update { it.copy(isSaving = false, savedRecipeId = id) }
        }
    }
}
