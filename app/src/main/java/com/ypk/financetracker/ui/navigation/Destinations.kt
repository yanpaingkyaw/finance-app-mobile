package com.ypk.financetracker.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object Dashboard

@Serializable
data object Transactions

@Serializable
data object Categories

@Serializable
data object Budgets

@Serializable
data object Reports

@Serializable
data object Settings

val BottomNavDestinations = listOf(
    Dashboard,
    Transactions,
    Categories,
    Budgets,
    Reports,
)
