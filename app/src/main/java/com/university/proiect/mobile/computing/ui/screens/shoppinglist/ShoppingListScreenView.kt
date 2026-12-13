package com.university.proiect.mobile.computing.ui.screens.shoppinglist

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.university.proiect.mobile.computing.model.Quantity
import com.university.proiect.mobile.computing.model.ShoppingListItem
import com.university.proiect.mobile.computing.ui.theme.ProiectMobileComputingTheme
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** The shopping list of the planned meals (#20), one week at a time, with check-off (#60). */
@Composable
fun ShoppingListScreenView(
    modifier: Modifier = Modifier,
    viewModel: ShoppingListViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ShoppingListContent(
        state = state,
        onPreviousWeek = viewModel::previousWeek,
        onNextWeek = viewModel::nextWeek,
        onCheckedChange = viewModel::setChecked,
        onClearChecked = viewModel::clearChecked,
        modifier = modifier
    )
}

/** Stateless version of the screen, for previews and to keep the UI free of logic. */
@Composable
fun ShoppingListContent(
    state: ShoppingListUiState,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onCheckedChange: (ShoppingListItem, Boolean) -> Unit,
    onClearChecked: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        OfflineBanner()

        WeekSelector(
            label = formatWeekRange(state.weekStart),
            onPreviousWeek = onPreviousWeek,
            onNextWeek = onNextWeek
        )

        when {
            state.isLoading -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            state.items.isEmpty() -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    text = "No meals planned this week.\nPlan some meals and their ingredients show up here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.outline,
                    textAlign = TextAlign.Center
                )
            }
            else -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Shopping Items (${state.checkedCount}/${state.items.size} checked)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (state.checkedCount > 0) {
                        TextButton(onClick = onClearChecked) { Text("Clear checked") }
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(state.items, key = { it.key }) { item ->
                        ShoppingRowItem(item = item, onCheckedChange = { checked -> onCheckedChange(item, checked) })
                    }
                }
            }
        }
    }
}

@Composable
private fun OfflineBanner() {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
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
                Icons.Default.ShoppingCart,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
            Column {
                Text(
                    text = "Grocery Shopping List",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "Made from your planned meals. Works offline at the store.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
private fun WeekSelector(label: String, onPreviousWeek: () -> Unit, onNextWeek: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(onClick = onPreviousWeek) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous week")
        }
        Text(text = label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        IconButton(onClick = onNextWeek) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next week")
        }
    }
}

@Composable
private fun ShoppingRowItem(item: ShoppingListItem, onCheckedChange: (Boolean) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Checkbox(checked = item.isChecked, onCheckedChange = onCheckedChange)
            Column {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    textDecoration = if (item.isChecked) TextDecoration.LineThrough else TextDecoration.None,
                    color = if (item.isChecked) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = amountText(item),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
    }
}

/** "500 g · 2 recipes", "3 tbsp + 50 g · 1 recipe", "some · 1 recipe" */
internal fun amountText(item: ShoppingListItem): String {
    val amounts = item.quantities.map { it.toDisplayText() } + if (item.hasUnmeasuredUse) listOf("some") else emptyList()
    val recipes = item.recipeIds.size
    return "${amounts.joinToString(" + ")} · $recipes ${if (recipes == 1) "recipe" else "recipes"}"
}

/** "7 Dec – 13 Dec" for the week starting at epoch day [weekStart]. */
internal fun formatWeekRange(weekStart: Long, locale: Locale = Locale.getDefault()): String {
    val format = SimpleDateFormat("d MMM", locale).apply { timeZone = TimeZone.getTimeZone("UTC") }
    fun day(epochDay: Long) = format.format(epochDay * 86_400_000L)
    return "${day(weekStart)} – ${day(weekStart + 6)}"
}

@Preview(showBackground = true)
@Composable
fun ShoppingListPreview() {
    ProiectMobileComputingTheme {
        ShoppingListContent(
            state = ShoppingListUiState(
                weekStart = 20_794L,
                isLoading = false,
                items = listOf(
                    ShoppingListItem("spaghetti", "Spaghetti", listOf(Quantity(500.0, "g")), false, setOf("a", "b")),
                    ShoppingListItem("parsley", "Fresh parsley", emptyList(), true, setOf("a"), isChecked = true)
                )
            ),
            onPreviousWeek = {},
            onNextWeek = {},
            onCheckedChange = { _, _ -> },
            onClearChecked = {}
        )
    }
}
