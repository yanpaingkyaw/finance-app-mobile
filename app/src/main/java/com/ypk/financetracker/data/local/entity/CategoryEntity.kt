package com.ypk.financetracker.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "categories",
    indices = [Index(value = ["name", "type"], unique = true)],
)
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: String, // "INCOME" | "EXPENSE"
    val isSeed: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
)
