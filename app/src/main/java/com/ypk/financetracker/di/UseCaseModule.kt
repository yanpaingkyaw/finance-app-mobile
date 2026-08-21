package com.ypk.financetracker.di

import com.ypk.financetracker.domain.repository.BackupRepository
import com.ypk.financetracker.domain.repository.BudgetRepository
import com.ypk.financetracker.domain.repository.CategoryRepository
import com.ypk.financetracker.domain.repository.ReportRepository
import com.ypk.financetracker.domain.repository.TransactionRepository
import com.ypk.financetracker.domain.usecase.backup.EraseAllData
import com.ypk.financetracker.domain.usecase.backup.ExportBackup
import com.ypk.financetracker.domain.usecase.backup.ImportBackup
import com.ypk.financetracker.domain.usecase.budget.CloseBudgetMonth
import com.ypk.financetracker.domain.usecase.budget.ObserveBudgetMonth
import com.ypk.financetracker.domain.usecase.budget.SaveBudgetPlan
import com.ypk.financetracker.domain.usecase.category.CreateCategory
import com.ypk.financetracker.domain.usecase.category.DeleteCategory
import com.ypk.financetracker.domain.usecase.category.ObserveCategories
import com.ypk.financetracker.domain.usecase.category.UpdateCategory
import com.ypk.financetracker.domain.usecase.report.GenerateMonthlyReport
import com.ypk.financetracker.domain.usecase.transaction.CreateTransaction
import com.ypk.financetracker.domain.usecase.transaction.DeleteTransaction
import com.ypk.financetracker.domain.usecase.transaction.ObserveTransactions
import com.ypk.financetracker.domain.usecase.transaction.UpdateTransaction
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * Provides domain use cases for Hilt injection.
 * Use cases themselves stay free of Android / Hilt annotations.
 */
@Module
@InstallIn(SingletonComponent::class)
object UseCaseModule {

    @Provides
    fun provideObserveCategories(repo: CategoryRepository): ObserveCategories =
        ObserveCategories(repo)

    @Provides
    fun provideCreateCategory(repo: CategoryRepository): CreateCategory =
        CreateCategory(repo)

    @Provides
    fun provideUpdateCategory(repo: CategoryRepository): UpdateCategory =
        UpdateCategory(repo)

    @Provides
    fun provideDeleteCategory(repo: CategoryRepository): DeleteCategory =
        DeleteCategory(repo)

    @Provides
    fun provideObserveTransactions(repo: TransactionRepository): ObserveTransactions =
        ObserveTransactions(repo)

    @Provides
    fun provideCreateTransaction(repo: TransactionRepository): CreateTransaction =
        CreateTransaction(repo)

    @Provides
    fun provideUpdateTransaction(repo: TransactionRepository): UpdateTransaction =
        UpdateTransaction(repo)

    @Provides
    fun provideDeleteTransaction(repo: TransactionRepository): DeleteTransaction =
        DeleteTransaction(repo)

    @Provides
    fun provideObserveBudgetMonth(repo: BudgetRepository): ObserveBudgetMonth =
        ObserveBudgetMonth(repo)

    @Provides
    fun provideSaveBudgetPlan(repo: BudgetRepository): SaveBudgetPlan =
        SaveBudgetPlan(repo)

    @Provides
    fun provideCloseBudgetMonth(repo: BudgetRepository): CloseBudgetMonth =
        CloseBudgetMonth(repo)

    @Provides
    fun provideGenerateMonthlyReport(repo: ReportRepository): GenerateMonthlyReport =
        GenerateMonthlyReport(repo)

    @Provides
    fun provideExportBackup(repo: BackupRepository): ExportBackup =
        ExportBackup(repo)

    @Provides
    fun provideImportBackup(repo: BackupRepository): ImportBackup =
        ImportBackup(repo)

    @Provides
    fun provideEraseAllData(repo: BackupRepository): EraseAllData =
        EraseAllData(repo)
}
