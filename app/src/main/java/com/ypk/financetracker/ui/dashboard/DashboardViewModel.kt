package com.ypk.financetracker.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ypk.financetracker.R
import com.ypk.financetracker.domain.model.BudgetItemView
import com.ypk.financetracker.domain.model.BudgetMonthView
import com.ypk.financetracker.domain.model.Transaction
import com.ypk.financetracker.domain.usecase.budget.ObserveBudgetMonth
import com.ypk.financetracker.domain.usecase.transaction.ObserveTransactions
import com.ypk.financetracker.ui.common.UiEvent
import com.ypk.financetracker.ui.common.UiText
import com.ypk.financetracker.ui.component.BudgetHealth
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.YearMonth
import javax.inject.Inject
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn

data class DashboardUiState(
    val yearMonth: YearMonth = YearMonth.now(),
    val isLoading: Boolean = true,
    val budget: BudgetMonthView? = null,
    val monthRemainingMinor: Long = 0L,
    val health: BudgetHealth = BudgetHealth.Good,
    val healthMessage: UiText = UiText.Resource(R.string.health_message_good),
    val progressPercent: Int = 0,
    val attentionItems: List<AttentionItem> = emptyList(),
    val recentTransactions: List<Transaction> = emptyList(),
    val errorMessage: UiText? = null,
)

data class AttentionItem(
    val item: BudgetItemView,
    val usagePercent: Int,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val observeBudgetMonth: ObserveBudgetMonth,
    private val observeTransactions: ObserveTransactions,
) : ViewModel() {

    private val yearMonth = MutableStateFlow(YearMonth.now())
    private val eventsChannel = Channel<UiEvent>(Channel.BUFFERED)
    val events = eventsChannel.receiveAsFlow()

    val uiState: StateFlow<DashboardUiState> = yearMonth
        .flatMapLatest { month ->
            combine(
                observeBudgetMonth(month),
                observeTransactions(month),
            ) { budget, transactions ->
                val summary = budget.summary
                val remaining = summary.totalRawRemainingMinor + summary.carryoverRemainingMinor
                val health = when {
                    summary.effectiveDeficitMinor > 0L -> BudgetHealth.Action
                    summary.totalOverspentMinor > 0L -> BudgetHealth.Watch
                    else -> BudgetHealth.Good
                }
                val healthMessage = when (health) {
                    BudgetHealth.Action -> UiText.Resource(R.string.health_message_action)
                    BudgetHealth.Watch -> UiText.Resource(R.string.health_message_watch)
                    BudgetHealth.Good -> UiText.Resource(R.string.health_message_good)
                }
                val progress = if (summary.totalPlannedMinor <= 0L) {
                    0
                } else {
                    min(
                        100,
                        ((summary.totalSpentMinor.toDouble() / summary.totalPlannedMinor) * 100.0)
                            .roundToInt(),
                    )
                }
                DashboardUiState(
                    yearMonth = month,
                    isLoading = false,
                    budget = budget,
                    monthRemainingMinor = remaining,
                    health = health,
                    healthMessage = healthMessage,
                    progressPercent = progress,
                    attentionItems = buildAttention(budget.items),
                    recentTransactions = transactions.take(3),
                    errorMessage = null,
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = DashboardUiState(),
        )

    fun previousMonth() {
        yearMonth.value = yearMonth.value.minusMonths(1)
    }

    fun nextMonth() {
        yearMonth.value = yearMonth.value.plusMonths(1)
    }

    companion object {
        fun buildAttention(items: List<BudgetItemView>): List<AttentionItem> {
            return items
                .filter { it.plannedMinor > 0L || it.spentMinor > 0L }
                .sortedWith(
                    compareByDescending<BudgetItemView> { it.remainingMinor < 0L }
                        .thenByDescending { item ->
                            if (item.plannedMinor == 0L) {
                                999.0
                            } else {
                                item.spentMinor.toDouble() / item.plannedMinor.toDouble()
                            }
                        },
                )
                .take(3)
                .map { item ->
                    val percent = when {
                        item.plannedMinor <= 0L -> if (item.spentMinor > 0L) 999 else 0
                        else -> min(
                            999,
                            ((item.spentMinor.toDouble() / item.plannedMinor) * 100.0).roundToInt(),
                        )
                    }
                    AttentionItem(item = item, usagePercent = percent)
                }
        }
    }
}
