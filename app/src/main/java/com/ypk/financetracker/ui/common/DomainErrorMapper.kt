package com.ypk.financetracker.ui.common

import com.ypk.financetracker.R
import com.ypk.financetracker.domain.error.DomainError

fun DomainError.toUiText(): UiText = when (this) {
    is DomainError.Validation -> UiText.Resource(
        R.string.error_validation,
        listOf(field, reason),
    )
    DomainError.CategoryNotFound -> UiText.Resource(R.string.error_category_not_found)
    DomainError.TransactionNotFound -> UiText.Resource(R.string.error_transaction_not_found)
    DomainError.DuplicateCategory -> UiText.Resource(R.string.error_duplicate_category)
    DomainError.CategoryInUse -> UiText.Resource(R.string.error_category_in_use)
    DomainError.InvalidBudgetCategory -> UiText.Resource(R.string.error_invalid_budget_category)
    DomainError.InvalidMonthRange -> UiText.Resource(R.string.error_invalid_month_range)
    DomainError.MonthRangeTooLarge -> UiText.Resource(R.string.error_month_range_too_large)
    DomainError.InvalidBackupFile -> UiText.Resource(R.string.error_invalid_backup)
    DomainError.UnsupportedBackupVersion -> UiText.Resource(R.string.error_unsupported_backup)
    is DomainError.Unexpected -> UiText.Resource(R.string.error_unexpected)
}

sealed interface UiEvent {
    data class Snackbar(val message: UiText) : UiEvent
}
