package com.nijika21.yourmoney.ui.icons

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.nijika21.yourmoney.ui.theme.YourMoneyMotion
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme
import kotlin.math.sin

/** One-shot spring impulse on tab selection; skips initial cold-start mount. */
@Composable
private fun rememberSelectionImpulse(selected: Boolean): State<Float> {
    val impulse = remember { Animatable(if (selected) 1f else 0f) }
    val firstRun = remember { booleanArrayOf(true) }
    LaunchedEffect(selected) {
        if (firstRun[0]) {
            firstRun[0] = false
            return@LaunchedEffect
        }
        if (selected) {
            impulse.snapTo(0f)
            impulse.animateTo(1f, YourMoneyMotion.navIconSpring)
        } else {
            impulse.animateTo(0f, tween(YourMoneyMotion.COLOR_MS))
        }
    }
    return impulse.asState()
}

@Composable
private fun rememberTabTint(selected: Boolean): Pair<State<Color>, State<Float>> {
    val colors = YourMoneyTheme.colors
    val tint = animateColorAsState(
        targetValue = if (selected) colors.accentLime else colors.textSecondary,
        animationSpec = tween(YourMoneyMotion.COLOR_MS),
        label = "navTint",
    )
    val fillAlpha = animateFloatAsState(
        targetValue = if (selected) 0.16f else 0f,
        animationSpec = tween(YourMoneyMotion.COLOR_MS),
        label = "navFillAlpha",
    )
    return tint to fillAlpha
}

@Composable
private fun rememberIconStroke(size: Dp): Stroke {
    val density = LocalDensity.current
    return remember(size, density) {
        val u = with(density) { size.toPx() } / 24f
        Stroke(width = 1.9f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    }
}

/** Rounded house icon whose roof lifts and door arch pops on selection. */
@Composable
fun AnimatedHomeIcon(
    selected: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
) {
    val (tintState, fillAlphaState) = rememberTabTint(selected)
    val impulseState = rememberSelectionImpulse(selected)
    val stroke = rememberIconStroke(size)
    val housePath = remember { Path() }
    val doorPath = remember { Path() }

    Canvas(modifier.size(size)) {
        val tint = tintState.value
        val fillAlpha = fillAlphaState.value
        val impulse = impulseState.value
        val u = this.size.minDimension / 24f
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

/** Clock icon whose minute hand sweeps 360° while hour hand nudges on selection. */
@Composable
fun AnimatedRiwayatIcon(
    selected: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
) {
    val (tintState, fillAlphaState) = rememberTabTint(selected)
    val impulseState = rememberSelectionImpulse(selected)
    val stroke = rememberIconStroke(size)

    Canvas(modifier.size(size)) {
        val tint = tintState.value
        val fillAlpha = fillAlphaState.value
        val impulse = impulseState.value
        val u = this.size.minDimension / 24f
        val center = Offset(12f * u, 12f * u)
        val radius = 8.6f * u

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

/** Bifold wallet icon whose top flap tilts and coin peeks on selection. */
@Composable
fun AnimatedDompetIcon(
    selected: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
) {
    val (tintState, fillAlphaState) = rememberTabTint(selected)
    val impulseState = rememberSelectionImpulse(selected)
    val stroke = rememberIconStroke(size)
    val flapPath = remember { Path() }
    val claspPath = remember { Path() }

    Canvas(modifier.size(size)) {
        val tint = tintState.value
        val fillAlpha = fillAlphaState.value
        val impulse = impulseState.value
        val u = this.size.minDimension / 24f
        val peak = sin((impulse * Math.PI).toFloat().coerceIn(0f, Math.PI.toFloat()))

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

        rotate(degrees = -7f * peak, pivot = Offset(4f * u, 7.8f * u)) {
            flapPath.reset()
            flapPath.moveTo(5.6f * u, 7.8f * u)
            flapPath.lineTo(15.4f * u, 4.9f * u)
            flapPath.quadraticTo(17.2f * u, 4.4f * u, 17.6f * u, 6.2f * u)
            flapPath.lineTo(18f * u, 7.8f * u)
            drawPath(flapPath, tint, style = stroke)
        }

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

/** Two-track sliders icon whose knobs glide in opposite directions on selection. */
@Composable
fun AnimatedLainnyaIcon(
    selected: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
) {
    val (tintState, fillAlphaState) = rememberTabTint(selected)
    val slideState = animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = YourMoneyMotion.navIconSpring,
        label = "slidersKnob",
    )
    val stroke = rememberIconStroke(size)

    Canvas(modifier.size(size)) {
        val tint = tintState.value
        val fillAlpha = fillAlphaState.value
        val slide = slideState.value
        val u = this.size.minDimension / 24f
        val knobR = 2.4f * u

        val topX = lerp(9.2f, 15.2f, slide) * u
        val botX = lerp(14.8f, 8.8f, slide) * u
        val topY = 8.4f * u
        val botY = 15.6f * u

        drawLine(tint, Offset(4f * u, topY), Offset(topX - knobR, topY), 1.9f * u, StrokeCap.Round)
        drawLine(tint, Offset(topX + knobR, topY), Offset(20f * u, topY), 1.9f * u, StrokeCap.Round)
        if (fillAlpha > 0.005f) {
            drawCircle(tint.copy(alpha = fillAlpha * 2f), knobR, Offset(topX, topY))
        }
        drawCircle(tint, knobR, Offset(topX, topY), style = stroke)

        drawLine(tint, Offset(4f * u, botY), Offset(botX - knobR, botY), 1.9f * u, StrokeCap.Round)
        drawLine(tint, Offset(botX + knobR, botY), Offset(20f * u, botY), 1.9f * u, StrokeCap.Round)
        if (fillAlpha > 0.005f) {
            drawCircle(tint.copy(alpha = fillAlpha * 2f), knobR, Offset(botX, botY))
        }
        drawCircle(tint, knobR, Offset(botX, botY), style = stroke)
    }
}

/** Raised center FAB `+` that rotates 45° into `×` when long-press menu opens. */
@Composable
fun AnimatedFabPlusIcon(
    menuOpen: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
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
