package com.ypk.financetracker.data.backup

import kotlinx.serialization.Serializable

/** Current backup document schema version supported by this app (FR-X-7). */
const val BACKUP_SCHEMA_VERSION = 1

@Serializable
data class BackupDto(
    val schemaVersion: Int,
    val appVersion: String,
    val exportedAt: String,
    val currency: String = "MMK",
    val encrypted: Boolean = false,
    val data: BackupDataDto? = null,
    val kdf: BackupKdfDto? = null,
    val cipher: BackupCipherDto? = null,
    val payloadBase64: String? = null,
)

@Serializable
data class BackupDataDto(
    val categories: List<BackupCategoryDto>,
    val transactions: List<BackupTransactionDto>,
    val budgetMonths: List<BackupBudgetMonthDto>,
    val budgetItems: List<BackupBudgetItemDto>,
)

@Serializable
data class BackupCategoryDto(
    val id: String,
    val name: String,
    val type: String,
    val isSeed: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
data class BackupTransactionDto(
    val id: String,
    val amountMinor: Long,
    val type: String,
    val date: String,
    val note: String? = null,
    val categoryId: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
data class BackupBudgetMonthDto(
    val id: String,
    val yearMonth: String,
    val carryoverPoolMinor: Long,
    val closedAt: Long? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
data class BackupBudgetItemDto(
    val id: String,
    val budgetMonthId: String,
    val categoryId: String,
    val plannedMinor: Long,
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
data class BackupKdfDto(
    val algorithm: String,
    val iterations: Int,
    val saltBase64: String,
)

@Serializable
data class BackupCipherDto(
    val algorithm: String,
    val ivBase64: String,
    val tagBits: Int,
    /** Null for legacy schema-v1 exports that did not authenticate envelope metadata. */
    val aadVersion: Int? = null,
)
