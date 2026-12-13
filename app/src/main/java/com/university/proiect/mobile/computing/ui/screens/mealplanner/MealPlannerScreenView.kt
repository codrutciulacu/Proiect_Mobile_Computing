package com.university.proiect.mobile.computing.ui.screens.mealplanner

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.university.proiect.mobile.computing.model.MealPlanEntry
import com.university.proiect.mobile.computing.model.MealSlot
import com.university.proiect.mobile.computing.model.Recipe
import com.university.proiect.mobile.computing.ui.screens.mealplanner.MealPlannerViewModel.Companion.dayLabel
import com.university.proiect.mobile.computing.ui.theme.ProiectMobileComputingTheme

@Composable
fun MealPlannerScreenView(
    modifier: Modifier = Modifier,
    viewModel: MealPlannerViewModel = hiltViewModel(),
    onRecipeClick: (Recipe) -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    // Results of planner actions, e.g. "You can't plan a day in the past"
    state.message?.let { message ->
        LaunchedEffect(message) {
            snackbarHostState.showSnackbar(message)
            viewModel.onMessageShown()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Banner highlighting offline-first capability per app-idea.md
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        Icons.Default.OfflineBolt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Column {
                        Text(
                            text = "Local Weekly Planner",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Plans are stored locally and work seamlessly offline.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            // Days of week selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                state.weekDays.forEach { day ->
                    FilterChip(
                        selected = day == state.selectedDay,
                        onClick = { viewModel.selectDay(day) },
                        label = { Text(dayLabel(day)) },
                    )
                }
            }

            Text(
                text = "${dayLabel(state.selectedDay)} meals",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            // Meal slots for selected day
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                MealSlot.entries.forEach { slot ->
                    val entry = state.selectedDayMeals[slot]
                    MealSlotCard(
                        slotName = slot.label,
                        mealPlan = entry,
                        canAssign = state.canPlanSelectedDay,
                        onAssignClick = { viewModel.openPicker(slot) },
                        onRemoveClick = { entry?.let { viewModel.removeMeal(it.meal.id) } },
                        onRecipeClick = onRecipeClick,
                    )
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    // Recipe picker, shown while a slot is being assigned
    state.pickerSlot?.let { slot ->
        AlertDialog(
            onDismissRequest = viewModel::closePicker,
            title = { Text("${slot.label} on ${dayLabel(state.selectedDay)}") },
            text = {
                LazyColumn {
                    items(state.recipes, key = { it.id }) { recipe ->
                        ListItem(
                            headlineContent = { Text(recipe.title) },
                            supportingContent = { Text("${recipe.prepTimeMinutes}m • ${recipe.calories} kcal") },
                            modifier = Modifier.clickable { viewModel.pickRecipe(recipe.id) },
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = viewModel::closePicker) { Text("Cancel") }
            },
        )
    }
}

@Composable
fun MealSlotCard(
    slotName: String,
    mealPlan: MealPlanEntry?,
    onAssignClick: () -> Unit,
    canAssign: Boolean = true,
    onRemoveClick: () -> Unit,
    onRecipeClick: (Recipe) -> Unit = {}
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = slotName.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.ExtraBold
                )
                if (mealPlan != null) {
                    TextButton(onClick = onRemoveClick) {
                        Text("Remove", color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            if (mealPlan != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onRecipeClick(mealPlan.recipe) }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Restaurant,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Column {
                            Text(
                                text = mealPlan.recipe.title,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${mealPlan.recipe.prepTimeMinutes}m • ${mealPlan.recipe.calories} kcal",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    if (canAssign) {
                        TextButton(onClick = onAssignClick) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Assign Recipe")
                        }
                    } else {
                        Text(
                            text = "Past days can't be planned",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun MealPlannerPreview() {
    ProiectMobileComputingTheme {
        MealPlannerScreenView()
    }
}
