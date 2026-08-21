package com.ypk.financetracker.domain.usecase.transaction

import com.ypk.financetracker.domain.model.Transaction
import com.ypk.financetracker.domain.repository.TransactionRepository
import java.time.YearMonth
import kotlinx.coroutines.flow.Flow

class ObserveTransactions(
    private val transactionRepository: TransactionRepository,
) {
    operator fun invoke(yearMonth: YearMonth?): Flow<List<Transaction>> =
        transactionRepository.observe(yearMonth)
}
