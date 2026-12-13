package com.university.proiect.mobile.computing.ui.screens.shoppinglist

import com.university.proiect.mobile.computing.data.repository.ShoppingListRepository
import com.university.proiect.mobile.computing.model.Quantity
import com.university.proiect.mobile.computing.model.ShoppingListItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class ShoppingListViewModelTest {

    private val monday = 20_794L // Monday 2026-12-07
    private val thursday = monday + 3

    /** Fake list per week start; a MutableStateFlow so a test can change it like Room would. */
    private class FakeRepository : ShoppingListRepository {
        val weeks = MutableStateFlow<Map<Long, List<ShoppingListItem>>>(emptyMap())
        val checks = mutableListOf<Triple<Long, String, Boolean>>()
        val cleared = mutableListOf<Long>()

        override fun observeShoppingList(startDay: Long, endDay: Long): Flow<List<ShoppingListItem>> =
            weeks.map { it[startDay].orEmpty() }

        override suspend fun setChecked(startDay: Long, endDay: Long, item: ShoppingListItem, checked: Boolean) {
            checks += Triple(startDay, item.key, checked)
        }

        override suspend fun clearChecked(startDay: Long, endDay: Long) {
            cleared += startDay
        }
    }

    private fun item(key: String, checked: Boolean = false) =
        ShoppingListItem(key, key, listOf(Quantity(1.0, "g")), false, setOf("r1"), isChecked = checked)

    private val repository = FakeRepository()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun weekStartIsTheMondayOfTheDay() {
        assertEquals(monday, ShoppingListViewModel.weekStartOf(monday))
        assertEquals(monday, ShoppingListViewModel.weekStartOf(thursday))
        assertEquals(monday, ShoppingListViewModel.weekStartOf(monday + 6)) // Sunday
        assertEquals(monday + 7, ShoppingListViewModel.weekStartOf(monday + 7))
        assertEquals(-3L, ShoppingListViewModel.weekStartOf(0)) // 1970-01-01 was a Thursday
    }

    @Test
    fun startsAtTheCurrentWeekWithItsItems() = runTest {
        repository.weeks.value = mapOf(monday to listOf(item("spaghetti")))
        val viewModel = ShoppingListViewModel(repository, today = { thursday })
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        val state = viewModel.uiState.value
        assertEquals(monday, state.weekStart)
        assertEquals(monday + 6, state.weekEnd)
        assertFalse(state.isLoading)
        assertEquals(listOf("spaghetti"), state.items.map { it.key })
    }

    @Test
    fun nextAndPreviousWeekShowThatWeeksList() = runTest {
        repository.weeks.value = mapOf(
            monday to listOf(item("spaghetti")),
            monday + 7 to listOf(item("rice")),
            monday - 7 to emptyList()
        )
        val viewModel = ShoppingListViewModel(repository, today = { monday })
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        viewModel.nextWeek()
        assertEquals(monday + 7, viewModel.uiState.value.weekStart)
        assertEquals(listOf("rice"), viewModel.uiState.value.items.map { it.key })

        viewModel.previousWeek()
        viewModel.previousWeek()
        assertEquals(monday - 7, viewModel.uiState.value.weekStart)
        assertTrue(viewModel.uiState.value.items.isEmpty())
    }

    @Test
    fun listUpdatesWhenThePlanChanges() = runTest {
        val viewModel = ShoppingListViewModel(repository, today = { monday })
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        assertTrue(viewModel.uiState.value.items.isEmpty())

        // A meal planned on another screen: Room emits a new list.
        repository.weeks.value = mapOf(monday to listOf(item("spaghetti"), item("garlic")))

        assertEquals(2, viewModel.uiState.value.items.size)
    }

    @Test
    fun checkingAnItemSavesItForTheWeekOnScreen() = runTest {
        val rice = item("rice")
        repository.weeks.value = mapOf(monday + 7 to listOf(rice))
        val viewModel = ShoppingListViewModel(repository, today = { monday })
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        viewModel.nextWeek()

        viewModel.setChecked(rice, true)
        viewModel.setChecked(rice, false)

        assertEquals(listOf(Triple(monday + 7, "rice", true), Triple(monday + 7, "rice", false)), repository.checks)
    }

    @Test
    fun clearCheckedClearsOnlyTheWeekOnScreen() = runTest {
        repository.weeks.value = mapOf(monday to listOf(item("spaghetti", checked = true), item("garlic")))
        val viewModel = ShoppingListViewModel(repository, today = { monday })
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        assertEquals(1, viewModel.uiState.value.checkedCount)

        viewModel.clearChecked()

        assertEquals(listOf(monday), repository.cleared)
    }

    @Test
    fun weekRangeAndAmountTexts() {
        assertEquals("7 Dec – 13 Dec", formatWeekRange(monday, Locale.UK))
        assertEquals("28 Dec – 3 Jan", formatWeekRange(monday + 21, Locale.UK))

        val butter = ShoppingListItem(
            "butter", "Butter", listOf(Quantity(3.0, "tbsp"), Quantity(50.0, "g")), true, setOf("a", "b")
        )
        assertEquals("3 tbsp + 50 g + some · 2 recipes", amountText(butter))
        assertEquals("some · 1 recipe", amountText(ShoppingListItem("p", "Parsley", emptyList(), true, setOf("a"))))
    }
}
