package com.example.expensetracking.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.expensetracking.feature.dashboard.DashboardDestination
import com.example.expensetracking.feature.dashboard.dashboardScreen
import com.example.expensetracking.feature.review.ReviewDestination
import com.example.expensetracking.feature.review.reviewScreen
import com.example.expensetracking.feature.settings.AccountsDestination
import com.example.expensetracking.feature.settings.BudgetsDestination
import com.example.expensetracking.feature.settings.CategoriesDestination
import com.example.expensetracking.feature.settings.SettingsDestination
import com.example.expensetracking.feature.settings.settingsScreens
import com.example.expensetracking.feature.transactions.TransactionsDestination
import com.example.expensetracking.feature.transactions.navigateToTransactionEditor
import com.example.expensetracking.feature.transactions.transactionEditorScreen
import com.example.expensetracking.feature.transactions.transactionsScreen
import kotlin.reflect.KClass

private enum class TopLevelDestination(val route: Any, val routeClass: KClass<*>, val label: String, val icon: ImageVector) {
    OVERVIEW(DashboardDestination, DashboardDestination::class, "Overview", Icons.Filled.Home),
    TRANSACTIONS(TransactionsDestination, TransactionsDestination::class, "Transactions", Icons.AutoMirrored.Filled.List),
    REVIEW(ReviewDestination, ReviewDestination::class, "Review", Icons.Filled.Notifications),
    SETTINGS(SettingsDestination, SettingsDestination::class, "Settings", Icons.Filled.Settings),
}

@Composable
fun ExpenseApp(
    onLockNow: () -> Unit,
    deepLink: DeepLink?,
    onDeepLinkHandled: () -> Unit,
    modifier: Modifier = Modifier,
    appViewModel: AppViewModel = hiltViewModel(),
) {
    val navController = rememberNavController()
    val pendingReviewCount by appViewModel.pendingReviewCount.collectAsStateWithLifecycle()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    val currentTopLevel = TopLevelDestination.entries.firstOrNull { top ->
        destination?.hierarchy?.any { it.hasRoute(top.routeClass) } == true
    }

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (currentTopLevel != null) {
                NavigationBar {
                    TopLevelDestination.entries.forEach { top ->
                        NavigationBarItem(
                            selected = top == currentTopLevel,
                            onClick = { navController.navigateToTopLevel(top) },
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (top == TopLevelDestination.REVIEW && pendingReviewCount > 0) {
                                            Badge { Text(if (pendingReviewCount > 99) "99+" else pendingReviewCount.toString()) }
                                        }
                                    },
                                ) { Icon(top.icon, contentDescription = null) }
                            },
                            label = { Text(top.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = DashboardDestination,
            modifier = Modifier
                .padding(padding)
                .consumeWindowInsets(padding),
        ) {
            dashboardScreen(
                onAddTransaction = { navController.navigateToTransactionEditor() },
                onTransactionClick = { navController.navigateToTransactionEditor(it) },
                onSeeAllTransactions = { navController.navigateToTopLevel(TopLevelDestination.TRANSACTIONS) },
                onAddFromRecurring = { navController.navigateToTransactionEditor(copyFromId = it) },
                onOpenReview = { navController.navigateToTopLevel(TopLevelDestination.REVIEW) },
                onManageBudgets = { navController.navigate(BudgetsDestination) },
            )
            transactionsScreen(
                onAddTransaction = { navController.navigateToTransactionEditor() },
                onTransactionClick = { navController.navigateToTransactionEditor(it) },
            )
            transactionEditorScreen(onDone = { navController.popBackStack() })
            reviewScreen(
                onAddDetected = { navController.navigateToTransactionEditor(detectedId = it) },
                onOpenSettings = { navController.navigateToTopLevel(TopLevelDestination.SETTINGS) },
            )
            settingsScreens(
                onManageAccounts = { navController.navigate(AccountsDestination) },
                onManageCategories = { navController.navigate(CategoriesDestination) },
                onOpen = { destination -> navController.navigate(destination) },
                onLockNow = onLockNow,
                onBack = { navController.popBackStack() },
            )
        }
        HandleDeepLink(navController, deepLink, onDeepLinkHandled)
    }
}

@Composable
private fun HandleDeepLink(navController: NavHostController, deepLink: DeepLink?, onHandled: () -> Unit) {
    LaunchedEffect(deepLink) {
        when (deepLink) {
            null -> return@LaunchedEffect
            DeepLink.Review -> navController.navigateToTopLevel(TopLevelDestination.REVIEW)
            is DeepLink.AddDetected -> {
                navController.navigateToTopLevel(TopLevelDestination.REVIEW)
                navController.navigateToTransactionEditor(detectedId = deepLink.detectedId)
            }
            DeepLink.NewEntry -> navController.navigateToTransactionEditor()
            is DeepLink.CopyTransaction -> navController.navigateToTransactionEditor(copyFromId = deepLink.transactionId)
            DeepLink.Overview -> navController.navigateToTopLevel(TopLevelDestination.OVERVIEW)
            DeepLink.Budgets -> {
                navController.navigateToTopLevel(TopLevelDestination.SETTINGS)
                navController.navigate(BudgetsDestination)
            }
        }
        onHandled()
    }
}

private fun NavHostController.navigateToTopLevel(top: TopLevelDestination) {
    navigate(top.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
