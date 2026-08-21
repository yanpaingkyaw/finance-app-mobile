package com.ypk.financetracker.domain.util

import com.ypk.financetracker.domain.error.DomainError
import com.ypk.financetracker.domain.error.Result

internal object Validators {
    const val CATEGORY_NAME_MIN = 1
    const val CATEGORY_NAME_MAX = 50
    const val NOTE_MAX = 200

    fun normalizeCategoryName(raw: String): Result<String> {
        val name = raw.trim()
        if (name.length < CATEGORY_NAME_MIN || name.length > CATEGORY_NAME_MAX) {
            return Result.Failure(
                DomainError.Validation(
                    field = "name",
                    reason = "Category name must be $CATEGORY_NAME_MIN–$CATEGORY_NAME_MAX characters after trim",
                ),
            )
        }
        return Result.Success(name)
    }

    fun normalizeNote(raw: String?): Result<String?> {
        if (raw == null) return Result.Success(null)
        val trimmed = raw.trim()
        if (trimmed.length > NOTE_MAX) {
            return Result.Failure(
                DomainError.Validation(
                    field = "note",
                    reason = "Note must be at most $NOTE_MAX characters after trim",
                ),
            )
        }
        return Result.Success(if (trimmed.isEmpty()) null else trimmed)
    }

    fun requirePositiveAmount(amountMinor: Long): Result<Long> {
        if (amountMinor <= 0L) {
            return Result.Failure(
                DomainError.Validation(
                    field = "amountMinor",
                    reason = "Amount must be an integer strictly greater than 0",
                ),
            )
        }
        return Result.Success(amountMinor)
    }

    fun requireNonNegativePlanned(plannedMinor: Long): Result<Long> {
        if (plannedMinor < 0L) {
            return Result.Failure(
                DomainError.Validation(
                    field = "plannedMinor",
                    reason = "Planned amount must be an integer greater than or equal to 0",
                ),
            )
        }
        return Result.Success(plannedMinor)
    }
}
