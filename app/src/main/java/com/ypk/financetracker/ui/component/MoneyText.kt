package com.ypk.financetracker.ui.component

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import com.ypk.financetracker.domain.budget.MoneyFormat
import com.ypk.financetracker.domain.model.CategoryType
import com.ypk.financetracker.ui.theme.FinanceTheme

@Composable
fun MoneyText(
    amountMinor: Long,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    color: Color = MaterialTheme.colorScheme.onSurface,
    type: CategoryType? = null,
    emphasizeNegative: Boolean = true,
) {
    val semantic = FinanceTheme.semantic
    val resolved = when {
        type == CategoryType.EXPENSE -> semantic.expense
        type == CategoryType.INCOME -> semantic.income
        emphasizeNegative && amountMinor < 0L -> semantic.expense
        else -> color
    }
    Text(
        text = MoneyFormat.formatMoney(amountMinor),
        modifier = modifier,
        style = style.copy(
            fontFeatureSettings = "tnum",
            fontWeight = FontWeight.Medium,
        ),
        color = resolved,
    )
}
