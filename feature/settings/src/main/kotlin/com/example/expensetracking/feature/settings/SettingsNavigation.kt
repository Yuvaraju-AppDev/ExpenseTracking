package com.example.expensetracking.feature.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.example.expensetracking.feature.settings.accounts.AccountsRoute
import com.example.expensetracking.feature.settings.backup.BackupRoute
import com.example.expensetracking.feature.settings.budgets.BudgetsRoute
import com.example.expensetracking.feature.settings.recurring.RecurringRoute
import com.example.expensetracking.feature.settings.categories.CategoriesRoute
import kotlinx.serialization.Serializable

@Serializable
data object SettingsDestination

@Serializable
data object AccountsDestination

@Serializable
data object CategoriesDestination

@Serializable
data object BudgetsDestination

@Serializable
data object RecurringDestination

@Serializable
data object BackupDestination

fun NavGraphBuilder.settingsScreens(
    onManageAccounts: () -> Unit,
    onManageCategories: () -> Unit,
    onOpen: (Any) -> Unit,
    onLockNow: () -> Unit,
    onBack: () -> Unit,
) {
    composable<SettingsDestination> {
        SettingsRoute(
            onManageAccounts = onManageAccounts,
            onManageCategories = onManageCategories,
            onManageBudgets = { onOpen(BudgetsDestination) },
            onRecurring = { onOpen(RecurringDestination) },
            onBackup = { onOpen(BackupDestination) },
            onLockNow = onLockNow,
        )
    }
    composable<AccountsDestination> { AccountsRoute(onBack = onBack) }
    composable<CategoriesDestination> { CategoriesRoute(onBack = onBack) }
    composable<BudgetsDestination> { BudgetsRoute(onBack = onBack) }
    composable<RecurringDestination> { RecurringRoute(onBack = onBack) }
    composable<BackupDestination> { BackupRoute(onBack = onBack) }
}

@Composable
internal fun BackButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
    }
}
