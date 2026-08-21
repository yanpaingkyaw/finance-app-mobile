package com.ypk.financetracker.ui.navigation

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.ypk.financetracker.R

data class TopBarState(
    val title: String,
    val showSettings: Boolean = true,
    val actions: @Composable () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppScaffold(
    topBar: TopBarState,
    selectedRoute: Any?,
    onNavigate: (Any) -> Unit,
    onOpenSettings: () -> Unit,
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(topBar.title) },
                actions = {
                    topBar.actions()
                    if (topBar.showSettings) {
                        IconButton(onClick = onOpenSettings) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = stringResource(R.string.nav_settings),
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                BottomNavItems.forEach { item ->
                    val selected = selectedRoute == item.route
                    NavigationBarItem(
                        selected = selected,
                        onClick = { onNavigate(item.route) },
                        icon = {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = stringResource(item.labelRes),
                            )
                        },
                        label = { Text(stringResource(item.labelRes)) },
                    )
                }
            }
        },
        floatingActionButton = floatingActionButton,
        content = content,
    )
}

private data class BottomNavItem(
    val route: Any,
    val labelRes: Int,
    val icon: ImageVector,
)

private val BottomNavItems = listOf(
    BottomNavItem(Dashboard, R.string.nav_home, Icons.Outlined.Home),
    BottomNavItem(Transactions, R.string.nav_transactions, Icons.Outlined.ReceiptLong),
    BottomNavItem(Categories, R.string.nav_categories, Icons.Outlined.Category),
    BottomNavItem(Budgets, R.string.nav_budgets, Icons.Outlined.AccountBalanceWallet),
    BottomNavItem(Reports, R.string.nav_reports, Icons.Outlined.Assessment),
)
