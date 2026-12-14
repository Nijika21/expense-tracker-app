package com.nijika21.yourmoney.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * Concentric radius system (`docs/DESIGN.md` Law #5): `R_inner = max(0, R_outer - padding)`.
 *
 * Strictly 5 radii (`8, 12, 16, 24, 28` dp) plus `CircleShape`:
 * - `sheet` (28 top) / `dialog` (28 all 4 corners) - 16 pad -> `controlCompact` (12)
 * - `card` (24) - 0 pad -> `cardTop` / `cardBottom` (24)
 * - `card` (24) - 12 pad -> `controlCompact` (12)
 * - `minitrack` (12) - 4 pad -> `pillInner` (8)
 * - `segmentTrack` (16) - 4 pad -> `controlCompact` (12)
 */
@Immutable
data class YourMoneyShapes(
    val pillInner: Shape = RoundedCornerShape(8.dp),
    val controlCompact: Shape = RoundedCornerShape(12.dp),
    val control: Shape = RoundedCornerShape(16.dp),
    val card: Shape = RoundedCornerShape(24.dp),
    val cardTop: Shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    val cardBottom: Shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
    val sheet: Shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    val dialog: Shape = RoundedCornerShape(28.dp),
    val chip: Shape = CircleShape,

    // Semantic aliases mapped onto the 5 concentric radii
    val cardSmall: Shape = RoundedCornerShape(12.dp),
    val field: Shape = RoundedCornerShape(12.dp),
    val minitrack: Shape = RoundedCornerShape(12.dp),
    val segmentPill: Shape = RoundedCornerShape(12.dp),
    val button: Shape = RoundedCornerShape(16.dp),
    val ctaLime: Shape = RoundedCornerShape(16.dp),
    val segmentTrack: Shape = RoundedCornerShape(16.dp),
    val cardList: Shape = RoundedCornerShape(24.dp),
    val cardWallet: Shape = RoundedCornerShape(24.dp),
)

val YourMoneyDefaultShapes = YourMoneyShapes()
