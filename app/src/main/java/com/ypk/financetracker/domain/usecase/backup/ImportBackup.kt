package com.ypk.financetracker.domain.usecase.backup

import com.ypk.financetracker.domain.error.Result
import com.ypk.financetracker.domain.model.ImportMode
import com.ypk.financetracker.domain.model.ImportSummary
import com.ypk.financetracker.domain.repository.BackupRepository

class ImportBackup(
    private val backupRepository: BackupRepository,
) {
    /**
     * @param sourceUri opaque SAF / content URI string (no Android Uri type in domain).
     */
    suspend operator fun invoke(
        sourceUri: String,
        mode: ImportMode,
        passphrase: String?,
    ): Result<ImportSummary> = backupRepository.import(sourceUri, mode, passphrase)
}
