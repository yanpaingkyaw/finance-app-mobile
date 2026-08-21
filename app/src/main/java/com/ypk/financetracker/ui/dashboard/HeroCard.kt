package com.ypk.financetracker.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ypk.financetracker.R
import com.ypk.financetracker.ui.common.UiText
import com.ypk.financetracker.ui.component.BudgetHealth
import com.ypk.financetracker.ui.component.HealthChip
import com.ypk.financetracker.ui.component.MoneyText
import com.ypk.financetracker.ui.theme.FinanceTheme

@Composable
fun HeroCard(
    monthRemainingMinor: Long,
    health: BudgetHealth,
    healthMessage: UiText,
    progressPercent: Int,
    plannedMinor: Long,
    spentMinor: Long,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = FinanceTheme.semantic.elevated,
        ),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.dashboard_month_remaining),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    MoneyText(
                        amountMinor = monthRemainingMinor,
                        style = MaterialTheme.typography.displayMedium,
                    )
                }
                HealthChip(health = health)
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = healthMessage.asString(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(16.dp))
            LinearProgressIndicator(
                progress = { progressPercent / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp),
                color = FinanceTheme.semantic.accent,
                trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.dashboard_progress_used, progressPercent),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StatBlock(
                    label = stringResource(R.string.dashboard_planned),
                    amountMinor = plannedMinor,
                    modifier = Modifier.weight(1f),
                )
                StatBlock(
                    label = stringResource(R.string.dashboard_spent),
                    amountMinor = spentMinor,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun StatBlock(
    label: String,
    amountMinor: Long,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        MoneyText(amountMinor = amountMinor, style = MaterialTheme.typography.titleLarge)
    }
}
