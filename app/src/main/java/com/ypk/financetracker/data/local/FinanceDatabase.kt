package com.ypk.financetracker.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.ypk.financetracker.data.local.dao.BudgetItemDao
import com.ypk.financetracker.data.local.dao.BudgetMonthDao
import com.ypk.financetracker.data.local.dao.CategoryDao
import com.ypk.financetracker.data.local.dao.TransactionDao
import com.ypk.financetracker.data.local.entity.BudgetItemEntity
import com.ypk.financetracker.data.local.entity.BudgetMonthEntity
import com.ypk.financetracker.data.local.entity.CategoryEntity
import com.ypk.financetracker.data.local.entity.TransactionEntity
import com.ypk.financetracker.data.seed.DefaultCategories

@Database(
    entities = [
        CategoryEntity::class,
        TransactionEntity::class,
        BudgetMonthEntity::class,
        BudgetItemEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class FinanceDatabase : RoomDatabase() {

    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun budgetMonthDao(): BudgetMonthDao
    abstract fun budgetItemDao(): BudgetItemDao

    /**
     * Seeds default categories when the table is empty (FR-C-1, FR-C-2).
     * Idempotent: no-op when any category already exists.
     */
    suspend fun seedDefaultCategoriesIfEmpty() {
        val dao = categoryDao()
        if (dao.count() == 0) {
            dao.insertAll(DefaultCategories.createSeedEntities())
        }
    }

    /**
     * Wipes all tables in FK-safe order, then re-seeds default categories (FR-X-8).
     */
    suspend fun eraseAllAndReseed() {
        transactionDao().deleteAll()
        budgetItemDao().deleteAll()
        budgetMonthDao().deleteAll()
        categoryDao().deleteAll()
        seedDefaultCategoriesIfEmpty()
    }

    companion object {
        const val NAME = "finance_tracker.db"

        fun build(context: Context): FinanceDatabase {
            return Room.databaseBuilder(context, FinanceDatabase::class.java, NAME)
                // Foreign keys ON (Room default); never enable fallbackToDestructiveMigration.
                .build()
        }
    }
}
