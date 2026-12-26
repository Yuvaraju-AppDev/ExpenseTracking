package com.example.expensetracking.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.example.expensetracking.core.database.entity.AccountEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {

    @Query(
        """
        SELECT * FROM accounts
        WHERE (:includeArchived = 1 OR isArchived = 0)
        ORDER BY isArchived ASC, sortOrder ASC, name COLLATE NOCASE ASC
        """,
    )
    fun observeAll(includeArchived: Boolean): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun getById(id: String): AccountEntity?

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM accounts")
    suspend fun maxSortOrder(): Int

    @Upsert
    suspend fun upsert(entity: AccountEntity)

    @Query("SELECT * FROM accounts")
    suspend fun getAll(): List<AccountEntity>

    @Upsert
    suspend fun upsertAll(entities: List<AccountEntity>)

    @Query("UPDATE accounts SET isArchived = :archived, updatedAt = :now WHERE id = :id")
    suspend fun setArchived(id: String, archived: Boolean, now: Long)
}
