package com.nijika21.yourmoney.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.Dp

/**
 * Centralized motion physics tokens (`docs/DESIGN.md` Law #12).
 * Tight, mechanical, spring-first — never floaty or sluggish.
 */
object YourMoneyMotion {
    const val PRESS_DOWN_MS = 40
    const val COLOR_MS = 180
    const val SHEET_SWAP_MS = 200
    const val ROUTE_ENTER_MS = 260
    const val ROUTE_EXIT_MS = 220

    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)

    /** Crisp bottom-out when pressing a tactile keycap button. */
    val pressDownDp: TweenSpec<Dp> = tween(
        durationMillis = PRESS_DOWN_MS,
        easing = FastOutLinearInEasing,
    )

    /** Snappy mechanical spring return when releasing a tactile keycap button. */
    val keycapReboundDp: SpringSpec<Dp> = spring(
        dampingRatio = 0.58f,
        stiffness = 900f,
    )

    /** Stiff non-bouncy spring for flat controls and height transitions. */
    val snappySpringFloat: SpringSpec<Float> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessHigh,
    )

    /** Smooth sliding thumb spring for SegmentedControl / Minitrack. */
    val trackSpringFloat: SpringSpec<Float> = spring(
        dampingRatio = 0.82f,
        stiffness = 520f,
    )

    /** Playful one-shot micro-physics impulse for bottom nav icon selection. */
    val navIconSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.55f,
        stiffness = 460f,
    )

    /** Per-digit rolling odometer spring for hero balance updates. */
    val odometerSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.85f,
        stiffness = 420f,
    )
}
