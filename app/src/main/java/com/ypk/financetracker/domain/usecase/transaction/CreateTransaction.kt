package com.ypk.financetracker.domain.usecase.transaction

import com.ypk.financetracker.domain.error.DomainError
import com.ypk.financetracker.domain.error.Result
import com.ypk.financetracker.domain.model.Transaction
import com.ypk.financetracker.domain.model.TransactionInput
import com.ypk.financetracker.domain.repository.TransactionRepository
import com.ypk.financetracker.domain.util.Validators

class CreateTransaction(
    private val transactionRepository: TransactionRepository,
) {
    suspend operator fun invoke(input: TransactionInput): Result<Transaction> {
        when (val amount = Validators.requirePositiveAmount(input.amountMinor)) {
            is Result.Failure -> return amount
            is Result.Success -> Unit
        }
        val note = when (val result = Validators.normalizeNote(input.note)) {
            is Result.Success -> result.value
            is Result.Failure -> return result
        }
        if (input.categoryId.isBlank()) {
            return Result.Failure(
                DomainError.Validation(
                    field = "categoryId",
                    reason = "Category id is required",
                ),
            )
        }
        return transactionRepository.create(input.copy(note = note))
    }
}
