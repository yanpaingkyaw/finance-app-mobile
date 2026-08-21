package com.ypk.financetracker.domain.usecase.category

import com.ypk.financetracker.domain.error.DomainError
import com.ypk.financetracker.domain.error.Result
import com.ypk.financetracker.domain.model.Category
import com.ypk.financetracker.domain.model.CategoryType
import com.ypk.financetracker.domain.repository.CategoryRepository
import com.ypk.financetracker.domain.util.Validators

class UpdateCategory(
    private val categoryRepository: CategoryRepository,
) {
    suspend operator fun invoke(
        id: String,
        name: String? = null,
        type: CategoryType? = null,
    ): Result<Category> {
        if (name == null && type == null) {
            return Result.Failure(
                DomainError.Validation(
                    field = "patch",
                    reason = "At least one of name or type must be provided",
                ),
            )
        }
        val normalizedName = if (name != null) {
            when (val result = Validators.normalizeCategoryName(name)) {
                is Result.Success -> result.value
                is Result.Failure -> return result
            }
        } else {
            null
        }
        return categoryRepository.update(id, normalizedName, type)
    }
}
