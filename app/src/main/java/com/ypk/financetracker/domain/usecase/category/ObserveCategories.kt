package com.ypk.financetracker.domain.usecase.category

import com.ypk.financetracker.domain.model.Category
import com.ypk.financetracker.domain.repository.CategoryRepository
import kotlinx.coroutines.flow.Flow

class ObserveCategories(
    private val categoryRepository: CategoryRepository,
) {
    operator fun invoke(): Flow<List<Category>> = categoryRepository.observeAll()
}
