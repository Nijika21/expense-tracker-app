package com.nijika21.yourmoney.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.text.rememberTextMeasurer

/** Odometer per-digit money text using tabular numerals; auto-scales down to fit wide totals. */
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

    val textMeasurer = rememberTextMeasurer()

    BoxWithConstraints(modifier = modifier) {
        val maxWidthPx = constraints.maxWidth
        val effectiveStyle = remember(formatted, style, maxWidthPx) {
            if (maxWidthPx <= 0 || maxWidthPx == Int.MAX_VALUE || formatted.isEmpty()) {
                style
            } else {
                // Sum per-character widths because the odometer Row renders each glyph in its own Text node.
                val perCharWidth = formatted.sumOf { ch ->
                    textMeasurer.measure(
                        text = ch.toString(),
                        style = style,
                        maxLines = 1,
                        softWrap = false,
                    ).size.width
                }
                if (perCharWidth > maxWidthPx && perCharWidth > 0) {
                    val scale = ((maxWidthPx.toFloat() / perCharWidth.toFloat()) * 0.97f).coerceIn(0.45f, 1f)
                    style.copy(
                        fontSize = style.fontSize * scale,
                        lineHeight = style.lineHeight * scale,
                    )
                } else {
                    style
                }
            }
        }

        if (loading || !state.settled) {
            Text(
                text = formatted,
                style = effectiveStyle,
                color = color,
                maxLines = 1,
                softWrap = false,
            )
            return@BoxWithConstraints
        }

        val increasing = state.increasing
        val length = formatted.length
        Row(modifier = Modifier.clipToBounds()) {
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
                            Text(text = digit.toString(), style = effectiveStyle, color = color)
                        }
                    } else {
                        Text(text = ch.toString(), style = effectiveStyle, color = color)
                    }
                }
            }
        }
    }
}

private class RollingState(var previousRaw: Long) {
    var settled: Boolean = false
    var increasing: Boolean = true
}
