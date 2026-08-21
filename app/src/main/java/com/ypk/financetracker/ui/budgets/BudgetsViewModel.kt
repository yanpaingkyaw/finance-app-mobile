package com.ypk.financetracker.ui.budgets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ypk.financetracker.R
import com.ypk.financetracker.domain.error.Result
import com.ypk.financetracker.domain.model.BudgetMonthView
import com.ypk.financetracker.domain.model.Category
import com.ypk.financetracker.domain.model.CategoryType
import com.ypk.financetracker.domain.model.PlannedItem
import com.ypk.financetracker.domain.usecase.budget.CloseBudgetMonth
import com.ypk.financetracker.domain.usecase.budget.ObserveBudgetMonth
import com.ypk.financetracker.domain.usecase.budget.SaveBudgetPlan
import com.ypk.financetracker.domain.usecase.category.ObserveCategories
import com.ypk.financetracker.ui.common.UiEvent
import com.ypk.financetracker.ui.common.UiText
import com.ypk.financetracker.ui.common.toUiText
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.YearMonth
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BudgetDraftRow(
    val categoryId: String,
    val categoryName: String,
    val plannedText: String,
    val spentMinor: Long,
) {
    val plannedMinor: Long get() = plannedText.toLongOrNull() ?: 0L
    val remainingMinor: Long get() = plannedMinor - spentMinor
}

data class BudgetsUiState(
    val yearMonth: YearMonth = YearMonth.now(),
    val isLoading: Boolean = true,
    val isClosed: Boolean = false,
    val saved: BudgetMonthView? = null,
    val drafts: List<BudgetDraftRow> = emptyList(),
    val currentPlannedMinor: Long = 0L,
    val draftPlannedMinor: Long = 0L,
    val carryoverPoolMinor: Long = 0L,
    val poolRemainingMinor: Long = 0L,
    val hasUnsavedChanges: Boolean = false,
    val showCloseConfirm: Boolean = false,
    val showDiscardConfirm: Boolean = false,
    val pendingMonth: YearMonth? = null,
    val errorMessage: UiText? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class BudgetsViewModel @Inject constructor(
    private val observeBudgetMonth: ObserveBudgetMonth,
    private val observeCategories: ObserveCategories,
    private val saveBudgetPlan: SaveBudgetPlan,
    private val closeBudgetMonth: CloseBudgetMonth,
) : ViewModel() {

    private val yearMonth = MutableStateFlow(YearMonth.now())
    private val draftOverrides = MutableStateFlow<Map<String, String>>(emptyMap())
    private val showCloseConfirm = MutableStateFlow(false)
    private val showDiscardConfirm = MutableStateFlow(false)
    private val pendingMonth = MutableStateFlow<YearMonth?>(null)

    private val eventsChannel = Channel<UiEvent>(Channel.BUFFERED)
    val events = eventsChannel.receiveAsFlow()

    private data class DialogState(
        val close: Boolean,
        val discard: Boolean,
        val pending: YearMonth?,
    )

    val uiState: StateFlow<BudgetsUiState> = yearMonth
        .flatMapLatest { month ->
            combine(
                observeBudgetMonth(month),
                observeCategories(),
                draftOverrides,
                combine(showCloseConfirm, showDiscardConfirm, pendingMonth, ::DialogState),
            ) { budget, categories, overrides, dialogs ->
                val expenseCats = categories.filter { it.type == CategoryType.EXPENSE }
                val spentById = budget.items.associate { it.categoryId to it.spentMinor }
                val plannedById = budget.items.associate { it.categoryId to it.plannedMinor }
                val drafts = expenseCats.map { cat ->
                    val planned = overrides[cat.id]
                        ?: plannedById[cat.id]?.toString()
                        ?: "0"
                    BudgetDraftRow(
                        categoryId = cat.id,
                        categoryName = cat.name,
                        plannedText = planned,
                        spentMinor = spentById[cat.id] ?: 0L,
                    )
                }
                val draftTotal = drafts.sumOf { it.plannedMinor }
                val unsaved = drafts.any { row ->
                    row.plannedMinor != (plannedById[row.categoryId] ?: 0L)
                }
                BudgetsUiState(
                    yearMonth = month,
                    isLoading = false,
                    isClosed = budget.isClosed,
                    saved = budget,
                    drafts = drafts,
                    currentPlannedMinor = budget.summary.totalPlannedMinor,
                    draftPlannedMinor = draftTotal,
                    carryoverPoolMinor = budget.summary.carryoverPoolMinor,
                    poolRemainingMinor = budget.summary.carryoverRemainingMinor,
                    hasUnsavedChanges = unsaved,
                    showCloseConfirm = dialogs.close,
                    showDiscardConfirm = dialogs.discard,
                    pendingMonth = dialogs.pending,
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = BudgetsUiState(),
        )

    fun previousMonth() = requestMonthChange(yearMonth.value.minusMonths(1))
    fun nextMonth() = requestMonthChange(yearMonth.value.plusMonths(1))

    private fun requestMonthChange(target: YearMonth) {
        if (uiState.value.hasUnsavedChanges) {
            pendingMonth.value = target
            showDiscardConfirm.value = true
        } else {
            navigateTo(target)
        }
    }

    private fun navigateTo(target: YearMonth) {
        draftOverrides.value = emptyMap()
        yearMonth.value = target
    }

    fun updatePlanned(categoryId: String, text: String) {
        val filtered = text.filter { it.isDigit() }
        draftOverrides.update { it + (categoryId to filtered) }
    }

    fun savePlan() {
        val state = uiState.value
        viewModelScope.launch {
            val items = state.drafts.map {
                PlannedItem(categoryId = it.categoryId, plannedMinor = it.plannedMinor)
            }
            when (val result = saveBudgetPlan(state.yearMonth, items)) {
                is Result.Success -> {
                    draftOverrides.value = emptyMap()
                    eventsChannel.send(UiEvent.Snackbar(UiText.Resource(R.string.budget_saved)))
                }
                is Result.Failure -> {
                    eventsChannel.send(UiEvent.Snackbar(result.error.toUiText()))
                }
            }
        }
    }

    fun requestClose() {
        showCloseConfirm.value = true
    }

    fun cancelClose() {
        showCloseConfirm.value = false
    }

    fun confirmClose() {
        val month = yearMonth.value
        viewModelScope.launch {
            when (val result = closeBudgetMonth(month)) {
                is Result.Success -> {
                    showCloseConfirm.value = false
                    eventsChannel.send(
                        UiEvent.Snackbar(
                            UiText.Resource(
                                R.string.budget_closed_snackbar,
                                listOf(
                                    result.value.closedYearMonth.toString(),
                                    result.value.rolledPoolMinor.toString(),
                                    result.value.nextYearMonth.toString(),
                                ),
                            ),
                        ),
                    )
                }
                is Result.Failure -> {
                    eventsChannel.send(UiEvent.Snackbar(result.error.toUiText()))
                }
            }
        }
    }

    fun discardAndNavigate() {
        val target = pendingMonth.value
        showDiscardConfirm.value = false
        pendingMonth.value = null
        if (target != null) navigateTo(target)
    }

    fun cancelDiscard() {
        showDiscardConfirm.value = false
        pendingMonth.value = null
    }
}
