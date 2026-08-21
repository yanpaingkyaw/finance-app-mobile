package com.ypk.financetracker.domain.usecase.backup

import com.ypk.financetracker.domain.error.Result
import com.ypk.financetracker.domain.repository.BackupRepository

class ExportBackup(
    private val backupRepository: BackupRepository,
) {
    /**
     * @param targetUri opaque SAF / content URI string (no Android Uri type in domain).
     */
    suspend operator fun invoke(
        targetUri: String,
        passphrase: String?,
        appVersion: String,
    ): Result<Unit> = backupRepository.export(targetUri, passphrase, appVersion)
}
