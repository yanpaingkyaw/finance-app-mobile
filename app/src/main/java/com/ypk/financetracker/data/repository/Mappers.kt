package com.ypk.financetracker.data.repository

import com.ypk.financetracker.data.local.dao.TransactionWithCategory
import com.ypk.financetracker.data.local.entity.CategoryEntity
import com.ypk.financetracker.data.local.entity.TransactionEntity
import com.ypk.financetracker.domain.model.Category
import com.ypk.financetracker.domain.model.CategoryType
import com.ypk.financetracker.domain.model.Transaction
import java.time.LocalDate

internal fun CategoryEntity.toDomain(): Category = Category(
    id = id,
    name = name,
    type = CategoryType.valueOf(type),
    isSeed = isSeed,
)

internal fun TransactionWithCategory.toDomain(): Transaction {
    val t = transaction
    return Transaction(
        id = t.id,
        amountMinor = t.amountMinor,
        type = CategoryType.valueOf(t.type),
        date = LocalDate.ofEpochDay(t.dateEpochDay),
        note = t.note,
        categoryId = t.categoryId,
        categoryName = categoryName,
    )
}

internal fun TransactionEntity.toDomain(categoryName: String): Transaction = Transaction(
    id = id,
    amountMinor = amountMinor,
    type = CategoryType.valueOf(type),
    date = LocalDate.ofEpochDay(dateEpochDay),
    note = note,
    categoryId = categoryId,
    categoryName = categoryName,
)

/** Trims note; empty becomes null; max 200 chars (FR-T-1). Prefer Validators in call sites. */
internal fun normalizeNote(note: String?): String? {
    val trimmed = note?.trim().orEmpty()
    return trimmed.takeIf { it.isNotEmpty() }?.take(200)
}
