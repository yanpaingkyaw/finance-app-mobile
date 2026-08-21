package com.ypk.financetracker.data.local.dao

import androidx.paging.PagingSource
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RewriteQueriesToDropUnusedColumns
import androidx.room.Update
import com.ypk.financetracker.data.local.entity.TransactionEntity
import kotlinx.coroutines.flow.Flow

data class TransactionWithCategory(
    @Embedded val transaction: TransactionEntity,
    @ColumnInfo(name = "categoryName") val categoryName: String,
)

@Dao
@RewriteQueriesToDropUnusedColumns
interface TransactionDao {

    @Query(
        """
        SELECT t.*, c.name AS categoryName
        FROM transactions t
        INNER JOIN categories c ON c.id = t.categoryId
        ORDER BY t.dateEpochDay DESC, t.createdAt DESC
        """,
    )
    fun observeAll(): Flow<List<TransactionWithCategory>>

    @Query(
        """
        SELECT t.*, c.name AS categoryName
        FROM transactions t
        INNER JOIN categories c ON c.id = t.categoryId
        WHERE t.dateEpochDay >= :startEpochDay AND t.dateEpochDay < :endEpochDay
        ORDER BY t.dateEpochDay DESC, t.createdAt DESC
        """,
    )
    fun observeByMonth(
        startEpochDay: Long,
        endEpochDay: Long,
    ): Flow<List<TransactionWithCategory>>

    @Query(
        """
        SELECT t.*, c.name AS categoryName
        FROM transactions t
        INNER JOIN categories c ON c.id = t.categoryId
        ORDER BY t.dateEpochDay DESC, t.createdAt DESC
        """,
    )
    fun pagingSourceAll(): PagingSource<Int, TransactionWithCategory>

    @Query(
        """
        SELECT t.*, c.name AS categoryName
        FROM transactions t
        INNER JOIN categories c ON c.id = t.categoryId
        WHERE t.dateEpochDay >= :startEpochDay AND t.dateEpochDay < :endEpochDay
        ORDER BY t.dateEpochDay DESC, t.createdAt DESC
        """,
    )
    fun pagingSourceByMonth(
        startEpochDay: Long,
        endEpochDay: Long,
    ): PagingSource<Int, TransactionWithCategory>

    @Query(
        """
        SELECT t.*, c.name AS categoryName
        FROM transactions t
        INNER JOIN categories c ON c.id = t.categoryId
        WHERE t.id = :id
        LIMIT 1
        """,
    )
    suspend fun getById(id: String): TransactionWithCategory?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: TransactionEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(entities: List<TransactionEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: TransactionEntity): Long

    @Update
    suspend fun update(entity: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query(
        """
        SELECT categoryId, SUM(amountMinor) AS spentMinor
        FROM transactions
        WHERE type = 'EXPENSE'
          AND dateEpochDay >= :startEpochDay
          AND dateEpochDay < :endEpochDay
        GROUP BY categoryId
        """,
    )
    suspend fun spendByCategory(
        startEpochDay: Long,
        endEpochDay: Long,
    ): List<CategorySpendRow>

    @Query(
        """
        SELECT categoryId, SUM(amountMinor) AS spentMinor
        FROM transactions
        WHERE type = 'EXPENSE'
          AND dateEpochDay >= :startEpochDay
          AND dateEpochDay < :endEpochDay
        GROUP BY categoryId
        """,
    )
    fun observeSpendByCategory(
        startEpochDay: Long,
        endEpochDay: Long,
    ): Flow<List<CategorySpendRow>>

    @Query(
        """
        SELECT type, SUM(amountMinor) AS totalMinor
        FROM transactions
        WHERE dateEpochDay >= :startEpochDay
          AND dateEpochDay < :endEpochDay
        GROUP BY type
        """,
    )
    suspend fun totalsByType(
        startEpochDay: Long,
        endEpochDay: Long,
    ): List<TypeTotalRow>

    @Query(
        """
        SELECT t.*, c.name AS categoryName
        FROM transactions t
        INNER JOIN categories c ON c.id = t.categoryId
        WHERE t.dateEpochDay >= :startEpochDay AND t.dateEpochDay < :endEpochDay
        ORDER BY t.dateEpochDay DESC, t.createdAt DESC
        LIMIT :limit
        """,
    )
    suspend fun recentForMonth(
        startEpochDay: Long,
        endEpochDay: Long,
        limit: Int,
    ): List<TransactionWithCategory>

    @Query("SELECT * FROM transactions")
    suspend fun getAll(): List<TransactionEntity>

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()
}
