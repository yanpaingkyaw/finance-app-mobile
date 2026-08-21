package com.ypk.financetracker.ui.categories

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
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
import com.ypk.financetracker.R
import com.ypk.financetracker.domain.model.Category
import com.ypk.financetracker.domain.model.CategoryType
import com.ypk.financetracker.ui.common.UiEvent
import com.ypk.financetracker.ui.component.CategoryAvatar
import com.ypk.financetracker.ui.component.ConfirmDialog
import com.ypk.financetracker.ui.component.LoadingSkeleton
import kotlinx.coroutines.flow.collectLatest

@Composable
fun CategoriesScreen(
    viewModel: CategoriesViewModel = hiltViewModel(),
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

    Column(modifier = Modifier.fillMaxSize()) {
        SnackbarHost(hostState = snackbarHostState)
        TextButton(
            onClick = viewModel::openAdd,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text(stringResource(R.string.action_add_category))
        }

        if (state.isLoading) {
            LoadingSkeleton()
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                item {
                    Text(
                        text = stringResource(R.string.type_expense),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
                items(state.expense, key = { it.id }) { category ->
                    CategoryRow(
                        category = category,
                        onClick = { viewModel.openEdit(category) },
                        onDelete = { viewModel.requestDelete(category) },
                    )
                }
                item {
                    Text(
                        text = stringResource(R.string.type_income),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
                    )
                }
                items(state.income, key = { it.id }) { category ->
                    CategoryRow(
                        category = category,
                        onClick = { viewModel.openEdit(category) },
                        onDelete = { viewModel.requestDelete(category) },
                    )
                }
            }
        }
    }

    if (state.showAdd || state.editing != null) {
        CategoryEditSheet(
            category = state.editing,
            onDismiss = viewModel::closeSheet,
            onSave = { name, type -> viewModel.save(name, type, state.editing?.id) },
        )
    }

    state.deleteCandidate?.let {
        ConfirmDialog(
            title = stringResource(R.string.category_delete_title),
            body = stringResource(R.string.category_delete_body),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = viewModel::confirmDelete,
            onDismiss = viewModel::cancelDelete,
        )
    }

    if (state.categoryInUse) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.category_in_use_title)) },
            text = { Text(stringResource(R.string.error_category_in_use)) },
            confirmButton = {
                TextButton(onClick = viewModel::dismissInUse) {
                    Text(stringResource(R.string.action_ok))
                }
            },
        )
    }
}

@Composable
private fun CategoryRow(
    category: Category,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CategoryAvatar(name = category.name)
        Column(modifier = Modifier.weight(1f)) {
            Text(category.name, style = MaterialTheme.typography.bodyLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(
                    onClick = {},
                    enabled = false,
                    label = {
                        Text(
                            stringResource(
                                if (category.type == CategoryType.EXPENSE) {
                                    R.string.type_expense
                                } else {
                                    R.string.type_income
                                },
                            ),
                        )
                    },
                )
                AssistChip(
                    onClick = {},
                    enabled = false,
                    label = {
                        Text(
                            stringResource(
                                if (category.isSeed) R.string.badge_seed else R.string.badge_custom,
                            ),
                        )
                    },
                )
            }
        }
        IconButton(onClick = onDelete) {
            Icon(
                Icons.Outlined.Delete,
                contentDescription = stringResource(R.string.action_delete),
            )
        }
    }
}
