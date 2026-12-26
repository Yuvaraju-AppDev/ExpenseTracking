package com.example.expensetracking.core.domain.usecase

import com.example.expensetracking.core.domain.repository.TransactionRepository
import com.example.expensetracking.core.model.MonthlySummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.YearMonth
import javax.inject.Inject

class ObserveMonthlySummaryUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
) {
    operator fun invoke(month: YearMonth): Flow<MonthlySummary> =
        transactionRepository
            .observeTransactions(from = month.atDay(1), to = month.atEndOfMonth())
            .map { MonthlySummaryCalculator.calculate(month, it) }
}
