package com.ypk.financetracker.domain.usecase.category

import com.ypk.financetracker.domain.error.Result
import com.ypk.financetracker.domain.model.Category
import com.ypk.financetracker.domain.model.CategoryType
import com.ypk.financetracker.domain.repository.CategoryRepository
import com.ypk.financetracker.domain.util.Validators

class CreateCategory(
    private val categoryRepository: CategoryRepository,
) {
    suspend operator fun invoke(name: String, type: CategoryType): Result<Category> {
        val normalized = when (val result = Validators.normalizeCategoryName(name)) {
            is Result.Success -> result.value
            is Result.Failure -> return result
        }
        return categoryRepository.create(normalized, type)
    }
}
