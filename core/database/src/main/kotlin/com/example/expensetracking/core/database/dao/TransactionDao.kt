package com.example.expensetracking.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.example.expensetracking.core.database.entity.TransactionEntity
import com.example.expensetracking.core.database.entity.TransactionWithRelations
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {

    @Transaction
    @Query(
        """
        SELECT * FROM transactions
        WHERE isDeleted = 0 AND dateEpochDay BETWEEN :fromEpochDay AND :toEpochDay
        ORDER BY dateEpochDay DESC, createdAt DESC
        """,
    )
    fun observeBetween(fromEpochDay: Long, toEpochDay: Long): Flow<List<TransactionWithRelations>>

    @Transaction
    @Query("SELECT * FROM transactions WHERE isDeleted = 0 ORDER BY dateEpochDay DESC, createdAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<TransactionWithRelations>>

    @Transaction
    @Query("SELECT * FROM transactions WHERE id = :id AND isDeleted = 0")
    suspend fun getById(id: String): TransactionWithRelations?

    @Query("SELECT createdAt FROM transactions WHERE id = :id")
    suspend fun getCreatedAt(id: String): Long?

    @Upsert
    suspend fun upsert(entity: TransactionEntity)

    @Upsert
    suspend fun upsertAll(entities: List<TransactionEntity>)

    /** Every row, deleted ones included, for backups. */
    @Query("SELECT * FROM transactions")
    suspend fun getAllRaw(): List<TransactionEntity>

    @Transaction
    @Query("SELECT * FROM transactions WHERE isDeleted = 0 ORDER BY dateEpochDay ASC, createdAt ASC")
    suspend fun getAllWithRelations(): List<TransactionWithRelations>

    @Query("UPDATE transactions SET isDeleted = 1, updatedAt = :now WHERE id = :id")
    suspend fun softDelete(id: String, now: Long)
}
