package com.nijika21.yourmoney.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nijika21.yourmoney.domain.money.Rupiah
import com.nijika21.yourmoney.ui.format.RupiahOffsets
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme

/**
 * The amount on screen 02, as design 02/02b draws it: bare grouped digits
 * (`12.000`, no `Rp`), a `NOMINAL` label, and a short lime underline — with a
 * caret you can place by tapping.
 *
 * **Why this is hand-built rather than a `BasicTextField`.** The obvious version —
 * a read-only text field with a `VisualTransformation` doing the grouping — was
 * tried and failed on the device: tapping it desynced the field's internal edit
 * buffer from the hoisted state and silently rewrote the value (`212000` became
 * `12108` on a single tap, before any key was pressed). A text field also drags
 * in focus and IME behaviour that this screen explicitly does not want, since the
 * keypad below is the only way to type here.
 *
 * So: draw the text, map the tap to a digit index, draw the caret. Every piece is
 * owned, nothing can rewrite the value, and no keyboard can appear. The caret
 * arithmetic runs with a zero prefix — there is no `Rp` to offset the tap by.
 *
 * **[focused] gates the caret entirely — draw and animation both.** Without this,
 * the caret blinks regardless of which field is actually being typed into: a real
 * `BasicTextField` elsewhere (Keterangan/Catatan) shows its own IME cursor at the
 * same time, and two blinking cursors on screen at once is a focus bug, not a
 * style choice (reported as one). The infinite blink transition is also a
 * standing invalidation source — running it only while this field is the live
 * target is one fewer animation competing for frame time during navigation.
 */
@Composable
fun AmountField(
    digits: String,
    cursor: Int,
    onCursor: (Int) -> Unit,
    modifier: Modifier = Modifier,
    focused: Boolean = true,
) {
    val colors = YourMoneyTheme.colors
    val empty = digits.isEmpty()
    // Bare digits, exactly `Rupiah.grouped` — no currency symbol (the mockup's
    // `12.000`), so the published mapping `RupiahOffsets` is exercised at
    // `prefixLength = 0`. An empty field shows a muted `0` so the amount keeps
    // its presence even before it holds anything.
    val formatted = if (empty) "0" else Rupiah.grouped(digits.toLong())

    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }

    // A caret that does not blink reads as a rendering artefact. Held fully on
    // for most of the cycle so it is visibly a cursor, not a flicker. The
    // `rememberInfiniteTransition` call only happens in the `focused` branch —
    // an infinite transition never stops on its own once created, so the only
    // way to actually stop it (not just hide its output) is to never enter that
    // branch. Left running unconditionally, it's a standing invalidation source
    // that keeps competing for frame time even after another field takes over
    // input, right when a screen transition needs it least.
    val caretAlpha: Float = if (focused) {
        val blink = rememberInfiniteTransition(label = "caret")
        val alpha by blink.animateFloat(
            initialValue = 1f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = keyframes {
                    durationMillis = 1100
                    1f at 0 using LinearEasing
                    1f at 550 using LinearEasing
                    0f at 650 using LinearEasing
                    0f at 1000 using LinearEasing
                },
                repeatMode = RepeatMode.Restart,
            ),
            label = "caretAlpha",
        )
        alpha
    } else {
        0f
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "NOMINAL",
            style = YourMoneyTheme.typography.heroLabel.copy(letterSpacing = 0.06f.sp),
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(14.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(digits) {
                    detectTapGestures { tap ->
                        val result = layout ?: return@detectTapGestures
                        val formattedIndex = result.getOffsetForPosition(tap)
                        onCursor(RupiahOffsets.formattedToRaw(formattedIndex, digits.length, prefixLength = 0))
                    }
                },
        ) {
            Text(
                text = formatted,
                style = YourMoneyTheme.typography.catatMoney,
                color = if (empty) colors.textMuted else colors.textPrimary,
                maxLines = 1,
                textAlign = TextAlign.Center,
                onTextLayout = { layout = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .drawWithContent {
                        drawContent()
                        val result = layout ?: return@drawWithContent
                        // No digits, nothing to place a caret between. Also gated on
                        // `focused` directly (not just via `caretAlpha`), so a stray
                        // recomposition mid-transition can never draw a caret for a
                        // field that isn't the live input target.
                        if (empty || !focused) return@drawWithContent

                        val at = RupiahOffsets.rawToFormatted(
                            cursor.coerceIn(0, digits.length),
                            digits.length,
                            prefixLength = 0,
                        )
                        val rect = result.getCursorRect(at.coerceIn(0, formatted.length))
                        drawLine(
                            color = colors.accentLime,
                            start = Offset(rect.left, rect.top),
                            end = Offset(rect.left, rect.bottom),
                            strokeWidth = 2.dp.toPx(),
                            alpha = caretAlpha,
                        )
                    },
            )
        }
        Spacer(Modifier.height(16.dp))
        Box(
            Modifier
                .width(150.dp)
                .height(2.dp)
                .background(colors.accentLime, RoundedCornerShape(2.dp)),
        )
    }
}