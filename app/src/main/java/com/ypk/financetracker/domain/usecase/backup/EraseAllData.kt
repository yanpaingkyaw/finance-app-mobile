package com.ypk.financetracker.domain.usecase.backup

import com.ypk.financetracker.domain.error.Result
import com.ypk.financetracker.domain.repository.BackupRepository

class EraseAllData(
    private val backupRepository: BackupRepository,
) {
    suspend operator fun invoke(): Result<Unit> = backupRepository.eraseAll()
}
