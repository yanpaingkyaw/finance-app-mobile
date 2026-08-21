package com.ypk.financetracker.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ypk.financetracker.R
import com.ypk.financetracker.ui.budgets.BudgetsScreen
import com.ypk.financetracker.ui.categories.CategoriesScreen
import com.ypk.financetracker.ui.dashboard.DashboardScreen
import com.ypk.financetracker.ui.reports.ReportsScreen
import com.ypk.financetracker.ui.settings.SettingsScreen
import com.ypk.financetracker.ui.theme.FinanceTheme
import com.ypk.financetracker.ui.transactions.TransactionEditSheet
import com.ypk.financetracker.ui.transactions.TransactionsScreen
import kotlinx.coroutines.launch

@Composable
fun AppNavHost() {
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(
        initialPage = 0,
        pageCount = { BottomNavDestinations.size },
    )
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showAddTransaction by remember { mutableStateOf(false) }

    val selectedRoute = BottomNavDestinations[pagerState.currentPage]
    val isDashboard = selectedRoute == Dashboard
    val isTransactions = selectedRoute == Transactions

    val title = when {
        showSettings -> stringResource(R.string.nav_settings)
        isDashboard -> stringResource(R.string.nav_home)
        isTransactions -> stringResource(R.string.nav_transactions)
        selectedRoute == Categories -> stringResource(R.string.nav_categories)
        selectedRoute == Budgets -> stringResource(R.string.nav_budgets)
        selectedRoute == Reports -> stringResource(R.string.nav_reports)
        else -> stringResource(R.string.app_name)
    }

    val showFab = !showSettings && (isDashboard || isTransactions)

    if (showSettings) {
        BackHandler { showSettings = false }
    }

    AppScaffold(
        topBar = TopBarState(
            title = title,
            showSettings = !showSettings,
        ),
        selectedRoute = if (showSettings) null else selectedRoute,
        onNavigate = { route ->
            showSettings = false
            val index = BottomNavDestinations.indexOf(route)
            if (index >= 0) {
                scope.launch { pagerState.animateScrollToPage(index) }
            }
        },
        onOpenSettings = { showSettings = true },
        floatingActionButton = {
            if (showFab) {
                FloatingActionButton(
                    onClick = { showAddTransaction = true },
                    containerColor = FinanceTheme.semantic.accent,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = stringResource(R.string.action_add_transaction),
                    )
                }
            }
        },
    ) { padding ->
        if (showSettings) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                SettingsScreen(onBack = { showSettings = false })
            }
        } else {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                beyondViewportPageCount = 1,
                key = { page -> BottomNavDestinations[page]::class.simpleName.orEmpty() },
            ) { page ->
                when (BottomNavDestinations[page]) {
                    Dashboard -> DashboardScreen(
                        onEditBudget = {
                            val budgetsIndex = BottomNavDestinations.indexOf(Budgets)
                            if (budgetsIndex >= 0) {
                                scope.launch { pagerState.animateScrollToPage(budgetsIndex) }
                            }
                        },
                        onAddTransaction = { showAddTransaction = true },
                    )
                    Transactions -> TransactionsScreen()
                    Categories -> CategoriesScreen()
                    Budgets -> BudgetsScreen()
                    Reports -> ReportsScreen()
                    else -> Unit
                }
            }
        }
    }

    if (showAddTransaction) {
        TransactionEditSheet(
            transactionId = null,
            onDismiss = { showAddTransaction = false },
        )
    }
}
