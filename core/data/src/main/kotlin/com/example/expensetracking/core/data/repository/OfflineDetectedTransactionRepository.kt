package com.example.expensetracking.core.data.repository

import com.example.expensetracking.core.data.toEntity
import com.example.expensetracking.core.data.toModel
import com.example.expensetracking.core.database.dao.DetectedTransactionDao
import com.example.expensetracking.core.domain.repository.DetectedTransactionRepository
import com.example.expensetracking.core.model.DetectedTransaction
import com.example.expensetracking.core.model.DetectionStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

internal class OfflineDetectedTransactionRepository @Inject constructor(
    private val dao: DetectedTransactionDao,
    private val clock: Clock,
) : DetectedTransactionRepository {

    override fun observePending(): Flow<List<DetectedTransaction>> =
        dao.observePending().map { rows -> rows.map { it.toModel() } }

    override fun observePendingCount(): Flow<Int> = dao.observePendingCount()

    override suspend fun get(id: String): DetectedTransaction? = dao.getById(id)?.toModel()

    override suspend fun addNew(detections: List<DetectedTransaction>): List<DetectedTransaction> {
        val now = clock.millis()
        return dao.insertNew(detections.map { it.toEntity(now) }, DUPLICATE_WINDOW_MILLIS).map { it.toModel() }
    }

    override suspend fun markAdded(id: String, transactionId: String) =
        dao.updateStatus(id, DetectionStatus.ADDED.name, transactionId, clock.millis())

    override suspend fun dismiss(id: String) =
        dao.updateStatus(id, DetectionStatus.DISMISSED.name, null, clock.millis())

    override suspend fun dismissAllPending() = dao.dismissAllPending(clock.millis())

    override suspend fun learnedCategoryFor(merchant: String): String? = dao.learnedCategory(merchant)

    override suspend fun hasSimilarTransaction(detection: DetectedTransaction, at: Instant): Boolean {
        val day = at.atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
        return dao.similarTransactionExists(detection.amount.minorUnits, detection.kind.name, day - 1, day + 1)
    }

    private companion object {
        const val DUPLICATE_WINDOW_MILLIS = 3 * 60 * 1000L
    }
}
