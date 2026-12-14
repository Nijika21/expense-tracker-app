package com.nijika21.yourmoney.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle

/**
 * Odometer / rolling per-digit money text (`docs/DESIGN.md` Law #12).
 *
 * Relies on `tnum` tabular numerals so every digit 0–9 shares an identical width
 * (zero horizontal jitter). Characters are keyed by distance from the right edge so
 * crossing a magnitude boundary (`950.000 -> 1.050.000`) preserves ones/tens/hundreds
 * slots cleanly. Skips animation on initial cold-start load (`loading == true`).
 */
@Composable
fun RollingMoneyText(
    formatted: String,
    rawValue: Long,
    loading: Boolean,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    var settledInitial by remember { mutableStateOf(false) }
    var previousRaw by remember { mutableLongStateOf(rawValue) }
    val increasing = rawValue >= previousRaw

    SideEffect {
        if (!loading) {
            settledInitial = true
            previousRaw = rawValue
        }
    }

    if (!settledInitial) {
        Text(text = formatted, style = style, color = color, modifier = modifier)
        return
    }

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
                                (slideInVertically(tween(200)) { it } + fadeIn(tween(160)))
                                    .togetherWith(slideOutVertically(tween(180)) { -it } + fadeOut(tween(140)))
                            } else {
                                (slideInVertically(tween(200)) { -it } + fadeIn(tween(160)))
                                    .togetherWith(slideOutVertically(tween(180)) { it } + fadeOut(tween(140)))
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
