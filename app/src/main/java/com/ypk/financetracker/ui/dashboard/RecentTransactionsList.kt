package com.ypk.financetracker.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ypk.financetracker.R
import com.ypk.financetracker.domain.model.CategoryType
import com.ypk.financetracker.domain.model.Transaction
import com.ypk.financetracker.ui.component.CategoryAvatar
import com.ypk.financetracker.ui.component.CompactMoneyText
import com.ypk.financetracker.ui.component.EmptyState
import java.time.format.DateTimeFormatter

@Composable
fun RecentTransactionsList(
    transactions: List<Transaction>,
    modifier: Modifier = Modifier,
) {
    val dateFmt = DateTimeFormatter.ofPattern("MMM d")
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.dashboard_recent_transactions),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        if (transactions.isEmpty()) {
            EmptyState(message = stringResource(R.string.dashboard_transactions_empty))
        } else {
            transactions.forEach { txn ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CategoryAvatar(name = txn.categoryName)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = txn.categoryName,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            text = buildString {
                                append(txn.date.format(dateFmt))
                                if (!txn.note.isNullOrBlank()) {
                                    append(" · ")
                                    append(txn.note)
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    CompactMoneyText(
                        amountMinor = if (txn.type == CategoryType.EXPENSE) {
                            -txn.amountMinor
                        } else {
                            txn.amountMinor
                        },
                    )
                }
            }
        }
    }
}
