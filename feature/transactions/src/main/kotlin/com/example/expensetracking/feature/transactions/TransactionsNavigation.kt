package com.example.expensetracking.feature.transactions

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptions
import androidx.navigation.compose.composable
import com.example.expensetracking.feature.transactions.editor.TransactionEditorRoute
import com.example.expensetracking.feature.transactions.list.TransactionsRoute
import kotlinx.serialization.Serializable

@Serializable
data object TransactionsDestination

/**
 * [transactionId] null = add a new entry.
 * [detectedId] = pre-fill a new entry from a transaction detected in a bank SMS / UPI app.
 * [copyFromId] = pre-fill a new entry from an earlier one (a recurring payment that is due).
 */
@Serializable
data class TransactionEditorDestination(
    val transactionId: String? = null,
    val detectedId: String? = null,
    val copyFromId: String? = null,
)

fun NavController.navigateToTransactionEditor(
    transactionId: String? = null,
    detectedId: String? = null,
    copyFromId: String? = null,
    navOptions: NavOptions? = null,
) = navigate(TransactionEditorDestination(transactionId, detectedId, copyFromId), navOptions)

fun NavGraphBuilder.transactionsScreen(
    onAddTransaction: () -> Unit,
    onTransactionClick: (String) -> Unit,
) {
    composable<TransactionsDestination> {
        TransactionsRoute(onAddTransaction = onAddTransaction, onTransactionClick = onTransactionClick)
    }
}

fun NavGraphBuilder.transactionEditorScreen(onDone: () -> Unit) {
    composable<TransactionEditorDestination> {
        TransactionEditorRoute(onDone = onDone)
    }
}
