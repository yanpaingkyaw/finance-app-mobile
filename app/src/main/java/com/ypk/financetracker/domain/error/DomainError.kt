package com.ypk.financetracker.domain.error

sealed interface DomainError {
    data class Validation(val field: String, val reason: String) : DomainError
    data object CategoryNotFound : DomainError
    data object TransactionNotFound : DomainError
    data object DuplicateCategory : DomainError
    data object CategoryInUse : DomainError
    data object InvalidBudgetCategory : DomainError
    data object InvalidMonthRange : DomainError
    data object MonthRangeTooLarge : DomainError
    data object InvalidBackupFile : DomainError
    data object UnsupportedBackupVersion : DomainError
    data class Unexpected(val cause: Throwable) : DomainError
}

sealed interface Result<out T> {
    data class Success<T>(val value: T) : Result<T>
    data class Failure(val error: DomainError) : Result<Nothing>
}

inline fun <T> Result<T>.getOrNull(): T? = when (this) {
    is Result.Success -> value
    is Result.Failure -> null
}

inline fun <T> Result<T>.errorOrNull(): DomainError? = when (this) {
    is Result.Success -> null
    is Result.Failure -> error
}

inline fun <T, R> Result<T>.map(transform: (T) -> R): Result<R> = when (this) {
    is Result.Success -> Result.Success(transform(value))
    is Result.Failure -> this
}

inline fun <T> Result<T>.onSuccess(action: (T) -> Unit): Result<T> {
    if (this is Result.Success) action(value)
    return this
}

inline fun <T> Result<T>.onFailure(action: (DomainError) -> Unit): Result<T> {
    if (this is Result.Failure) action(error)
    return this
}

inline fun <T> resultOf(block: () -> T): Result<T> = try {
    Result.Success(block())
} catch (t: Throwable) {
    Result.Failure(DomainError.Unexpected(t))
}
