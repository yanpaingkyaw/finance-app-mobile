package com.ypk.financetracker.data.seed

import com.ypk.financetracker.data.local.entity.CategoryEntity
import com.ypk.financetracker.domain.model.CategoryType
import java.util.UUID

/**
 * Default categories seeded on first launch (FR-C-1).
 * Exactly 11 rows: 3 income + 8 expense, each with `isSeed = true`.
 */
object DefaultCategories {

    data class SeedSpec(
        val name: String,
        val type: CategoryType,
    )

    val SEEDS: List<SeedSpec> = listOf(
        SeedSpec("Salary", CategoryType.INCOME),
        SeedSpec("Freelance", CategoryType.INCOME),
        SeedSpec("Other Income", CategoryType.INCOME),
        SeedSpec("Food", CategoryType.EXPENSE),
        SeedSpec("Transport", CategoryType.EXPENSE),
        SeedSpec("Utilities", CategoryType.EXPENSE),
        SeedSpec("Rent", CategoryType.EXPENSE),
        SeedSpec("Health", CategoryType.EXPENSE),
        SeedSpec("Shopping", CategoryType.EXPENSE),
        SeedSpec("Entertainment", CategoryType.EXPENSE),
        SeedSpec("Misc", CategoryType.EXPENSE),
    )

    fun createSeedEntities(nowMillis: Long = System.currentTimeMillis()): List<CategoryEntity> {
        return SEEDS.map { spec ->
            CategoryEntity(
                id = UUID.randomUUID().toString(),
                name = spec.name,
                type = spec.type.name,
                isSeed = true,
                createdAt = nowMillis,
                updatedAt = nowMillis,
            )
        }
    }
}
