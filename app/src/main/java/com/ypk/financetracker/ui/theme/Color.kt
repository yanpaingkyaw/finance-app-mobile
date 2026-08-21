package com.ypk.financetracker.ui.theme

import androidx.compose.ui.graphics.Color

val BgDark = Color(0xFF0E1311)
val ElevatedDark = Color(0xFF141B18)
val AccentMint = Color(0xFF35D6AB)
val ExpenseRose = Color(0xFFE57373)
val IncomeMint = Color(0xFF35D6AB)
val WarningAmber = Color(0xFFFFB74D)
val ActionRose = Color(0xFFEF5350)

val BgLight = Color(0xFFF5F7F6)
val ElevatedLight = Color(0xFFFFFFFF)
val OnBgDark = Color(0xFFE8EEEB)
val OnBgLight = Color(0xFF1A211E)
val OutlineDark = Color(0xFF2A3530)
val OutlineLight = Color(0xFFC5D0CB)

data class SemanticColors(
    val expense: Color,
    val income: Color,
    val warning: Color,
    val action: Color,
    val accent: Color,
    val elevated: Color,
)

val DarkSemanticColors = SemanticColors(
    expense = ExpenseRose,
    income = IncomeMint,
    warning = WarningAmber,
    action = ActionRose,
    accent = AccentMint,
    elevated = ElevatedDark,
)

val LightSemanticColors = SemanticColors(
    expense = ExpenseRose,
    income = IncomeMint,
    warning = WarningAmber,
    action = ActionRose,
    accent = AccentMint,
    elevated = ElevatedLight,
)
