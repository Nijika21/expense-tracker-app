package com.nijika21.yourmoney.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.unit.dp
import com.nijika21.yourmoney.ui.theme.YourMoneyMotion
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme

/**
 * Tactile press feedback for flat controls (chips, icon buttons, text actions, rows).
 * Uses synchronized stiff spring scale + 2dp dip with subtle neutral tint — zero
 * hover-wash blobs and zero Material ripple.
 */
fun Modifier.pressable(
    enabled: Boolean = true,
    shape: Shape = RectangleShape,
    fill: Color = Color.Transparent,
    border: Color = Color.Unspecified,
    press: Color = Color.Unspecified,
    scaleDown: Float = 0.96f,
    washAlpha: Float = WASH_ALPHA,
    interactionSource: MutableInteractionSource? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val colors = YourMoneyTheme.colors
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val active = pressed && enabled

    val tint = if (press.isSpecified) press else colors.textPrimary

    val pressFraction by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = YourMoneyMotion.snappySpringFloat,
        label = "pressFraction",
    )

    val washState = animateColorAsState(
        targetValue = if (active) tint.copy(alpha = washAlpha) else Color.Transparent,
        animationSpec = tween(durationMillis = 140),
        label = "pressWash",
    )

    graphicsLayer {
        val s = 1f - (1f - scaleDown) * pressFraction
        scaleX = s
        scaleY = s
        if (scaleDown < 1f) {
            translationY = (2.dp.toPx()) * pressFraction
        }
    }
        .background(fill, shape)
        .then(
            if (border.isSpecified) {
                Modifier.border(YourMoneyTheme.dimens.hairline, border, shape)
            } else {
                Modifier
            },
        )
        .clip(shape)
        .drawBehind { drawRect(washState.value) }
        .clickable(
            interactionSource = source,
            indication = null,
            enabled = enabled,
            onClick = onClick,
        )
}

/** Quiet neutral press feedback for full-bleed list rows (no scale shrink). */
fun Modifier.rowPressable(
    shape: Shape = RectangleShape,
    enabled: Boolean = true,
    onClick: () -> Unit,
): Modifier = composed {
    pressable(
        enabled = enabled,
        shape = shape,
        press = YourMoneyTheme.colors.textPrimary,
        scaleDown = 1f,
        washAlpha = ROW_WASH_ALPHA,
        onClick = onClick,
    )
}

private const val WASH_ALPHA = 0.08f
private const val ROW_WASH_ALPHA = 0.06f
