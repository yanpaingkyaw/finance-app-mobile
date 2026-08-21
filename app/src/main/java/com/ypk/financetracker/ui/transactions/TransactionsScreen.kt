package com.ypk.financetracker.ui.transactions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.ypk.financetracker.R
import com.ypk.financetracker.domain.model.CategoryType
import com.ypk.financetracker.ui.common.UiEvent
import com.ypk.financetracker.ui.component.CategoryAvatar
import com.ypk.financetracker.ui.component.ConfirmDialog
import com.ypk.financetracker.ui.component.EmptyState
import com.ypk.financetracker.ui.component.MonthPicker
import com.ypk.financetracker.ui.component.MoneyText
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.collectLatest

@Composable
fun TransactionsScreen(
    viewModel: TransactionsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pagingItems = viewModel.pagedTransactions.collectAsLazyPagingItems()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val dateFmt = remember { DateTimeFormatter.ofPattern("MMM d, yyyy") }

    LaunchedEffect(Unit) {
        viewModel.events.collectLatest { event ->
            when (event) {
                is UiEvent.Snackbar -> snackbarHostState.showSnackbar(event.message.asString(context))
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val month = state.yearMonth
            if (month != null) {
                MonthPicker(
                    yearMonth = month,
                    onPrevious = viewModel::previousMonth,
                    onNext = viewModel::nextMonth,
                )
            } else {
                Text(
                    text = stringResource(R.string.txn_all_months),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(16.dp),
                )
            }
            TextButton(
                onClick = {
                    if (state.yearMonth == null) {
                        viewModel.setMonth(java.time.YearMonth.now())
                    } else {
                        viewModel.clearMonthFilter()
                    }
                },
            ) {
                Text(
                    if (state.yearMonth == null) {
                        stringResource(R.string.txn_filter_month)
                    } else {
                        stringResource(R.string.txn_clear_filter)
                    },
                )
            }
        }

        SnackbarHost(hostState = snackbarHostState)

        if (pagingItems.itemCount == 0 && pagingItems.loadState.refresh is androidx.paging.LoadState.NotLoading) {
            EmptyState(message = stringResource(R.string.dashboard_transactions_empty))
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(
                    count = pagingItems.itemCount,
                    key = pagingItems.itemKey { it.id },
                ) { index ->
                    val txn = pagingItems[index] ?: return@items
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.openEdit(txn.id) }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CategoryAvatar(name = txn.categoryName)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(txn.categoryName, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = buildString {
                                    append(txn.date.format(dateFmt))
                                    append(" · ")
                                    append(
                                        if (txn.type == CategoryType.EXPENSE) {
                                            context.getString(R.string.type_expense)
                                        } else {
                                            context.getString(R.string.type_income)
                                        },
                                    )
                                    if (!txn.note.isNullOrBlank()) {
                                        append(" · ")
                                        append(txn.note)
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                            )
                        }
                        MoneyText(
                            amountMinor = txn.amountMinor,
                            type = txn.type,
                        )
                        IconButton(onClick = { viewModel.requestDelete(txn.id) }) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = stringResource(R.string.action_delete),
                            )
                        }
                    }
                }
            }
        }
    }

    state.editingId?.let { id ->
        TransactionEditSheet(
            transactionId = id,
            onDismiss = viewModel::closeEdit,
            viewModel = viewModel,
        )
    }

    state.deleteCandidateId?.let {
        ConfirmDialog(
            title = stringResource(R.string.txn_delete_title),
            body = stringResource(R.string.txn_delete_body),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = viewModel::confirmDelete,
            onDismiss = viewModel::cancelDelete,
        )
    }
}
