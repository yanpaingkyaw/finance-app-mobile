package com.ypk.financetracker.di

import com.ypk.financetracker.data.repository.BackupRepositoryImpl
import com.ypk.financetracker.data.repository.BudgetRepositoryImpl
import com.ypk.financetracker.data.repository.CategoryRepositoryImpl
import com.ypk.financetracker.data.repository.ReportRepositoryImpl
import com.ypk.financetracker.data.repository.SettingsRepositoryImpl
import com.ypk.financetracker.data.repository.TransactionRepositoryImpl
import com.ypk.financetracker.domain.repository.BackupRepository
import com.ypk.financetracker.domain.repository.BudgetRepository
import com.ypk.financetracker.domain.repository.CategoryRepository
import com.ypk.financetracker.domain.repository.ReportRepository
import com.ypk.financetracker.domain.repository.SettingsRepository
import com.ypk.financetracker.domain.repository.TransactionRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindCategoryRepository(impl: CategoryRepositoryImpl): CategoryRepository

    @Binds
    @Singleton
    abstract fun bindTransactionRepository(impl: TransactionRepositoryImpl): TransactionRepository

    @Binds
    @Singleton
    abstract fun bindBudgetRepository(impl: BudgetRepositoryImpl): BudgetRepository

    @Binds
    @Singleton
    abstract fun bindReportRepository(impl: ReportRepositoryImpl): ReportRepository

    @Binds
    @Singleton
    abstract fun bindBackupRepository(impl: BackupRepositoryImpl): BackupRepository

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: SettingsRepositoryImpl): SettingsRepository
}
