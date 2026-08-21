package com.ypk.financetracker.ui.component

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ypk.financetracker.R
import com.ypk.financetracker.ui.theme.FinanceTheme

enum class BudgetHealth {
    Action,
    Watch,
    Good,
}

@Composable
fun HealthChip(
    health: BudgetHealth,
    modifier: Modifier = Modifier,
) {
    val semantic = FinanceTheme.semantic
    val (labelRes, color) = when (health) {
        BudgetHealth.Action -> R.string.health_action to semantic.action
        BudgetHealth.Watch -> R.string.health_watch to semantic.warning
        BudgetHealth.Good -> R.string.health_good to semantic.income
    }
    AssistChip(
        onClick = {},
        enabled = false,
        modifier = modifier.padding(0.dp),
        label = { Text(stringResource(labelRes)) },
        colors = AssistChipDefaults.assistChipColors(
            disabledContainerColor = color.copy(alpha = 0.2f),
            disabledLabelColor = color,
        ),
    )
}
