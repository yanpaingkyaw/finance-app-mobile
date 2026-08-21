package com.ypk.financetracker.domain.usecase.transaction

import com.ypk.financetracker.domain.error.Result
import com.ypk.financetracker.domain.repository.TransactionRepository

class DeleteTransaction(
    private val transactionRepository: TransactionRepository,
) {
    suspend operator fun invoke(id: String): Result<Unit> = transactionRepository.delete(id)
}
