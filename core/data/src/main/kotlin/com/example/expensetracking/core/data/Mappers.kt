package com.example.expensetracking.core.data

import com.example.expensetracking.core.database.entity.AccountEntity
import com.example.expensetracking.core.database.entity.BillReminderEntity
import com.example.expensetracking.core.database.entity.CategoryEntity
import com.example.expensetracking.core.database.entity.DetectedTransactionEntity
import com.example.expensetracking.core.database.entity.TransactionWithRelations
import com.example.expensetracking.core.model.Account
import com.example.expensetracking.core.model.AccountType
import com.example.expensetracking.core.model.BillReminder
import com.example.expensetracking.core.model.BillStatus
import com.example.expensetracking.core.model.Category
import com.example.expensetracking.core.model.DetectedTransaction
import com.example.expensetracking.core.model.DetectionStatus
import com.example.expensetracking.core.model.Money
import com.example.expensetracking.core.model.PaymentChannel
import com.example.expensetracking.core.model.Transaction
import com.example.expensetracking.core.model.TransactionKind
import java.time.Instant
import java.time.LocalDate

internal fun AccountEntity.toModel() = Account(
    id = id,
    name = name,
    type = AccountType.entries.firstOrNull { it.name == type } ?: AccountType.BANK,
    emoji = emoji,
    lastFourDigits = lastFourDigits,
    isArchived = isArchived,
)

internal fun CategoryEntity.toModel() = Category(
    id = id,
    name = name,
    emoji = emoji,
    colorArgb = colorArgb,
    kind = TransactionKind.entries.firstOrNull { it.name == kind } ?: TransactionKind.EXPENSE,
    isArchived = isArchived,
)

internal fun TransactionWithRelations.toModel() = Transaction(
    id = transaction.id,
    amount = Money(transaction.amountMinor),
    kind = TransactionKind.entries.firstOrNull { it.name == transaction.kind } ?: TransactionKind.EXPENSE,
    account = account.toModel(),
    category = category.toModel(),
    date = LocalDate.ofEpochDay(transaction.dateEpochDay),
    note = transaction.note,
    createdAt = Instant.ofEpochMilli(transaction.createdAt),
    updatedAt = Instant.ofEpochMilli(transaction.updatedAt),
    toAccount = toAccount?.toModel(),
    refundOfId = transaction.refundOfId,
)

internal fun DetectedTransactionEntity.toModel() = DetectedTransaction(
    id = id,
    amount = Money(amountMinor),
    kind = TransactionKind.entries.firstOrNull { it.name == kind } ?: TransactionKind.EXPENSE,
    merchant = merchant,
    bankName = bankName,
    accountHint = accountHint,
    channel = PaymentChannel.entries.firstOrNull { it.name == channel } ?: PaymentChannel.OTHER,
    referenceNumber = referenceNumber,
    availableBalance = availableBalanceMinor?.let(::Money),
    sender = sender,
    messageBody = messageBody,
    receivedAt = Instant.ofEpochMilli(receivedAt),
    suggestedAccountId = suggestedAccountId,
    suggestedCategoryId = suggestedCategoryId,
    suggestedToAccountId = suggestedToAccountId,
    suggestedRefundOfId = suggestedRefundOfId,
    sourceApp = sourceApp,
    possibleDuplicate = possibleDuplicate,
    status = DetectionStatus.entries.firstOrNull { it.name == status } ?: DetectionStatus.PENDING,
)

internal fun DetectedTransaction.toEntity(now: Long) = DetectedTransactionEntity(
    id = id,
    amountMinor = amount.minorUnits,
    kind = kind.name,
    merchant = merchant,
    bankName = bankName,
    accountHint = accountHint,
    channel = channel.name,
    referenceNumber = referenceNumber,
    availableBalanceMinor = availableBalance?.minorUnits,
    sender = sender,
    messageBody = messageBody,
    receivedAt = receivedAt.toEpochMilli(),
    suggestedAccountId = suggestedAccountId,
    suggestedCategoryId = suggestedCategoryId,
    possibleDuplicate = possibleDuplicate,
    status = status.name,
    transactionId = null,
    createdAt = now,
    updatedAt = now,
    suggestedToAccountId = suggestedToAccountId,
    suggestedRefundOfId = suggestedRefundOfId,
    sourceApp = sourceApp,
)

internal fun BillReminderEntity.toModel() = BillReminder(
    id = id,
    bankName = bankName,
    cardHint = cardHint,
    totalDue = Money(totalDueMinor),
    minimumDue = minimumDueMinor?.let(::Money),
    dueDate = LocalDate.ofEpochDay(dueDateEpochDay),
    sender = sender,
    messageBody = messageBody,
    receivedAt = Instant.ofEpochMilli(receivedAt),
    status = BillStatus.entries.firstOrNull { it.name == status } ?: BillStatus.PENDING,
)
