package com.university.proiect.mobile.computing.ui.screens.recipeform

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.university.proiect.mobile.computing.ui.theme.ProiectMobileComputingTheme

/**
 * Recipe form: a new recipe (#16) when [recipeId] is null, otherwise editing that recipe (#17).
 * Calls [onSaved] once the recipe is saved in Room.
 */
@Composable
fun RecipeFormScreenView(
    onBackClick: () -> Unit,
    onSaved: (recipeId: String) -> Unit,
    modifier: Modifier = Modifier,
    recipeId: String? = null
) {
    val viewModel = hiltViewModel<RecipeFormViewModel, RecipeFormViewModel.Factory>(
        key = recipeId ?: "new-recipe"
    ) { factory -> factory.create(recipeId) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.savedRecipeId) {
        state.savedRecipeId?.let(onSaved)
    }

    RecipeFormContent(
        state = state,
        actions = RecipeFormActions(
            onTitleChange = viewModel::onTitleChange,
            onPrepTimeChange = viewModel::onPrepTimeChange,
            onCaloriesChange = viewModel::onCaloriesChange,
            onCategoryChange = viewModel::onCategoryChange,
            onIngredientChange = viewModel::onIngredientChange,
            onAddIngredient = viewModel::addIngredient,
            onRemoveIngredient = viewModel::removeIngredient,
            onInstructionsChange = viewModel::onInstructionsChange,
            onSave = viewModel::save,
            onBack = onBackClick
        ),
        modifier = modifier
    )
}

/** Everything the form can do, grouped so the stateless content has one parameter for it. */
data class RecipeFormActions(
    val onTitleChange: (String) -> Unit = {},
    val onPrepTimeChange: (String) -> Unit = {},
    val onCaloriesChange: (String) -> Unit = {},
    val onCategoryChange: (String) -> Unit = {},
    val onIngredientChange: (Long, String) -> Unit = { _, _ -> },
    val onAddIngredient: () -> Unit = {},
    val onRemoveIngredient: (Long) -> Unit = {},
    val onInstructionsChange: (String) -> Unit = {},
    val onSave: () -> Unit = {},
    val onBack: () -> Unit = {}
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeFormContent(
    state: RecipeFormUiState,
    actions: RecipeFormActions,
    modifier: Modifier = Modifier
) {
    val form = state.form
    val errors = state.visibleErrors

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(if (state.isEditing) "Edit Recipe" else "New Recipe", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        if (state.isLoading || state.recipeNotFound) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                if (state.isLoading) {
                    CircularProgressIndicator()
                } else {
                    Text(
                        "This recipe no longer exists, so it cannot be edited.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
            return@Scaffold
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = form.title,
                onValueChange = actions.onTitleChange,
                label = { Text("Title") },
                isError = errors.title != null,
                supportingText = errors.title?.let { { Text(it) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = form.prepTimeMinutes,
                    onValueChange = actions.onPrepTimeChange,
                    label = { Text("Prep time (min)") },
                    isError = errors.prepTime != null,
                    supportingText = errors.prepTime?.let { { Text(it) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = form.calories,
                    onValueChange = actions.onCaloriesChange,
                    label = { Text("Calories (optional)") },
                    isError = errors.calories != null,
                    supportingText = errors.calories?.let { { Text(it) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = form.category,
                onValueChange = actions.onCategoryChange,
                label = { Text("Category") },
                isError = errors.category != null,
                supportingText = errors.category?.let { { Text(it) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth()
            )
            if (state.categories.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.categories.forEach { category ->
                        FilterChip(
                            selected = form.category.trim().equals(category, ignoreCase = true),
                            onClick = { actions.onCategoryChange(category) },
                            label = { Text(category) }
                        )
                    }
                }
            }

            Text("Ingredients", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            form.ingredients.forEachIndexed { index, row ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = row.text,
                        onValueChange = { actions.onIngredientChange(row.id, it) },
                        placeholder = { Text("e.g. 250 g spaghetti") },
                        label = { Text("Ingredient ${index + 1}") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { actions.onRemoveIngredient(row.id) }) {
                        Icon(Icons.Default.Close, contentDescription = "Remove ingredient ${index + 1}")
                    }
                }
            }
            errors.ingredients?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = actions.onAddIngredient) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Add ingredient")
            }

            OutlinedTextField(
                value = form.instructions,
                onValueChange = actions.onInstructionsChange,
                label = { Text("Steps") },
                placeholder = { Text("One step per line") },
                isError = errors.instructions != null,
                supportingText = { Text(errors.instructions ?: "One step per line") },
                minLines = 4,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = actions.onSave,
                enabled = !state.isSaving,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    when {
                        state.isSaving -> "Saving..."
                        state.isEditing -> "Save changes"
                        else -> "Save recipe"
                    }
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun RecipeFormPreview() {
    ProiectMobileComputingTheme {
        RecipeFormContent(
            state = RecipeFormUiState(
                form = RecipeForm(title = "Tomato soup", ingredients = listOf(IngredientRow(0, "500 g tomatoes"))),
                showErrors = true,
                categories = listOf("Breakfast", "Lunch", "Quick Dinner")
            ),
            actions = RecipeFormActions()
        )
    }
}
