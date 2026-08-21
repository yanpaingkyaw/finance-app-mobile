package com.ypk.financetracker.ui.budgets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ypk.financetracker.R
import com.ypk.financetracker.ui.common.UiEvent
import com.ypk.financetracker.ui.component.ConfirmDialog
import com.ypk.financetracker.ui.component.LoadingSkeleton
import com.ypk.financetracker.ui.component.MonthPicker
import com.ypk.financetracker.ui.component.MoneyText
import com.ypk.financetracker.ui.theme.FinanceTheme
import kotlinx.coroutines.flow.collectLatest

@Composable
fun BudgetsScreen(
    viewModel: BudgetsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        viewModel.events.collectLatest { event ->
            when (event) {
                is UiEvent.Snackbar -> snackbarHostState.showSnackbar(event.message.asString(context))
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MonthPicker(
                yearMonth = state.yearMonth,
                onPrevious = viewModel::previousMonth,
                onNext = viewModel::nextMonth,
            )
            if (state.isClosed) {
                AssistChip(
                    onClick = {},
                    enabled = false,
                    label = { Text(stringResource(R.string.budget_closed_badge)) },
                )
            }
        }

        SnackbarHost(hostState = snackbarHostState)

        if (state.isLoading) {
            LoadingSkeleton()
            return
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SummaryCard(
                label = stringResource(R.string.budget_current_planned),
                amount = state.currentPlannedMinor,
                modifier = Modifier.weight(1f),
            )
            SummaryCard(
                label = stringResource(R.string.budget_draft_planned),
                amount = state.draftPlannedMinor,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SummaryCard(
                label = stringResource(R.string.budget_carryover_pool),
                amount = state.carryoverPoolMinor,
                modifier = Modifier.weight(1f),
            )
            SummaryCard(
                label = stringResource(R.string.budget_pool_remaining),
                amount = state.poolRemainingMinor,
                modifier = Modifier.weight(1f),
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = viewModel::savePlan, enabled = state.hasUnsavedChanges) {
                Text(stringResource(R.string.budget_save_plan))
            }
            OutlinedButton(onClick = viewModel::requestClose) {
                Text(stringResource(R.string.budget_close_month))
            }
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.drafts, key = { it.categoryId }) { row ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = FinanceTheme.semantic.elevated),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(row.categoryName, style = MaterialTheme.typography.titleSmall)
                        OutlinedTextField(
                            value = row.plannedText,
                            onValueChange = { viewModel.updatePlanned(row.categoryId, it) },
                            label = { Text(stringResource(R.string.budget_planned)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text(stringResource(R.string.dashboard_spent))
                                MoneyText(amountMinor = row.spentMinor)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(stringResource(R.string.budget_remaining))
                                MoneyText(amountMinor = row.remainingMinor)
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.showCloseConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.budget_close_title),
            body = stringResource(R.string.budget_close_body),
            confirmLabel = stringResource(R.string.budget_close_month),
            onConfirm = viewModel::confirmClose,
            onDismiss = viewModel::cancelClose,
            destructive = false,
        )
    }

    if (state.showDiscardConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.budget_discard_title),
            body = stringResource(R.string.budget_discard_body),
            confirmLabel = stringResource(R.string.action_discard),
            onConfirm = viewModel::discardAndNavigate,
            onDismiss = viewModel::cancelDiscard,
        )
    }
}

@Composable
private fun SummaryCard(
    label: String,
    amount: Long,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = FinanceTheme.semantic.elevated),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            MoneyText(amountMinor = amount, style = MaterialTheme.typography.titleMedium)
        }
    }
}
