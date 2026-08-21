package com.ypk.financetracker.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ypk.financetracker.R
import com.ypk.financetracker.domain.budget.MoneyFormat
import com.ypk.financetracker.ui.theme.FinanceTheme
import kotlin.math.max

data class ChartBarPair(
    val label: String,
    val plannedMinor: Long,
    val actualMinor: Long,
)

@Composable
fun BudgetVsActualChart(
    title: String,
    items: List<ChartBarPair>,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) {
        EmptyState(
            message = stringResource(R.string.reports_chart_empty),
            modifier = modifier,
        )
        return
    }

    val semantic = FinanceTheme.semantic
    val description = buildString {
        append(title)
        append(". ")
        items.forEach { item ->
            append(item.label)
            append(": budget ")
            append(MoneyFormat.formatCompactMoney(item.plannedMinor))
            append(", actual ")
            append(MoneyFormat.formatCompactMoney(item.actualMinor))
            append(". ")
        }
    }

    Column(modifier = modifier.semantics { contentDescription = description }) {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier.padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            LegendSwatch(color = semantic.accent, label = stringResource(R.string.chart_legend_budget))
            LegendSwatch(color = MaterialTheme.colorScheme.onSurfaceVariant, label = stringResource(R.string.chart_legend_actual))
            LegendSwatch(color = semantic.expense, label = stringResource(R.string.chart_legend_over_budget))
        }

        val maxValue = items.maxOf { max(it.plannedMinor, it.actualMinor) }.coerceAtLeast(1L)
        val groupWidth = 72.dp
        val chartWidth = groupWidth * items.size
        val scroll = rememberScrollState()

        Row(modifier = Modifier.horizontalScroll(scroll)) {
            Column(modifier = Modifier.width(chartWidth)) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                ) {
                    val slot = size.width / items.size
                    val barWidth = slot * 0.28f
                    val gap = barWidth * 0.3f
                    items.forEachIndexed { index, item ->
                        val xCenter = slot * index + slot / 2f
                        val plannedH = (item.plannedMinor.toFloat() / maxValue) * size.height * 0.9f
                        val actualH = (item.actualMinor.toFloat() / maxValue) * size.height * 0.9f
                        val overBudget = item.actualMinor > item.plannedMinor
                        drawRoundRect(
                            color = semantic.accent,
                            topLeft = Offset(xCenter - barWidth - gap / 2f, size.height - plannedH),
                            size = Size(barWidth, plannedH),
                            cornerRadius = CornerRadius(6f, 6f),
                        )
                        drawRoundRect(
                            color = if (overBudget) semantic.expense else Color.Gray.copy(alpha = 0.7f),
                            topLeft = Offset(xCenter + gap / 2f, size.height - actualH),
                            size = Size(barWidth, actualH),
                            cornerRadius = CornerRadius(6f, 6f),
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    items.forEach { item ->
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.width(groupWidth),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendSwatch(color: Color, label: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(modifier = Modifier.width(12.dp).height(12.dp)) {
            drawRoundRect(color = color, cornerRadius = CornerRadius(3f, 3f))
        }
        Text(text = label, style = MaterialTheme.typography.labelSmall)
    }
}
