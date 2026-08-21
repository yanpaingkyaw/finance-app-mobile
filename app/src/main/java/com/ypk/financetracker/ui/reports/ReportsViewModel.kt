package com.ypk.financetracker.ui.reports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ypk.financetracker.R
import com.ypk.financetracker.domain.error.Result
import com.ypk.financetracker.domain.model.MonthlyReport
import com.ypk.financetracker.domain.usecase.report.GenerateMonthlyReport
import com.ypk.financetracker.domain.util.toYearMonthString
import com.ypk.financetracker.ui.common.UiEvent
import com.ypk.financetracker.ui.common.UiText
import com.ypk.financetracker.ui.common.toUiText
import com.ypk.financetracker.ui.component.ChartBarPair
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.YearMonth
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReportsUiState(
    val from: YearMonth = YearMonth.now().minusMonths(2),
    val to: YearMonth = YearMonth.now(),
    val isRunning: Boolean = false,
    val report: MonthlyReport? = null,
    val monthChart: List<ChartBarPair> = emptyList(),
    val categoryChart: List<ChartBarPair> = emptyList(),
    val hasRun: Boolean = false,
    val errorMessage: UiText? = null,
)

@HiltViewModel
class ReportsViewModel @Inject constructor(
    private val generateMonthlyReport: GenerateMonthlyReport,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReportsUiState())
    val uiState: StateFlow<ReportsUiState> = _uiState.asStateFlow()

    private val eventsChannel = Channel<UiEvent>(Channel.BUFFERED)
    val events = eventsChannel.receiveAsFlow()

    fun previousFrom() = _uiState.update { it.copy(from = it.from.minusMonths(1), hasRun = false, report = null) }
    fun nextFrom() = _uiState.update { it.copy(from = it.from.plusMonths(1), hasRun = false, report = null) }
    fun previousTo() = _uiState.update { it.copy(to = it.to.minusMonths(1), hasRun = false, report = null) }
    fun nextTo() = _uiState.update { it.copy(to = it.to.plusMonths(1), hasRun = false, report = null) }

    fun runReport() {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isRunning = true, errorMessage = null) }
            when (val result = generateMonthlyReport(state.from, state.to)) {
                is Result.Success -> {
                    val report = result.value
                    _uiState.update {
                        it.copy(
                            isRunning = false,
                            hasRun = true,
                            report = report,
                            monthChart = report.months.map { row ->
                                ChartBarPair(
                                    label = row.yearMonth.toYearMonthString(),
                                    plannedMinor = row.totalPlannedMinor,
                                    actualMinor = row.totalSpentMinor,
                                )
                            },
                            categoryChart = report.categoryTotals.map { row ->
                                ChartBarPair(
                                    label = row.categoryName,
                                    plannedMinor = row.plannedMinor,
                                    actualMinor = row.spentMinor,
                                )
                            },
                        )
                    }
                }
                is Result.Failure -> {
                    _uiState.update {
                        it.copy(
                            isRunning = false,
                            errorMessage = result.error.toUiText(),
                        )
                    }
                    eventsChannel.send(UiEvent.Snackbar(result.error.toUiText()))
                }
            }
        }
    }
}
