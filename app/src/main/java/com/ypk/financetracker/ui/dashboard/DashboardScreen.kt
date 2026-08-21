package com.ypk.financetracker.ui.dashboard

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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.core.layout.WindowWidthSizeClass
import com.ypk.financetracker.R
import com.ypk.financetracker.domain.model.BudgetMonthView
import com.ypk.financetracker.domain.model.CategoryType
import com.ypk.financetracker.ui.component.LoadingSkeleton
import com.ypk.financetracker.ui.component.MonthPicker
import com.ypk.financetracker.ui.component.MoneyText

@Composable
fun DashboardScreen(
    onEditBudget: () -> Unit,
    onAddTransaction: () -> Unit,
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val widthClass = currentWindowAdaptiveInfo().windowSizeClass.windowWidthSizeClass
    val expanded = widthClass != WindowWidthSizeClass.COMPACT

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        MonthPicker(
            yearMonth = state.yearMonth,
            onPrevious = viewModel::previousMonth,
            onNext = viewModel::nextMonth,
        )

        if (state.isLoading) {
            LoadingSkeleton(lines = 6)
            return
        }

        val budget = state.budget
        HeroCard(
            monthRemainingMinor = state.monthRemainingMinor,
            health = state.health,
            healthMessage = state.healthMessage,
            progressPercent = state.progressPercent,
            plannedMinor = budget?.summary?.totalPlannedMinor ?: 0L,
            spentMinor = budget?.summary?.totalSpentMinor ?: 0L,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Button(
                onClick = onAddTransaction,
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.action_add_transaction))
            }
            OutlinedButton(
                onClick = onEditBudget,
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.action_edit_budget))
            }
        }

        AttentionList(items = state.attentionItems)
        RecentTransactionsList(transactions = state.recentTransactions)

        if (expanded && budget != null) {
            DashboardExpanded(budget = budget)
        }
    }
}

@Composable
fun DashboardExpanded(budget: BudgetMonthView) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(R.string.dashboard_expanded_title),
            style = MaterialTheme.typography.titleMedium,
        )
        budget.items.forEach { item ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(text = item.categoryName, modifier = Modifier.weight(1f))
                MoneyText(amountMinor = item.plannedMinor)
                MoneyText(amountMinor = item.spentMinor)
                MoneyText(amountMinor = item.remainingMinor)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column {
                Text(stringResource(R.string.budget_carryover_pool))
                MoneyText(amountMinor = budget.summary.carryoverPoolMinor)
            }
            Column {
                Text(stringResource(R.string.budget_pool_remaining))
                MoneyText(amountMinor = budget.summary.carryoverRemainingMinor)
            }
            Column {
                Text(stringResource(R.string.reports_deficit))
                MoneyText(
                    amountMinor = budget.summary.effectiveDeficitMinor,
                    type = if (budget.summary.effectiveDeficitMinor > 0) {
                        CategoryType.EXPENSE
                    } else {
                        null
                    },
                )
            }
        }
    }
}
