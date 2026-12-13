package com.university.proiect.mobile.computing.ui.screens.mealplanner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.university.proiect.mobile.computing.data.repository.MealPlanRepository
import com.university.proiect.mobile.computing.data.repository.MealPlanResult
import com.university.proiect.mobile.computing.data.repository.RecipeRepository
import com.university.proiect.mobile.computing.data.repository.localEpochDay
import com.university.proiect.mobile.computing.model.MealPlanEntry
import com.university.proiect.mobile.computing.model.MealSlot
import com.university.proiect.mobile.computing.model.Recipe
import com.university.proiect.mobile.computing.ui.stateInUi
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class MealPlannerUiState(
    val isLoading: Boolean = true,
    /** Today as an epoch day; days before it cannot be planned. */
    val today: Long = 0,
    val weekStartDay: Long = 0,
    val selectedDay: Long = 0,
    val weekDays: List<Long> = emptyList(),
    val days: Map<Long, Map<MealSlot, MealPlanEntry>> = emptyMap(),
    val message: String? = null,
    /** The slot the recipe picker is open for, or null when the picker is closed. */
    val pickerSlot: MealSlot? = null,
    /** Recipes the user can choose from in the picker. */
    val recipes: List<Recipe> = emptyList(),
    /** The meal the "Move" dialog is open for (#19), or null when it is closed. */
    val movingMeal: MealPlanEntry? = null,
    /** Days a meal can be moved to: today and the next six days. */
    val moveDays: List<Long> = emptyList(),
    /** Slots that already have a meal on [moveDays]; a meal can only move to an empty slot. */
    val occupiedSlots: Map<Long, Set<MealSlot>> = emptyMap(),
) {
    val selectedDayMeals: Map<MealSlot, MealPlanEntry>
        get() = days[selectedDay].orEmpty()

    /** True when the meal being moved can go to [slot] on [day]: not in the past, and empty. */
    fun canMoveTo(day: Long, slot: MealSlot): Boolean =
        day >= today && slot !in occupiedSlots[day].orEmpty()

    /** False for days before today: the repository refuses to plan them. */
    val canPlanSelectedDay: Boolean
        get() = selectedDay >= today
}

