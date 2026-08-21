package com.ypk.financetracker.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.ypk.financetracker.data.local.entity.CategoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {

    @Query(
        """
        SELECT * FROM categories
        ORDER BY type ASC, name ASC
        """,
    )
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CategoryEntity?

    @Query(
        """
        SELECT * FROM categories
        WHERE name = :name AND type = :type
        LIMIT 1
        """,
    )
    suspend fun getByNameType(name: String, type: String): CategoryEntity?

    @Query("SELECT * FROM categories WHERE type = :type ORDER BY name ASC")
    suspend fun getByType(type: String): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE type = :type ORDER BY name ASC")
    fun observeByType(type: String): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories")
    suspend fun getAll(): List<CategoryEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(entities: List<CategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: CategoryEntity): Long

    @Update
    suspend fun update(entity: CategoryEntity)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun count(): Int

    @Query(
        """
        SELECT
            (SELECT COUNT(*) FROM transactions WHERE categoryId = :id)
          + (SELECT COUNT(*) FROM budget_items WHERE categoryId = :id)
        """,
    )
    suspend fun countUsage(id: String): Int

    @Query(
        """
        UPDATE transactions
        SET type = :type, updatedAt = :updatedAt
        WHERE categoryId = :categoryId
        """,
    )
    suspend fun updateTransactionTypesForCategory(
        categoryId: String,
        type: String,
        updatedAt: Long,
    )

    @Transaction
    suspend fun updateTypeCascade(entity: CategoryEntity, type: String, updatedAt: Long) {
        update(entity.copy(type = type, updatedAt = updatedAt))
        updateTransactionTypesForCategory(entity.id, type, updatedAt)
    }

    @Query("DELETE FROM categories")
    suspend fun deleteAll()
}
