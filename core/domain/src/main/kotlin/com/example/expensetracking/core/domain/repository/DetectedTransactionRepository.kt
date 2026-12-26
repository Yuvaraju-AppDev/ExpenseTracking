package com.example.expensetracking.core.domain.repository

import com.example.expensetracking.core.model.DetectedTransaction
import kotlinx.coroutines.flow.Flow
import java.time.Instant

interface DetectedTransactionRepository {
    /** Detections still waiting for a decision, newest first. */
    fun observePending(): Flow<List<DetectedTransaction>>

    fun observePendingCount(): Flow<Int>

    suspend fun get(id: String): DetectedTransaction?

    /**
     * Stores detections that aren't already known (same SMS, same bank reference number,
     * or the same payment reported twice within a few minutes). Returns the ones added.
     */
    suspend fun addNew(detections: List<DetectedTransaction>): List<DetectedTransaction>

    suspend fun markAdded(id: String, transactionId: String)

    suspend fun dismiss(id: String)

    suspend fun dismissAllPending()

    /** The category the user last picked when adding a detection from this merchant. */
    suspend fun learnedCategoryFor(merchant: String): String?

    /** Whether an entry with this amount and kind already exists within a day of [at]. */
    suspend fun hasSimilarTransaction(detection: DetectedTransaction, at: Instant): Boolean
}
