package com.nijika21.yourmoney.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Strict 4dp spatial grid (`docs/DESIGN.md` Law #1 & Law #3).
 * Every dimension is a multiple of 4.dp except `hairline = 1.dp`.
 */
@Immutable
data class YourMoneyDimens(
    val hairline: Dp = 1.dp,

    // 4dp grid spacing scale
    val gapXs: Dp = 4.dp,
    val gapS: Dp = 8.dp,        // intra-group: SectionHeader -> card, label -> field
    val gapM: Dp = 12.dp,       // sibling: row vertical pad, button-to-button gap
    val cardPadding: Dp = 16.dp, // container cushion: cards, buttons, sheets
    val screenPadding: Dp = 20.dp, // outer screen gutter (snapped to 4dp grid)
    val gapL: Dp = 24.dp,       // inter-section: strict 3:1 ratio over gapS (8dp)
    val gapXl: Dp = 32.dp,      // hero breathing room & bottom scroll clearance

    // Component metrics
    val touchTarget: Dp = 48.dp,
    val rowMinHeight: Dp = 56.dp,
    val iconSize: Dp = 24.dp,
    val dotSize: Dp = 8.dp,
    val navHeight: Dp = 56.dp,
    val fabSize: Dp = 56.dp,
)

val YourMoneyDefaultDimens = YourMoneyDimens()
