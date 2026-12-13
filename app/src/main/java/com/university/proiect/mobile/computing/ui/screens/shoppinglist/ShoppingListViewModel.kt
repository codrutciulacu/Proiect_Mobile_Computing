package com.university.proiect.mobile.computing.ui.screens.shoppinglist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.university.proiect.mobile.computing.data.repository.ShoppingListRepository
import com.university.proiect.mobile.computing.data.repository.localEpochDay
import com.university.proiect.mobile.computing.model.ShoppingListItem
import com.university.proiect.mobile.computing.ui.stateInUi
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** What the shopping-list screen shows for one week. */
data class ShoppingListUiState(
    /** Monday of the week, as an epoch day. */
    val weekStart: Long,
    val items: List<ShoppingListItem> = emptyList(),
    /** True until the first list of this week arrives from Room. */
    val isLoading: Boolean = true
) {
    val weekEnd: Long get() = weekStart + 6
    val checkedCount: Int get() = items.count { it.isChecked }
}

/**
 * Shopping list of one week (#20): the merged ingredients of the meals planned Monday to Sunday,
 * read from Room through [ShoppingListRepository], so it works offline and updates by itself
 * when a meal is planned, moved or removed, or a planned recipe is edited.
 *
 * Starts at the current week; [previousWeek] and [nextWeek] move one week at a time.
 * Items can be checked off while shopping (#60); the checks are stored on the device.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ShoppingListViewModel(
    private val repository: ShoppingListRepository,
    today: () -> Long
) : ViewModel() {

    @Inject
    constructor(repository: ShoppingListRepository) :
        this(repository, { localEpochDay(System.currentTimeMillis()) })

    private val weekStart = MutableStateFlow(weekStartOf(today()))

    val uiState: StateFlow<ShoppingListUiState> = weekStart
        .flatMapLatest { start ->
            repository.observeWeek(start).map { items -> ShoppingListUiState(start, items, isLoading = false) }
        }
        .stateInUi(viewModelScope, ShoppingListUiState(weekStart.value))

    fun previousWeek() {
        weekStart.value -= 7
    }

    fun nextWeek() {
        weekStart.value += 7
    }

    /**
     * Checks or unchecks [item] (#60). Saved in Room for the week the list on screen belongs to,
     * so it survives a restart and the list updates by itself.
     */
    fun setChecked(item: ShoppingListItem, checked: Boolean) {
        val shown = uiState.value
        viewModelScope.launch { repository.setChecked(shown.weekStart, shown.weekEnd, item, checked) }
    }

    /** Unchecks every item of the week on screen (#60). */
    fun clearChecked() {
        val shown = uiState.value
        viewModelScope.launch { repository.clearChecked(shown.weekStart, shown.weekEnd) }
    }

    companion object {
        /**
         * Monday of the week that contains [day]. Epoch day 0 (1 January 1970) was a Thursday,
         * so Monday is 3 days before it.
         */
        fun weekStartOf(day: Long): Long = day - Math.floorMod(day + 3, 7L)
    }
}
