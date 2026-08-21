package com.ypk.financetracker.di

import android.content.Context
import com.ypk.financetracker.data.local.FinanceDatabase
import com.ypk.financetracker.data.local.dao.BudgetItemDao
import com.ypk.financetracker.data.local.dao.BudgetMonthDao
import com.ypk.financetracker.data.local.dao.CategoryDao
import com.ypk.financetracker.data.local.dao.TransactionDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideFinanceDatabase(
        @ApplicationContext context: Context,
    ): FinanceDatabase {
        val db = FinanceDatabase.build(context)
        // Foreign keys are ON by default in Room; assert via open helper if needed.
        return db
    }

    @Provides
    fun provideCategoryDao(db: FinanceDatabase): CategoryDao = db.categoryDao()

    @Provides
    fun provideTransactionDao(db: FinanceDatabase): TransactionDao = db.transactionDao()

    @Provides
    fun provideBudgetMonthDao(db: FinanceDatabase): BudgetMonthDao = db.budgetMonthDao()

    @Provides
    fun provideBudgetItemDao(db: FinanceDatabase): BudgetItemDao = db.budgetItemDao()
}