@OptIn(ExperimentalCoroutinesApi::class) // for flatMapLatest
@HiltViewModel
class MealPlannerViewModel @Inject constructor(
    private val repository: MealPlanRepository,
    recipeRepository: RecipeRepository
) : ViewModel() {

    companion object {
        private const val MILLIS_PER_DAY = 86_400_000L

        /** How many days, from today, the Move dialog offers (#19). */
        const val MOVE_DAYS = 7L

        fun dayLabel(day: Long, locale: Locale = Locale.getDefault()): String =
            SimpleDateFormat("EEE d", locale)
                .apply { timeZone = TimeZone.getTimeZone("UTC") }
                .format(Date(day * MILLIS_PER_DAY))
    }

    private val weekStart = MutableStateFlow(currentWeekStart())
    private val selectedDay = MutableStateFlow(today())
    private val message = MutableStateFlow<String?>(null)
    private val pickerSlot = MutableStateFlow<MealSlot?>(null)
    private val movingMeal = MutableStateFlow<MealPlanEntry?>(null)

    /**
     * While the Move dialog is open: which slots are taken from today on, for [MOVE_DAYS] days.
     * Read from Room, so it is right also for days outside the week on screen.
     */
    private val occupiedSlots: Flow<Map<Long, Set<MealSlot>>> =
        movingMeal.flatMapLatest { meal ->
            if (meal == null) {
                flowOf(emptyMap())
            } else {
                val today = today()
                repository.observeRange(today, today + MOVE_DAYS - 1).map { meals ->
                    meals.groupBy({ it.meal.epochDay }, { it.meal.slot }).mapValues { it.value.toSet() }
                }
            }
        }

    /** Re-subscribes to Room whenever the week changes. */
    private val weekMeals: Flow<List<MealPlanEntry>> =
        weekStart.flatMapLatest { start -> repository.observeWeek(start) }

    val uiState: StateFlow<MealPlannerUiState> =
        combine(weekStart, selectedDay, weekMeals, message) { start, day, meals, msg ->
            MealPlannerUiState(
                isLoading = false,
                today = today(),
                weekStartDay = start,
                selectedDay = day,
                weekDays = (start until start + 7).toList(),
                days = meals
                    .groupBy { it.meal.epochDay }
                    .mapValues { (_, dayMeals) -> dayMeals.associateBy { it.meal.slot } },
                message = msg,
            )
        }
            // combine takes at most 5 flows, so the picker inputs are added in a second step
            .combine(pickerSlot) { state, slot -> state.copy(pickerSlot = slot) }
            .combine(recipeRepository.observeRecipes()) { state, recipes -> state.copy(recipes = recipes) }
            .combine(movingMeal) { state, meal ->
                state.copy(
                    movingMeal = meal,
                    moveDays = if (meal == null) emptyList() else (state.today until state.today + MOVE_DAYS).toList()
                )
            }
            .combine(occupiedSlots) { state, occupied -> state.copy(occupiedSlots = occupied) }
            .stateInUi(viewModelScope, MealPlannerUiState())

    fun selectDay(day: Long) { selectedDay.value = day }

    fun nextWeek() = moveWeek(+7)
    fun previousWeek() = moveWeek(-7)

    private fun moveWeek(by: Long) {
        weekStart.update { it + by }
        selectedDay.update { it + by }          // keep the same weekday selected
    }

    fun assignRecipe(day: Long, slot: MealSlot, recipeId: String) {
        viewModelScope.launch {
            message.value = when (repository.assignRecipe(day, slot, recipeId)) {
                is MealPlanResult.Success -> null
                MealPlanResult.DayInPast -> "You can't plan a day in the past"
                MealPlanResult.RecipeNotFound -> "That recipe was deleted"
                else -> "Couldn't plan the meal"
            }
        }
    }

    fun removeMeal(mealId: String) {
        viewModelScope.launch {
            if (repository.removeMeal(mealId) == MealPlanResult.MealNotFound) {
                message.value = "That meal was already removed"
            }
        }
    }

    fun onMessageShown() { message.value = null }

    /** Opens the recipe picker for [slot] of the selected day. */
    fun openPicker(slot: MealSlot) { pickerSlot.value = slot }

    fun closePicker() { pickerSlot.value = null }

    /** Puts the chosen recipe in the slot the picker was opened for, then closes the picker. */
    fun pickRecipe(recipeId: String) {
        val slot = pickerSlot.value ?: return
        pickerSlot.value = null
        assignRecipe(selectedDay.value, slot, recipeId)
    }

    /** Opens the Move dialog for a planned meal (#19). */
    fun openMove(entry: MealPlanEntry) { movingMeal.value = entry }

    fun closeMove() { movingMeal.value = null }

    /**
     * Moves the meal the dialog is open for to [slot] on [day], then closes the dialog. The
     * repository checks the day and that the slot is still empty; the planner then updates
     * from Room, and the message says where the meal went or why it did not move.
     */
    fun moveTo(day: Long, slot: MealSlot) {
        val entry = movingMeal.value ?: return
        movingMeal.value = null
        viewModelScope.launch {
            message.value = when (repository.moveMeal(entry.meal.id, day, slot)) {
                is MealPlanResult.Success -> "${entry.recipe.title} moved to ${dayLabel(day)}, ${slot.label}"
                MealPlanResult.SlotOccupied -> "That slot already has a meal"
                MealPlanResult.DayInPast -> "You can't plan a day in the past"
                MealPlanResult.MealNotFound -> "That meal was already removed"
                else -> "Couldn't move the meal"
            }
        }
    }

    fun today(): Long = localEpochDay(System.currentTimeMillis())

    fun weekStartOf(day: Long): Long = day - Math.floorMod(day + 3, 7L)

    fun currentWeekStart(): Long = weekStartOf(today())

}