package com.example.expensetracking.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.expensetracking.core.database.entity.DetectedTransactionEntity
import kotlinx.coroutines.flow.Flow

@Dao
abstract class DetectedTransactionDao {

    @Query("SELECT * FROM detected_transactions WHERE status = 'PENDING' ORDER BY receivedAt DESC")
    abstract fun observePending(): Flow<List<DetectedTransactionEntity>>

    @Query("SELECT COUNT(*) FROM detected_transactions WHERE status = 'PENDING'")
    abstract fun observePendingCount(): Flow<Int>

    @Query("SELECT * FROM detected_transactions WHERE id = :id")
    abstract suspend fun getById(id: String): DetectedTransactionEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun insertOrIgnore(entity: DetectedTransactionEntity): Long

    @Query("SELECT EXISTS(SELECT 1 FROM detected_transactions WHERE referenceNumber = :reference)")
    protected abstract suspend fun referenceExists(reference: String): Boolean

    /** The same payment reported by two senders (e.g. bank + card alert) a few minutes apart. */
    @Query(
        """
        SELECT EXISTS(SELECT 1 FROM detected_transactions
        WHERE amountMinor = :amountMinor AND kind = :kind
          AND (accountHint IS :accountHint OR accountHint IS NULL OR :accountHint IS NULL)
          AND receivedAt BETWEEN :from AND :to)
        """,
    )
    protected abstract suspend fun similarExists(amountMinor: Long, kind: String, accountHint: String?, from: Long, to: Long): Boolean

    /** A card-bill payment shows up twice: debit SMS from the bank and credit SMS from the card. */
    @Query(
        """
        SELECT EXISTS(SELECT 1 FROM detected_transactions
        WHERE kind = 'TRANSFER' AND amountMinor = :amountMinor AND receivedAt BETWEEN :from AND :to)
        """,
    )
    protected abstract suspend fun transferExists(amountMinor: Long, from: Long, to: Long): Boolean

    /** Inserts the rows that aren't duplicates, in one database transaction. */
    @Transaction
    open suspend fun insertNew(rows: List<DetectedTransactionEntity>, duplicateWindowMillis: Long): List<DetectedTransactionEntity> =
        rows.filter { row ->
            val known = row.referenceNumber?.let { referenceExists(it) } == true ||
                similarExists(
                    row.amountMinor,
                    row.kind,
                    row.accountHint,
                    row.receivedAt - duplicateWindowMillis,
                    row.receivedAt + duplicateWindowMillis,
                ) ||
                (row.kind == "TRANSFER" && transferExists(row.amountMinor, row.receivedAt - TWO_DAYS, row.receivedAt + TWO_DAYS))
            !known && insertOrIgnore(row) != -1L
        }

    @Query("UPDATE detected_transactions SET status = :status, transactionId = :transactionId, updatedAt = :now WHERE id = :id")
    abstract suspend fun updateStatus(id: String, status: String, transactionId: String?, now: Long)

    @Query("UPDATE detected_transactions SET status = 'DISMISSED', updatedAt = :now WHERE status = 'PENDING'")
    abstract suspend fun dismissAllPending(now: Long)

    @Query(
        """
        SELECT t.categoryId FROM detected_transactions d
        JOIN transactions t ON t.id = d.transactionId
        WHERE d.status = 'ADDED' AND d.merchant = :merchant COLLATE NOCASE AND t.isDeleted = 0
        ORDER BY d.updatedAt DESC LIMIT 1
        """,
    )
    abstract suspend fun learnedCategory(merchant: String): String?

    @Query(
        """
        SELECT EXISTS(SELECT 1 FROM transactions
        WHERE isDeleted = 0 AND amountMinor = :amountMinor AND kind = :kind
          AND dateEpochDay BETWEEN :fromEpochDay AND :toEpochDay)
        """,
    )
    abstract suspend fun similarTransactionExists(amountMinor: Long, kind: String, fromEpochDay: Long, toEpochDay: Long): Boolean

    private companion object {
        const val TWO_DAYS = 2L * 24 * 60 * 60 * 1000
    }
}
