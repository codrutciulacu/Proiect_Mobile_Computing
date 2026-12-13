package com.university.proiect.mobile.computing.ui.screens.home

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DinnerDining
import androidx.compose.material.icons.filled.FreeBreakfast
import androidx.compose.material.icons.filled.LunchDining
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.university.proiect.mobile.computing.data.repository.MealPlanRepository
import com.university.proiect.mobile.computing.data.repository.RecipeRepository
import com.university.proiect.mobile.computing.data.repository.localEpochDay
import com.university.proiect.mobile.computing.model.MealPlanEntry
import com.university.proiect.mobile.computing.model.MealSlot
import com.university.proiect.mobile.computing.model.Recipe
import com.university.proiect.mobile.computing.ui.stateInUi
import dagger.hilt.android.lifecycle.HiltViewModel
import jakarta.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine

data class HomeUiState(
    val isLoading: Boolean = false,
    val todayMeal: List<MealPlanEntry> = emptyList(),
    val favoriteRecipes: List<Recipe> = emptyList()
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val mealPlanRepository: MealPlanRepository,
    private val favoriteRepository: RecipeRepository
) : ViewModel() {

    val uiState = combine(
        mealPlanRepository.observeDay(today()),
        favoriteRepository.observeFavorites()
    ) { mealPlan, favorites ->
        HomeUiState(
            false,
            mealPlan,
            favorites
        )
    }.stateInUi(viewModelScope, HomeUiState())

    fun today(): Long = localEpochDay(System.currentTimeMillis())

    fun getMealIcon(mealSlot: MealSlot) = when(mealSlot) {
        MealSlot.BREAKFAST -> Icons.Default.FreeBreakfast
        MealSlot.LUNCH -> Icons.Default.LunchDining
        MealSlot.DINNER -> Icons.Default.DinnerDining
    }

}