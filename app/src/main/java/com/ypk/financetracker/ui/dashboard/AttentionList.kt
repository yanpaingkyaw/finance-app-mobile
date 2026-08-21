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
import com.ypk.financetracker.ui.component.CategoryAvatar
import com.ypk.financetracker.ui.component.CompactMoneyText
import com.ypk.financetracker.ui.component.EmptyState

@Composable
fun AttentionList(
    items: List<AttentionItem>,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.dashboard_needs_attention),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        if (items.isEmpty()) {
            EmptyState(message = stringResource(R.string.dashboard_attention_empty))
        } else {
            items.forEach { attention ->
                val item = attention.item
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CategoryAvatar(name = item.categoryName)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.categoryName,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            text = stringResource(
                                R.string.dashboard_usage_percent,
                                attention.usagePercent,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    CompactMoneyText(amountMinor = item.remainingMinor)
                }
            }
        }
    }
}
