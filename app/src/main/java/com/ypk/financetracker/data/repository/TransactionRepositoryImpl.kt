package com.ypk.financetracker.data.repository

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import com.ypk.financetracker.data.local.DateEpochs
import com.ypk.financetracker.data.local.dao.CategoryDao
import com.ypk.financetracker.data.local.dao.TransactionDao
import com.ypk.financetracker.data.local.entity.TransactionEntity
import com.ypk.financetracker.di.IoDispatcher
import com.ypk.financetracker.domain.error.DomainError
import com.ypk.financetracker.domain.error.Result
import com.ypk.financetracker.domain.model.Transaction
import com.ypk.financetracker.domain.model.TransactionInput
import com.ypk.financetracker.domain.model.TransactionPatch
import com.ypk.financetracker.domain.repository.CategoryRepository
import com.ypk.financetracker.domain.repository.TransactionRepository
import com.ypk.financetracker.domain.util.Validators
import java.time.YearMonth
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

@Singleton
class TransactionRepositoryImpl @Inject constructor(
    private val transactionDao: TransactionDao,
    private val categoryDao: CategoryDao,
    private val categoryRepository: CategoryRepository,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : TransactionRepository {

    override fun observe(yearMonth: YearMonth?): Flow<List<Transaction>> {
        val source = if (yearMonth == null) {
            transactionDao.observeAll()
        } else {
            val (start, end) = DateEpochs.monthEpochRange(yearMonth)
            transactionDao.observeByMonth(start, end)
        }
        return source.map { rows -> rows.map { it.toDomain() } }
    }

    /**
     * Paged observation (FR-T-8). Kept off the domain interface so domain stays Android-free;
     * UI / ViewModels inject this impl (or a dedicated pager helper) for [PagingData].
     */
    fun observePaged(yearMonth: YearMonth?): Flow<PagingData<Transaction>> {
        val pager = Pager(
            config = PagingConfig(
                pageSize = PAGE_SIZE,
                enablePlaceholders = false,
                initialLoadSize = PAGE_SIZE,
            ),
            pagingSourceFactory = {
                if (yearMonth == null) {
                    transactionDao.pagingSourceAll()
                } else {
                    val (start, end) = DateEpochs.monthEpochRange(yearMonth)
                    transactionDao.pagingSourceByMonth(start, end)
                }
            },
        )
        return pager.flow.map { pagingData ->
            pagingData.map { row -> row.toDomain() }
        }
    }

    override suspend fun getById(id: String): Transaction? = withContext(ioDispatcher) {
        transactionDao.getById(id)?.toDomain()
    }

    override suspend fun create(input: TransactionInput): Result<Transaction> =
        withContext(ioDispatcher) {
            categoryRepository.ensureSeeded()
            when (val amount = Validators.requirePositiveAmount(input.amountMinor)) {
                is Result.Failure -> return@withContext amount
                is Result.Success -> Unit
            }
            val noteResult = Validators.normalizeNote(input.note)
            val note = when (noteResult) {
                is Result.Failure -> return@withContext noteResult
                is Result.Success -> noteResult.value
            }
            val category = categoryDao.getById(input.categoryId)
                ?: return@withContext Result.Failure(DomainError.CategoryNotFound)
            val now = System.currentTimeMillis()
            val entity = TransactionEntity(
                id = UUID.randomUUID().toString(),
                amountMinor = input.amountMinor,
                type = category.type,
                dateEpochDay = input.date.toEpochDay(),
                note = note,
                categoryId = category.id,
                createdAt = now,
                updatedAt = now,
            )
            try {
                transactionDao.insert(entity)
                Result.Success(entity.toDomain(category.name))
            } catch (t: Throwable) {
                Result.Failure(DomainError.Unexpected(t))
            }
        }

    override suspend fun update(id: String, patch: TransactionPatch): Result<Transaction> =
        withContext(ioDispatcher) {
            categoryRepository.ensureSeeded()
            val existingRow = transactionDao.getById(id)
                ?: return@withContext Result.Failure(DomainError.TransactionNotFound)
            val existing = existingRow.transaction

            if (patch.amountMinor != null) {
                when (val amount = Validators.requirePositiveAmount(patch.amountMinor)) {
                    is Result.Failure -> return@withContext amount
                    is Result.Success -> Unit
                }
            }

            // Null note = unchanged; non-null (including blank) replaces, blank → null (FR-T-1).
            val newNote = if (patch.note != null) {
                when (val noteResult = Validators.normalizeNote(patch.note)) {
                    is Result.Failure -> return@withContext noteResult
                    is Result.Success -> noteResult.value
                }
            } else {
                existing.note
            }

            val categoryId = patch.categoryId ?: existing.categoryId
            val category = categoryDao.getById(categoryId)
                ?: return@withContext Result.Failure(DomainError.CategoryNotFound)

            val now = System.currentTimeMillis()
            val updated = existing.copy(
                amountMinor = patch.amountMinor ?: existing.amountMinor,
                type = category.type,
                dateEpochDay = patch.date?.toEpochDay() ?: existing.dateEpochDay,
                note = newNote,
                categoryId = category.id,
                updatedAt = now,
            )
            try {
                transactionDao.update(updated)
                Result.Success(updated.toDomain(category.name))
            } catch (t: Throwable) {
                Result.Failure(DomainError.Unexpected(t))
            }
        }

    override suspend fun delete(id: String): Result<Unit> = withContext(ioDispatcher) {
        val existing = transactionDao.getById(id)
            ?: return@withContext Result.Failure(DomainError.TransactionNotFound)
        try {
            transactionDao.deleteById(existing.transaction.id)
            Result.Success(Unit)
        } catch (t: Throwable) {
            Result.Failure(DomainError.Unexpected(t))
        }
    }

    private companion object {
        const val PAGE_SIZE = 50
    }
}
