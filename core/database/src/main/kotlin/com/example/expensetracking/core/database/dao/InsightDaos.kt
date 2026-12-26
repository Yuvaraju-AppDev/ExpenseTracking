package com.example.expensetracking.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.example.expensetracking.core.database.entity.BillReminderEntity
import com.example.expensetracking.core.database.entity.BudgetEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets")
    fun observeAll(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets")
    suspend fun getAll(): List<BudgetEntity>

    @Upsert
    suspend fun upsert(entity: BudgetEntity)

    @Upsert
    suspend fun upsertAll(entities: List<BudgetEntity>)

    @Query("DELETE FROM budgets WHERE categoryId = :categoryId")
    suspend fun delete(categoryId: String)
}

@Dao
interface BillReminderDao {
    @Query("SELECT * FROM bill_reminders WHERE status = 'PENDING' ORDER BY dueDateEpochDay ASC")
    fun observePending(): Flow<List<BillReminderEntity>>

    @Query("SELECT * FROM bill_reminders WHERE status = 'PENDING' ORDER BY dueDateEpochDay ASC")
    suspend fun pending(): List<BillReminderEntity>

    /** The same statement can arrive twice (SMS + reminder SMS); keep the first. */
    @Query(
        """
        SELECT EXISTS(SELECT 1 FROM bill_reminders
        WHERE totalDueMinor = :totalDueMinor AND dueDateEpochDay = :dueDateEpochDay AND cardHint IS :cardHint)
        """,
    )
    suspend fun sameStatementExists(totalDueMinor: Long, dueDateEpochDay: Long, cardHint: String?): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertOrIgnore(entity: BillReminderEntity): Long

    @Query("UPDATE bill_reminders SET status = :status, updatedAt = :now WHERE id = :id")
    suspend fun updateStatus(id: String, status: String, now: Long)
}
