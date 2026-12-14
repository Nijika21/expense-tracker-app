package com.nijika21.yourmoney.ui.icons

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.nijika21.yourmoney.ui.theme.YourMoneyMotion
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme
import kotlin.math.sin

/**
 * Custom animated Bottom Nav icons (`docs/DESIGN.md` Law #8 & #9).
 *
 * Shared 24u optical grid (`1.9u` stroke, round cap/join). Each icon runs a
 * one-shot spring impulse on selection (zero idle invalidations) paired with a
 * soft duotone fill-morph (`accentLime @ 16%`) so icon-only tabs read clearly.
 */
@Composable
private fun rememberSelectionImpulse(selected: Boolean): Float {
    val impulse = remember { Animatable(if (selected) 1f else 0f) }
    LaunchedEffect(selected) {
        if (selected) {
            impulse.snapTo(0f)
            impulse.animateTo(1f, YourMoneyMotion.navIconSpring)
        } else {
            impulse.animateTo(0f, tween(YourMoneyMotion.COLOR_MS))
        }
    }
    return impulse.value
}

@Composable
private fun rememberTabTint(selected: Boolean): Pair<Color, Float> {
    val colors = YourMoneyTheme.colors
    val tint by animateColorAsState(
        targetValue = if (selected) colors.accentLime else colors.textSecondary,
        animationSpec = tween(YourMoneyMotion.COLOR_MS),
        label = "navTint",
    )
    val fillAlpha by animateFloatAsState(
        targetValue = if (selected) 0.16f else 0f,
        animationSpec = tween(YourMoneyMotion.COLOR_MS),
        label = "navFillAlpha",
    )
    return tint to fillAlpha
}

/**
 * Rounded single-path house (no overlapping floor seam).
 * On select: roof lifts slightly with spring settle + inner door arch pops up.
 */
@Composable
fun AnimatedHomeIcon(
    selected: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
) {
    val (tint, fillAlpha) = rememberTabTint(selected)
    val impulse = rememberSelectionImpulse(selected)
    val housePath = remember { Path() }
    val doorPath = remember { Path() }

    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val stroke = Stroke(width = 1.9f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val peak = sin((impulse * Math.PI).toFloat().coerceIn(0f, Math.PI.toFloat()))
        val roofLift = -1.2f * u * peak

        housePath.reset()
        housePath.moveTo(4.2f * u, 11.2f * u + roofLift)
        housePath.lineTo(11.1f * u, 4.9f * u + roofLift)
        housePath.quadraticTo(12f * u, 4.1f * u + roofLift, 12.9f * u, 4.9f * u + roofLift)
        housePath.lineTo(19.8f * u, 11.2f * u + roofLift)
        housePath.lineTo(19.8f * u, 18.2f * u)
        housePath.quadraticTo(19.8f * u, 20f * u, 18f * u, 20f * u)
        housePath.lineTo(6f * u, 20f * u)
        housePath.quadraticTo(4.2f * u, 20f * u, 4.2f * u, 18.2f * u)
        housePath.close()

        if (fillAlpha > 0.005f) {
            drawPath(housePath, tint.copy(alpha = fillAlpha))
        }
        drawPath(housePath, tint, style = stroke)

        val doorScale = lerp(0.7f, 1f, impulse.coerceIn(0f, 1f))
        val doorTop = lerp(19.4f, 14.2f, doorScale) * u
        doorPath.reset()
        doorPath.moveTo(9.8f * u, 19.6f * u)
        doorPath.lineTo(9.8f * u, doorTop + 1.2f * u)
        doorPath.quadraticTo(9.8f * u, doorTop, 11f * u, doorTop)
        doorPath.lineTo(13f * u, doorTop)
        doorPath.quadraticTo(14.2f * u, doorTop, 14.2f * u, doorTop + 1.2f * u)
        doorPath.lineTo(14.2f * u, 19.6f * u)
        drawPath(doorPath, tint, style = stroke)
    }
}

/**
 * Optical `r = 9u` clock circle with asymmetric hour/minute hands.
 * On select: minute hand sweeps 360° while hour hand nudges 30° and settles.
 */
@Composable
fun AnimatedRiwayatIcon(
    selected: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
) {
    val (tint, fillAlpha) = rememberTabTint(selected)
    val impulse = rememberSelectionImpulse(selected)

    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val center = Offset(12f * u, 12f * u)
        val radius = 8.6f * u
        val stroke = Stroke(width = 1.9f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)

        if (fillAlpha > 0.005f) {
            drawCircle(color = tint.copy(alpha = fillAlpha), radius = radius, center = center)
        }
        drawCircle(color = tint, radius = radius, center = center, style = stroke)

        val minuteSweep = if (selected) 360f * impulse else 0f
        val hourNudge = if (selected) 30f * (1f - impulse) else 0f

        rotate(degrees = minuteSweep, pivot = center) {
            drawLine(
                color = tint,
                start = center,
                end = Offset(12f * u, 7.2f * u),
                strokeWidth = 1.9f * u,
                cap = StrokeCap.Round,
            )
        }
        rotate(degrees = hourNudge, pivot = center) {
            drawLine(
                color = tint,
                start = center,
                end = Offset(15.6f * u, 13.6f * u),
                strokeWidth = 1.9f * u,
                cap = StrokeCap.Round,
            )
        }
    }
}

