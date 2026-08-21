package com.ypk.financetracker.domain.usecase.transaction

import com.ypk.financetracker.domain.error.DomainError
import com.ypk.financetracker.domain.error.Result
import com.ypk.financetracker.domain.model.Transaction
import com.ypk.financetracker.domain.model.TransactionPatch
import com.ypk.financetracker.domain.repository.TransactionRepository
import com.ypk.financetracker.domain.util.Validators

class UpdateTransaction(
    private val transactionRepository: TransactionRepository,
) {
    suspend operator fun invoke(id: String, patch: TransactionPatch): Result<Transaction> {
        if (
            patch.amountMinor == null &&
            patch.categoryId == null &&
            patch.date == null &&
            patch.note == null
        ) {
            return Result.Failure(
                DomainError.Validation(
                    field = "patch",
                    reason = "At least one field must be provided",
                ),
            )
        }

        if (patch.amountMinor != null) {
            when (val result = Validators.requirePositiveAmount(patch.amountMinor)) {
                is Result.Failure -> return result
                is Result.Success -> Unit
            }
        }

        // null = leave unchanged. Non-null is trimmed; blank "" means clear
        // (repository stores blank as null per FR-T-1).
        val noteForRepo = if (patch.note != null) {
            val trimmed = patch.note.trim()
            if (trimmed.length > Validators.NOTE_MAX) {
                return Result.Failure(
                    DomainError.Validation(
                        field = "note",
                        reason = "Note must be at most ${Validators.NOTE_MAX} characters after trim",
                    ),
                )
            }
            trimmed
        } else {
            null
        }

        return transactionRepository.update(
            id,
            TransactionPatch(
                amountMinor = patch.amountMinor,
                categoryId = patch.categoryId,
                date = patch.date,
                note = noteForRepo,
            ),
        )
    }
}
