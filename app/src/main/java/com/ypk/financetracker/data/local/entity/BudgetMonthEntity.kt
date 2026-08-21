package com.ypk.financetracker.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "budget_months",
    indices = [Index(value = ["yearMonth"], unique = true)],
)
data class BudgetMonthEntity(
    @PrimaryKey val id: String,
    val yearMonth: String,
    val carryoverPoolMinor: Long,
    val closedAt: Long?,
    val createdAt: Long,
    val updatedAt: Long,
)
