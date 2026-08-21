package com.ypk.financetracker.domain.repository

import com.ypk.financetracker.domain.error.Result
import com.ypk.financetracker.domain.model.Category
import com.ypk.financetracker.domain.model.CategoryType
import kotlinx.coroutines.flow.Flow

interface CategoryRepository {
    fun observeAll(): Flow<List<Category>>

    /** Idempotent seed of default categories when the table is empty (FR-C-1, FR-C-2). */
    suspend fun ensureSeeded()

    suspend fun getById(id: String): Category?
    suspend fun create(name: String, type: CategoryType): Result<Category>
    suspend fun update(id: String, name: String?, type: CategoryType?): Result<Category>
    suspend fun delete(id: String): Result<Unit>
}
