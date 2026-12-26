package com.example.expensetracking.feature.dashboard

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data object DashboardDestination

fun NavGraphBuilder.dashboardScreen(
    onAddTransaction: () -> Unit,
    onTransactionClick: (String) -> Unit,
    onSeeAllTransactions: () -> Unit,
    onAddFromRecurring: (lastTransactionId: String) -> Unit,
    onOpenReview: () -> Unit,
    onManageBudgets: () -> Unit,
) {
    composable<DashboardDestination> {
        DashboardRoute(
            onAddTransaction = onAddTransaction,
            onTransactionClick = onTransactionClick,
            onSeeAllTransactions = onSeeAllTransactions,
            onAddFromRecurring = onAddFromRecurring,
            onOpenReview = onOpenReview,
            onManageBudgets = onManageBudgets,
        )
    }
}
