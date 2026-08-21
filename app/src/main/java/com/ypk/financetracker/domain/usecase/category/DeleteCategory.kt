package com.ypk.financetracker.domain.usecase.category

import com.ypk.financetracker.domain.error.Result
import com.ypk.financetracker.domain.repository.CategoryRepository

class DeleteCategory(
    private val categoryRepository: CategoryRepository,
) {
    suspend operator fun invoke(id: String): Result<Unit> = categoryRepository.delete(id)
}
