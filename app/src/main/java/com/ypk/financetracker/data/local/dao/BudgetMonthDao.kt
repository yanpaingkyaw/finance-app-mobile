package com.ypk.financetracker.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.ypk.financetracker.data.local.entity.BudgetMonthEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BudgetMonthDao {

    @Query("SELECT * FROM budget_months WHERE yearMonth = :yearMonth LIMIT 1")
    suspend fun getByYearMonth(yearMonth: String): BudgetMonthEntity?

    @Query("SELECT * FROM budget_months WHERE yearMonth = :yearMonth LIMIT 1")
    fun observeByYearMonth(yearMonth: String): Flow<BudgetMonthEntity?>

    @Query("SELECT * FROM budget_months WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): BudgetMonthEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: BudgetMonthEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: BudgetMonthEntity): Long

    @Update
    suspend fun update(entity: BudgetMonthEntity)

    @Query(
        """
        UPDATE budget_months
        SET closedAt = :closedAt, updatedAt = :updatedAt
        WHERE yearMonth = :yearMonth
        """,
    )
    suspend fun close(yearMonth: String, closedAt: Long, updatedAt: Long)

    @Query("SELECT * FROM budget_months ORDER BY yearMonth ASC")
    suspend fun getAll(): List<BudgetMonthEntity>

    @Query("DELETE FROM budget_months")
    suspend fun deleteAll()
}