/**
 * True bifold wallet: rounded body, tucked non-overlapping top flap, right clasp pocket.
 * On select: top spine tilts open slightly and a coin arc peeks up and drops back in.
 */
@Composable
fun AnimatedDompetIcon(
    selected: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
) {
    val (tint, fillAlpha) = rememberTabTint(selected)
    val impulse = rememberSelectionImpulse(selected)
    val flapPath = remember { Path() }
    val claspPath = remember { Path() }

    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val stroke = Stroke(width = 1.9f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val peak = sin((impulse * Math.PI).toFloat().coerceIn(0f, Math.PI.toFloat()))

        // Peeking coin arc behind the top spine during selection impulse
        if (peak > 0.04f) {
            val coinLift = 2.6f * u * peak
            drawArc(
                color = tint.copy(alpha = peak.coerceIn(0f, 1f)),
                startAngle = 195f,
                sweepAngle = 150f,
                useCenter = false,
                topLeft = Offset(9.2f * u, 5.2f * u - coinLift),
                size = Size(5.6f * u, 5.6f * u),
                style = stroke,
            )
        }

        // Tucked top flap cleanly meeting the top edge without crossing into the body
        rotate(degrees = -7f * peak, pivot = Offset(4f * u, 7.8f * u)) {
            flapPath.reset()
            flapPath.moveTo(5.6f * u, 7.8f * u)
            flapPath.lineTo(15.4f * u, 4.9f * u)
            flapPath.quadraticTo(17.2f * u, 4.4f * u, 17.6f * u, 6.2f * u)
            flapPath.lineTo(18f * u, 7.8f * u)
            drawPath(flapPath, tint, style = stroke)
        }

        // Main rounded wallet body
        val bodyTopLeft = Offset(3.5f * u, 7.8f * u)
        val bodySize = Size(17f * u, 11.8f * u)
        val bodyRadius = CornerRadius(2.8f * u, 2.8f * u)
        if (fillAlpha > 0.005f) {
            drawRoundRect(
                color = tint.copy(alpha = fillAlpha),
                topLeft = bodyTopLeft,
                size = bodySize,
                cornerRadius = bodyRadius,
            )
        }
        drawRoundRect(
            color = tint,
            topLeft = bodyTopLeft,
            size = bodySize,
            cornerRadius = bodyRadius,
            style = stroke,
        )

        // Right-side clasp pocket
        claspPath.reset()
        claspPath.moveTo(20.5f * u, 11.7f * u)
        claspPath.lineTo(16.2f * u, 11.7f * u)
        claspPath.arcTo(
            rect = Rect(14.2f * u, 11.7f * u, 18.2f * u, 15.7f * u),
            startAngleDegrees = 270f,
            sweepAngleDegrees = -180f,
            forceMoveTo = false,
        )
        claspPath.lineTo(20.5f * u, 15.7f * u)
        drawPath(claspPath, tint, style = stroke)

        drawCircle(
            color = tint,
            radius = (1.15f + 0.35f * peak) * u,
            center = Offset(16.3f * u, 13.7f * u),
        )
    }
}

/**
 * Clean 2-track horizontal Sliders (replaces jagged AI sparkle).
 * On select: top & bottom knobs glide opposite directions with bouncy spring.
 */
@Composable
fun AnimatedLainnyaIcon(
    selected: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
) {
    val (tint, fillAlpha) = rememberTabTint(selected)
    val slide by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = YourMoneyMotion.navIconSpring,
        label = "slidersKnob",
    )

    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val stroke = Stroke(width = 1.9f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val knobR = 2.4f * u

        val topX = lerp(9.2f, 15.2f, slide) * u
        val botX = lerp(14.8f, 8.8f, slide) * u
        val topY = 8.4f * u
        val botY = 15.6f * u

        // Track 1 (split cleanly around knob)
        drawLine(tint, Offset(4f * u, topY), Offset(topX - knobR, topY), 1.9f * u, StrokeCap.Round)
        drawLine(tint, Offset(topX + knobR, topY), Offset(20f * u, topY), 1.9f * u, StrokeCap.Round)
        if (fillAlpha > 0.005f) {
            drawCircle(tint.copy(alpha = fillAlpha * 2f), knobR, Offset(topX, topY))
        }
        drawCircle(tint, knobR, Offset(topX, topY), style = stroke)

        // Track 2 (split cleanly around knob)
        drawLine(tint, Offset(4f * u, botY), Offset(botX - knobR, botY), 1.9f * u, StrokeCap.Round)
        drawLine(tint, Offset(botX + knobR, botY), Offset(20f * u, botY), 1.9f * u, StrokeCap.Round)
        if (fillAlpha > 0.005f) {
            drawCircle(tint.copy(alpha = fillAlpha * 2f), knobR, Offset(botX, botY))
        }
        drawCircle(tint, knobR, Offset(botX, botY), style = stroke)
    }
}

/** Raised center FAB `+` that smoothly rotates 45° into `×` when long-press menu opens. */
@Composable
fun AnimatedFabPlusIcon(
    menuOpen: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 26.dp,
) {
    val rotation by animateFloatAsState(
        targetValue = if (menuOpen) 45f else 0f,
        animationSpec = YourMoneyMotion.navIconSpring,
        label = "fabPlusRotation",
    )
    YmIcon(
        icon = YourMoneyIcons.Plus,
        tint = tint,
        size = size,
        modifier = modifier.graphicsLayer { rotationZ = rotation },
    )
}
