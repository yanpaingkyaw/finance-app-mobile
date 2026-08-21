package com.ypk.financetracker.domain.budget

import com.ypk.financetracker.domain.model.BudgetSummary
import kotlin.math.max
import kotlin.math.min

/**
 * Pure budget arithmetic from SPEC §5.6 / §9.4.
 * No Android, Room, or coroutine dependencies.
 */
object BudgetMath {

    data class PoolUsage(
        val carryoverUsedMinor: Long,
        val carryoverRemainingMinor: Long,
        val effectiveDeficitMinor: Long,
    )

    fun computePoolUsage(totalOverspentMinor: Long, carryoverPoolMinor: Long): PoolUsage {
        val used = min(carryoverPoolMinor, totalOverspentMinor)
        return PoolUsage(
            carryoverUsedMinor = used,
            carryoverRemainingMinor = max(0L, carryoverPoolMinor - used),
            effectiveDeficitMinor = max(0L, totalOverspentMinor - used),
        )
    }

    /**
     * Summarizes a month given planned amounts (budget items) and spent amounts.
     *
     * FR-BM-1: [totalSpentMinor] only includes spend for categories present in
     * [plannedByCategoryId]. Extra keys in [spentByCategoryId] are ignored.
     *
     * FR-BM-2: Overspend and unused are aggregated per category, not from raw remaining.
     *
     * FR-BM-3: Pool offsets aggregate overspend via [computePoolUsage].
     */
    fun summarize(
        plannedByCategoryId: Map<String, Long>,
        spentByCategoryId: Map<String, Long>,
        carryoverPoolMinor: Long,
    ): BudgetSummary {
        var totalPlannedMinor = 0L
        var totalSpentMinor = 0L
        var totalOverspentMinor = 0L
        var totalUnusedMinor = 0L

        for ((categoryId, plannedMinor) in plannedByCategoryId) {
            val spentMinor = spentByCategoryId[categoryId] ?: 0L
            val remaining = plannedMinor - spentMinor
            totalPlannedMinor += plannedMinor
            totalSpentMinor += spentMinor
            if (remaining < 0L) {
                totalOverspentMinor += -remaining
            } else {
                totalUnusedMinor += remaining
            }
        }

        val totalRawRemainingMinor = totalPlannedMinor - totalSpentMinor
        val poolUsage = computePoolUsage(totalOverspentMinor, carryoverPoolMinor)

        return BudgetSummary(
            totalPlannedMinor = totalPlannedMinor,
            totalSpentMinor = totalSpentMinor,
            totalRawRemainingMinor = totalRawRemainingMinor,
            totalOverspentMinor = totalOverspentMinor,
            totalUnusedMinor = totalUnusedMinor,
            carryoverPoolMinor = carryoverPoolMinor,
            carryoverUsedMinor = poolUsage.carryoverUsedMinor,
            carryoverRemainingMinor = poolUsage.carryoverRemainingMinor,
            effectiveDeficitMinor = poolUsage.effectiveDeficitMinor,
        )
    }

    /** Pool inherited by the following month (FR-BM-4). */
    fun nextMonthPool(summary: BudgetSummary): Long =
        summary.totalUnusedMinor + summary.carryoverRemainingMinor
}
