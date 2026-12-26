package com.example.expensetracking.core.data.repository

import com.example.expensetracking.core.data.toModel
import com.example.expensetracking.core.database.dao.BillReminderDao
import com.example.expensetracking.core.database.dao.BudgetDao
import com.example.expensetracking.core.database.entity.BillReminderEntity
import com.example.expensetracking.core.database.entity.BudgetEntity
import com.example.expensetracking.core.domain.repository.BillReminderRepository
import com.example.expensetracking.core.domain.repository.BudgetRepository
import com.example.expensetracking.core.model.BillReminder
import com.example.expensetracking.core.model.BillStatus
import com.example.expensetracking.core.model.Budget
import com.example.expensetracking.core.model.Money
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import javax.inject.Inject

internal class OfflineBudgetRepository @Inject constructor(
    private val dao: BudgetDao,
    private val clock: Clock,
) : BudgetRepository {
    override fun observeBudgets(): Flow<List<Budget>> =
        dao.observeAll().map { rows -> rows.map { Budget(it.categoryId, Money(it.limitMinor)) } }

    override suspend fun setBudget(categoryId: String, limit: Money?) {
        if (limit == null || !limit.isPositive) dao.delete(categoryId)
        else dao.upsert(BudgetEntity(categoryId, limit.minorUnits, clock.millis()))
    }
}

internal class OfflineBillReminderRepository @Inject constructor(
    private val dao: BillReminderDao,
    private val clock: Clock,
) : BillReminderRepository {
    override fun observePending(): Flow<List<BillReminder>> = dao.observePending().map { rows -> rows.map { it.toModel() } }

    override suspend fun pending(): List<BillReminder> = dao.pending().map { it.toModel() }

    override suspend fun addIfNew(bill: BillReminder): Boolean {
        val dueDay = bill.dueDate.toEpochDay()
        if (dao.sameStatementExists(bill.totalDue.minorUnits, dueDay, bill.cardHint)) return false
        val now = clock.millis()
        return dao.insertOrIgnore(
            BillReminderEntity(
                id = bill.id,
                bankName = bill.bankName,
                cardHint = bill.cardHint,
                totalDueMinor = bill.totalDue.minorUnits,
                minimumDueMinor = bill.minimumDue?.minorUnits,
                dueDateEpochDay = dueDay,
                sender = bill.sender,
                messageBody = bill.messageBody,
                receivedAt = bill.receivedAt.toEpochMilli(),
                status = BillStatus.PENDING.name,
                createdAt = now,
                updatedAt = now,
            ),
        ) != -1L
    }

    override suspend fun markPaid(id: String) = dao.updateStatus(id, BillStatus.PAID.name, clock.millis())

    override suspend fun dismiss(id: String) = dao.updateStatus(id, BillStatus.DISMISSED.name, clock.millis())
}
