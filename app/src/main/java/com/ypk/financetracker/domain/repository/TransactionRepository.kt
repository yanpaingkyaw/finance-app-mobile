package com.ypk.financetracker.domain.repository

import com.ypk.financetracker.domain.error.Result
import com.ypk.financetracker.domain.model.Transaction
import com.ypk.financetracker.domain.model.TransactionInput
import com.ypk.financetracker.domain.model.TransactionPatch
import java.time.YearMonth
import kotlinx.coroutines.flow.Flow

interface TransactionRepository {
    /**
     * Observes transactions sorted by date desc, then createdAt desc (FR-T-3).
     * When [yearMonth] is null, returns all transactions (FR-T-4).
     * Paging (`PagingData`) stays in the data/UI layer — domain remains Android-free.
     */
    fun observe(yearMonth: YearMonth?): Flow<List<Transaction>>

    suspend fun getById(id: String): Transaction?
    suspend fun create(input: TransactionInput): Result<Transaction>

    /**
     * Partial update. Null fields are left unchanged.
     * For [TransactionPatch.note]: null means unchanged; non-null (including blank `""`)
     * replaces the note, with blank stored as null (FR-T-1).
     */
    suspend fun update(id: String, patch: TransactionPatch): Result<Transaction>

    suspend fun delete(id: String): Result<Unit>
}
