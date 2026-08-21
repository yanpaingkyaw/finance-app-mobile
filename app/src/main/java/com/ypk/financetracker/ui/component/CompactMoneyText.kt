package com.ypk.financetracker.ui.component

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import com.ypk.financetracker.domain.budget.MoneyFormat
import com.ypk.financetracker.ui.theme.FinanceTheme

@Composable
fun CompactMoneyText(
    amountMinor: Long,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = MaterialTheme.colorScheme.onSurface,
    negativeAsExpense: Boolean = true,
) {
    val resolved = if (negativeAsExpense && amountMinor < 0L) {
        FinanceTheme.semantic.expense
    } else {
        color
    }
    Text(
        text = MoneyFormat.formatCompactMoney(amountMinor),
        modifier = modifier,
        style = style.copy(fontFeatureSettings = "tnum"),
        color = resolved,
    )
}
