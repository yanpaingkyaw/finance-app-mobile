package com.ypk.financetracker.domain.budget

import kotlin.math.abs

/**
 * Pure money display helpers for FR-M-3 and FR-D-7.
 * No Android or locale services — deterministic for unit tests.
 */
object MoneyFormat {

    /**
     * FR-M-3 — grouped thousands, no decimals, `MMK` marker.
     * Examples: `65,000 MMK`, `-12,500 MMK`.
     */
    fun formatMoney(amountMinor: Long): String {
        val negative = amountMinor < 0L
        val grouped = groupThousands(abs(amountMinor))
        return if (negative) "-$grouped MMK" else "$grouped MMK"
    }

    /**
     * FR-D-7 — compact axis / dashboard abbreviations.
     * `≥ 1,000,000` → one-decimal `M` (e.g. `1.2M`);
     * `≥ 1,000` → rounded `k` (e.g. `65k`);
     * otherwise the raw integer.
     */
    fun formatCompactMoney(amountMinor: Long): String {
        val negative = amountMinor < 0L
        val value = abs(amountMinor)
        val body = when {
            value >= 1_000_000L -> {
                // Round to nearest 0.1 million without floating point.
                val tenths = (value + 50_000L) / 100_000L
                val whole = tenths / 10L
                val frac = tenths % 10L
                "$whole.${frac}M"
            }
            value >= 1_000L -> {
                val k = (value + 500L) / 1_000L
                "${k}k"
            }
            else -> value.toString()
        }
        return if (negative) "-$body" else body
    }

    private fun groupThousands(value: Long): String {
        val digits = value.toString()
        if (digits.length <= 3) return digits
        val result = StringBuilder()
        val firstGroup = digits.length % 3
        var index = 0
        if (firstGroup > 0) {
            result.append(digits, 0, firstGroup)
            index = firstGroup
        }
        while (index < digits.length) {
            if (result.isNotEmpty()) result.append(',')
            result.append(digits, index, index + 3)
            index += 3
        }
        return result.toString()
    }
}
