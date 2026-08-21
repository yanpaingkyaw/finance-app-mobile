package com.ypk.financetracker.ui.reports

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ypk.financetracker.R
import com.ypk.financetracker.domain.util.toYearMonthString
import com.ypk.financetracker.ui.component.BudgetVsActualChart
import com.ypk.financetracker.ui.component.ErrorCard
import com.ypk.financetracker.ui.component.LoadingSkeleton
import com.ypk.financetracker.ui.component.MonthPicker
import com.ypk.financetracker.ui.component.MoneyText
import com.ypk.financetracker.ui.theme.FinanceTheme

@Composable
fun ReportsScreen(
    viewModel: ReportsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.reports_from), style = MaterialTheme.typography.labelLarge)
        MonthPicker(
            yearMonth = state.from,
            onPrevious = viewModel::previousFrom,
            onNext = viewModel::nextFrom,
        )
        Text(stringResource(R.string.reports_to), style = MaterialTheme.typography.labelLarge)
        MonthPicker(
            yearMonth = state.to,
            onPrevious = viewModel::previousTo,
            onNext = viewModel::nextTo,
        )
        Button(
            onClick = viewModel::runReport,
            enabled = !state.isRunning,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.reports_run))
        }

        if (state.isRunning) {
            LoadingSkeleton()
        }

        state.errorMessage?.let { err ->
            ErrorCard(message = err.asString(), onRetry = viewModel::runReport)
        }

        if (state.hasRun && state.report != null) {
            BudgetVsActualChart(
                title = stringResource(R.string.reports_chart_by_month),
                items = state.monthChart,
            )
            BudgetVsActualChart(
                title = stringResource(R.string.reports_chart_by_category),
                items = state.categoryChart,
            )

            Text(stringResource(R.string.reports_monthly_table), style = MaterialTheme.typography.titleMedium)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                Column {
                    TableHeader()
                    state.report!!.months.forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Cell(row.yearMonth.toYearMonthString())
                            MoneyCell(row.incomeMinor)
                            MoneyCell(row.expenseMinor)
                            MoneyCell(row.netMinor)
                            MoneyCell(row.totalPlannedMinor)
                            MoneyCell(row.totalSpentMinor)
                            MoneyCell(
                                row.effectiveDeficitMinor,
                                emphasize = row.effectiveDeficitMinor > 0L,
                            )
                        }
                    }
                }
            }

            Text(stringResource(R.string.reports_category_table), style = MaterialTheme.typography.titleMedium)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Cell(stringResource(R.string.field_category))
                        Cell(stringResource(R.string.budget_planned))
                        Cell(stringResource(R.string.dashboard_spent))
                        Cell(stringResource(R.string.reports_variance))
                    }
                    state.report!!.categoryTotals.forEach { row ->
                        val variance = row.plannedMinor - row.spentMinor
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Cell(row.categoryName)
                            MoneyCell(row.plannedMinor)
                            MoneyCell(row.spentMinor)
                            MoneyCell(variance, emphasize = variance < 0L)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TableHeader() {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Cell(stringResource(R.string.reports_month))
        Cell(stringResource(R.string.type_income))
        Cell(stringResource(R.string.type_expense))
        Cell(stringResource(R.string.reports_net))
        Cell(stringResource(R.string.budget_planned))
        Cell(stringResource(R.string.dashboard_spent))
        Cell(stringResource(R.string.reports_deficit))
    }
}

@Composable
private fun Cell(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.padding(vertical = 4.dp),
    )
}

@Composable
private fun MoneyCell(amount: Long, emphasize: Boolean = false) {
    MoneyText(
        amountMinor = amount,
        style = MaterialTheme.typography.bodySmall,
        color = if (emphasize) FinanceTheme.semantic.expense else MaterialTheme.colorScheme.onSurface,
        emphasizeNegative = emphasize,
    )
}
