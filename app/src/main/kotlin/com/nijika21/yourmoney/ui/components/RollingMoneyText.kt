package com.nijika21.yourmoney.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle

/** Odometer per-digit money text using tabular numerals; skips animation while [loading]. */
@Composable
fun RollingMoneyText(
    formatted: String,
    rawValue: Long,
    loading: Boolean,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val state = remember { RollingState(rawValue) }
    if (!loading && state.settled && rawValue != state.previousRaw) {
        state.increasing = rawValue > state.previousRaw
    }

    SideEffect {
        if (!loading) {
            state.settled = true
            state.previousRaw = rawValue
        }
    }

    if (loading || !state.settled) {
        Text(text = formatted, style = style, color = color, modifier = modifier)
        return
    }

    val increasing = state.increasing
    val length = formatted.length
    Row(modifier = modifier.clipToBounds()) {
        for (i in 0 until length) {
            val ch = formatted[i]
            val slotFromRight = length - 1 - i
            key(slotFromRight) {
                if (ch.isDigit()) {
                    AnimatedContent(
                        targetState = ch,
                        transitionSpec = {
                            if (increasing) {
                                (slideInVertically(tween(240)) { it } + fadeIn(tween(180)))
                                    .togetherWith(slideOutVertically(tween(220)) { -it } + fadeOut(tween(160)))
                            } else {
                                (slideInVertically(tween(240)) { -it } + fadeIn(tween(180)))
                                    .togetherWith(slideOutVertically(tween(220)) { it } + fadeOut(tween(160)))
                            }
                        },
                        label = "odometerDigit",
                    ) { digit ->
                        Text(text = digit.toString(), style = style, color = color)
                    }
                } else {
                    Text(text = ch.toString(), style = style, color = color)
                }
            }
        }
    }
}

private class RollingState(var previousRaw: Long) {
    var settled: Boolean = false
    var increasing: Boolean = true
}
