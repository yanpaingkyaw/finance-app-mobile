package com.ypk.financetracker.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "budget_items",
    foreignKeys = [
        ForeignKey(
            entity = BudgetMonthEntity::class,
            parentColumns = ["id"],
            childColumns = ["budgetMonthId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["budgetMonthId", "categoryId"], unique = true),
        Index("categoryId"),
    ],
)
data class BudgetItemEntity(
    @PrimaryKey val id: String,
    val budgetMonthId: String,
    val categoryId: String,
    val plannedMinor: Long,
    val createdAt: Long,
    val updatedAt: Long,
)
