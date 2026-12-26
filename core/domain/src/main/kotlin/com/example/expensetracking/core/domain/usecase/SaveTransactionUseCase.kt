package com.example.expensetracking.core.domain.usecase

import com.example.expensetracking.core.domain.repository.TransactionInput
import com.example.expensetracking.core.domain.repository.TransactionRepository
import com.example.expensetracking.core.domain.repository.UserPreferencesRepository
import com.example.expensetracking.core.model.Money
import com.example.expensetracking.core.model.TRANSFER_CATEGORY_ID
import com.example.expensetracking.core.model.TransactionKind
import java.time.LocalDate
import javax.inject.Inject

/** Validates a transaction form and persists it. */
class SaveTransactionUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val preferencesRepository: UserPreferencesRepository,
) {
    suspend operator fun invoke(
        id: String?,
        amountText: String,
        kind: TransactionKind,
        accountId: String?,
        categoryId: String?,
        date: LocalDate,
        note: String,
        toAccountId: String? = null,
        refundOfId: String? = null,
    ): SaveTransactionResult {
        val isTransfer = kind == TransactionKind.TRANSFER
        val errors = buildSet {
            val amount = Money.parseOrNull(amountText)
            if (amount == null || !amount.isPositive) add(TransactionFormError.INVALID_AMOUNT)
            if (accountId == null) add(TransactionFormError.MISSING_ACCOUNT)
            if (isTransfer) {
                if (toAccountId == null) add(TransactionFormError.MISSING_TO_ACCOUNT)
                else if (toAccountId == accountId) add(TransactionFormError.SAME_ACCOUNT)
            } else if (categoryId == null) {
                add(TransactionFormError.MISSING_CATEGORY)
            }
            if (note.length > MAX_NOTE_LENGTH) add(TransactionFormError.NOTE_TOO_LONG)
        }
        if (errors.isNotEmpty()) return SaveTransactionResult.Invalid(errors)

        val savedId = transactionRepository.save(
            TransactionInput(
                id = id,
                amount = Money.parseOrNull(amountText)!!,
                kind = kind,
                accountId = accountId!!,
                categoryId = if (isTransfer) TRANSFER_CATEGORY_ID else categoryId!!,
                date = date,
                note = note.trim(),
                toAccountId = toAccountId.takeIf { isTransfer },
                refundOfId = refundOfId.takeIf { kind == TransactionKind.INCOME },
            ),
        )
        preferencesRepository.setLastUsedAccount(accountId)
        return SaveTransactionResult.Saved(savedId)
    }

    companion object {
        const val MAX_NOTE_LENGTH = 120
    }
}

sealed interface SaveTransactionResult {
    data class Saved(val id: String) : SaveTransactionResult
    data class Invalid(val errors: Set<TransactionFormError>) : SaveTransactionResult
}

enum class TransactionFormError {
    INVALID_AMOUNT,
    MISSING_ACCOUNT,
    MISSING_CATEGORY,
    MISSING_TO_ACCOUNT,
    SAME_ACCOUNT,
    NOTE_TOO_LONG,
}
