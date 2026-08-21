package com.ypk.financetracker.data.repository

import android.database.sqlite.SQLiteConstraintException
import com.ypk.financetracker.data.local.FinanceDatabase
import com.ypk.financetracker.data.local.dao.CategoryDao
import com.ypk.financetracker.data.local.entity.CategoryEntity
import com.ypk.financetracker.di.IoDispatcher
import com.ypk.financetracker.domain.error.DomainError
import com.ypk.financetracker.domain.error.Result
import com.ypk.financetracker.domain.model.Category
import com.ypk.financetracker.domain.model.CategoryType
import com.ypk.financetracker.domain.repository.CategoryRepository
import com.ypk.financetracker.domain.util.Validators
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

@Singleton
class CategoryRepositoryImpl @Inject constructor(
    private val db: FinanceDatabase,
    private val categoryDao: CategoryDao,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : CategoryRepository {

    private var seeded = false

    override fun observeAll(): Flow<List<Category>> =
        categoryDao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun ensureSeeded() {
        withContext(ioDispatcher) {
            if (!seeded) {
                db.seedDefaultCategoriesIfEmpty()
                seeded = true
            }
        }
    }

    override suspend fun getById(id: String): Category? = withContext(ioDispatcher) {
        categoryDao.getById(id)?.toDomain()
    }

    override suspend fun create(name: String, type: CategoryType): Result<Category> =
        withContext(ioDispatcher) {
            ensureSeededInternal()
            val normalized = when (val result = Validators.normalizeCategoryName(name)) {
                is Result.Failure -> return@withContext result
                is Result.Success -> result.value
            }
            val existing = categoryDao.getByNameType(normalized, type.name)
            if (existing != null) {
                return@withContext Result.Failure(DomainError.DuplicateCategory)
            }
            val now = System.currentTimeMillis()
            val entity = CategoryEntity(
                id = UUID.randomUUID().toString(),
                name = normalized,
                type = type.name,
                isSeed = false,
                createdAt = now,
                updatedAt = now,
            )
            try {
                categoryDao.insert(entity)
                Result.Success(entity.toDomain())
            } catch (_: SQLiteConstraintException) {
                Result.Failure(DomainError.DuplicateCategory)
            } catch (t: Throwable) {
                Result.Failure(DomainError.Unexpected(t))
            }
        }

    override suspend fun update(
        id: String,
        name: String?,
        type: CategoryType?,
    ): Result<Category> = withContext(ioDispatcher) {
        ensureSeededInternal()
        val existing = categoryDao.getById(id)
            ?: return@withContext Result.Failure(DomainError.CategoryNotFound)

        val newName = if (name != null) {
            when (val result = Validators.normalizeCategoryName(name)) {
                is Result.Failure -> return@withContext result
                is Result.Success -> result.value
            }
        } else {
            existing.name
        }
        val newType = type?.name ?: existing.type
        val typeChanged = newType != existing.type

        if (newName != existing.name || newType != existing.type) {
            val clash = categoryDao.getByNameType(newName, newType)
            if (clash != null && clash.id != id) {
                return@withContext Result.Failure(DomainError.DuplicateCategory)
            }
        }

        val now = System.currentTimeMillis()
        val updated = existing.copy(
            name = newName,
            type = newType,
            updatedAt = now,
        )
        try {
            if (typeChanged) {
                // FR-C-9: cascade type to all transactions for this category.
                categoryDao.updateTypeCascade(updated, newType, now)
            } else {
                categoryDao.update(updated)
            }
            Result.Success(updated.toDomain())
        } catch (_: SQLiteConstraintException) {
            Result.Failure(DomainError.DuplicateCategory)
        } catch (t: Throwable) {
            Result.Failure(DomainError.Unexpected(t))
        }
    }

    override suspend fun delete(id: String): Result<Unit> = withContext(ioDispatcher) {
        ensureSeededInternal()
        val existing = categoryDao.getById(id)
            ?: return@withContext Result.Failure(DomainError.CategoryNotFound)
        if (categoryDao.countUsage(existing.id) > 0) {
            return@withContext Result.Failure(DomainError.CategoryInUse)
        }
        try {
            categoryDao.deleteById(id)
            Result.Success(Unit)
        } catch (t: Throwable) {
            Result.Failure(DomainError.Unexpected(t))
        }
    }

    private suspend fun ensureSeededInternal() {
        if (!seeded) {
            db.seedDefaultCategoriesIfEmpty()
            seeded = true
        }
    }
}
