package com.ypk.financetracker.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.ypk.financetracker.data.local.entity.BudgetItemEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BudgetItemDao {

    @Query(
        """
        SELECT * FROM budget_items
        WHERE budgetMonthId = :budgetMonthId
        ORDER BY categoryId ASC
        """,
    )
    suspend fun getForMonth(budgetMonthId: String): List<BudgetItemEntity>

    @Query(
        """
        SELECT * FROM budget_items
        WHERE budgetMonthId = :budgetMonthId
        ORDER BY categoryId ASC
        """,
    )
    fun observeForMonth(budgetMonthId: String): Flow<List<BudgetItemEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(entities: List<BudgetItemEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: BudgetItemEntity): Long

    @Query("DELETE FROM budget_items WHERE budgetMonthId = :budgetMonthId")
    suspend fun deleteByMonth(budgetMonthId: String)

    @Transaction
    suspend fun replaceAll(budgetMonthId: String, entities: List<BudgetItemEntity>) {
        deleteByMonth(budgetMonthId)
        if (entities.isNotEmpty()) {
            insertAll(entities)
        }
    }

    @Query("SELECT * FROM budget_items")
    suspend fun getAll(): List<BudgetItemEntity>

    @Query("SELECT id FROM budget_items")
    suspend fun getAllIds(): List<String>

    @Query("DELETE FROM budget_items")
    suspend fun deleteAll()
}
