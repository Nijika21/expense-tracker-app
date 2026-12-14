package com.nijika21.yourmoney.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.Dp

/**
 * Centralized motion physics tokens (`docs/DESIGN.md` Law #12).
 * Smooth, tactile, spring-first — paced so every transition is clearly readable
 * without feeling rushed or sluggish.
 */
object YourMoneyMotion {
    const val PRESS_DOWN_MS = 85
    const val COLOR_MS = 280
    const val SHEET_SWAP_MS = 300
    const val ROUTE_ENTER_MS = 380
    const val ROUTE_EXIT_MS = 300
    const val MODAL_ENTER_MS = 380
    const val MODAL_EXIT_MS = 280

    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)

    /** Deliberate bottom-out when pressing a tactile keycap button. */
    val pressDownDp: TweenSpec<Dp> = tween(
        durationMillis = PRESS_DOWN_MS,
        easing = FastOutLinearInEasing,
    )

    /** Tactile spring return when releasing a keycap button. */
    val keycapReboundDp: SpringSpec<Dp> = spring(
        dampingRatio = 0.62f,
        stiffness = 340f,
    )

    /** Smooth non-bouncy spring for flat controls and chevron rotations. */
    val snappySpringFloat: SpringSpec<Float> = spring(
        dampingRatio = 0.86f,
        stiffness = 280f,
    )

    /** Silky sliding thumb spring for SlidingTrack. */
    val trackSpringFloat: SpringSpec<Float> = spring(
        dampingRatio = 0.82f,
        stiffness = 260f,
    )

    /** Expressive one-shot micro-physics impulse for bottom nav icon morphs. */
    val navIconSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.60f,
        stiffness = 220f,
    )

    /** Smooth per-digit rolling odometer spring for balance updates. */
    val odometerSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.84f,
        stiffness = 180f,
    )

    /** Smooth horizontal tab switch spring for HorizontalPager tap transitions. */
    val pagerTabSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.88f,
        stiffness = 240f,
    )
}
