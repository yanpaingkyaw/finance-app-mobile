package com.ypk.financetracker.domain.repository

import com.ypk.financetracker.domain.error.Result
import com.ypk.financetracker.domain.model.ImportMode
import com.ypk.financetracker.domain.model.ImportSummary

/**
 * Backup I/O. URI arguments are opaque strings (`content://…`) so the domain
 * package stays free of Android types. The data layer parses them as needed.
 */
interface BackupRepository {
    suspend fun export(
        targetUri: String,
        passphrase: String?,
        appVersion: String,
    ): Result<Unit>

    suspend fun import(
        sourceUri: String,
        mode: ImportMode,
        passphrase: String?,
    ): Result<ImportSummary>

    suspend fun eraseAll(): Result<Unit>
}
