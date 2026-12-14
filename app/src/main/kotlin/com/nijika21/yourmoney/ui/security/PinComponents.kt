package com.nijika21.yourmoney.ui.security

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.nijika21.yourmoney.data.security.RecoveryPair
import com.nijika21.yourmoney.domain.security.PinCrypto
import com.nijika21.yourmoney.domain.security.RecoveryMatcher
import com.nijika21.yourmoney.ui.components.CardGroup
import com.nijika21.yourmoney.ui.components.RowDivider
import com.nijika21.yourmoney.ui.components.rowPressable
import com.nijika21.yourmoney.ui.icons.YmIcon
import com.nijika21.yourmoney.ui.icons.YourMoneyIcons
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme
import kotlinx.coroutines.delay

private val DIGIT_ROWS = listOf(
    listOf('1', '2', '3'),
    listOf('4', '5', '6'),
    listOf('7', '8', '9'),
)

/** App monogram `Y` with twin lime currency bars drawn in Canvas (56dp on 4dp grid). */
@Composable
fun YourMoneyMonogram(modifier: Modifier = Modifier) {
    val colors = YourMoneyTheme.colors
    val lime = colors.accentLime
    Column(
        modifier = modifier
            .size(56.dp)
            .background(colors.card, YourMoneyTheme.shapes.control),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "Y",
            style = YourMoneyTheme.typography.screenTitle.copy(fontWeight = FontWeight.W800),
            color = colors.textPrimary,
        )
        Canvas(modifier = Modifier.size(width = 20.dp, height = 8.dp)) {
            val stroke = size.height * 0.25f
            drawLine(
                color = lime,
                start = Offset(stroke, size.height * 0.25f),
                end = Offset(size.width - stroke, size.height * 0.25f),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = lime,
                start = Offset(stroke, size.height * 0.75f),
                end = Offset(size.width - stroke, size.height * 0.75f),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }
    }
}

/** 6-dot PIN progress indicator with instant dot response and shake feedback. */
@Composable
fun PinDotsRow(
    filledCount: Int,
    shakeTick: Int,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val haptics = YourMoneyTheme.haptics
    val density = LocalDensity.current
    val offsetX = remember { Animatable(0f) }

    LaunchedEffect(shakeTick) {
        if (shakeTick > 0) {
            haptics.reject()
            val stops = listOf(-8.dp, 8.dp, -4.dp, 4.dp, 0.dp).map { with(density) { it.toPx() } }
            for (target in stops) {
                offsetX.animateTo(target, tween(40))
            }
        }
    }

    Row(
        modifier = modifier.graphicsLayer { translationX = offsetX.value },
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 0 until PinCrypto.PIN_LENGTH) {
            val active = i < filledCount
            val dotColor by animateColorAsState(
                targetValue = if (active) colors.accentLime else colors.borderStrong,
                animationSpec = tween(50),
                label = "pinDotColor",
            )
            val dotScale by animateFloatAsState(
                targetValue = if (active) 1.15f else 1f,
                animationSpec = spring(dampingRatio = 0.65f, stiffness = 1400f),
                label = "pinDotScale",
            )
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .graphicsLayer { scaleX = dotScale; scaleY = dotScale }
                    .background(dotColor, CircleShape),
            )
        }
    }
}

/**
 * Banking-grade fire-on-DOWN 3x4 PIN keypad:
 * contiguous hitboxes (zero dead gutters), multi-thumb rapid entry, synchronous haptic, and backspace repeat.
 */
@Composable
fun PinKeypad(
    enabled: Boolean,
    showBiometric: Boolean,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onBiometric: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val currentOnDigit by rememberUpdatedState(onDigit)
    val currentOnBackspace by rememberUpdatedState(onBackspace)
    val currentOnBiometric by rememberUpdatedState(onBiometric)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        DIGIT_ROWS.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                row.forEach { digit ->
                    PinKey(
                        enabled = enabled,
                        faceColor = colors.card,
                        ledgeColor = colors.borderStrong,
                        onPress = { currentOnDigit(digit) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = digit.toString(),
                            style = type.screenTitle.copy(fontWeight = FontWeight.W600),
                            color = if (enabled) colors.textPrimary else colors.disabledInk,
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (showBiometric) {
                PinKey(
                    enabled = enabled,
                    faceColor = colors.tonalFace,
                    ledgeColor = colors.tonalLedge,
                    borderColor = colors.tonalBorder,
                    onPress = { currentOnBiometric() },
                    modifier = Modifier.weight(1f),
                ) {
                    YmIcon(YourMoneyIcons.Fingerprint, tint = colors.accentLime, size = 24.dp)
                }
            } else {
                Spacer(Modifier.weight(1f))
            }

            PinKey(
                enabled = enabled,
                faceColor = colors.card,
                ledgeColor = colors.borderStrong,
                onPress = { currentOnDigit('0') },
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = "0",
                    style = type.screenTitle.copy(fontWeight = FontWeight.W600),
                    color = if (enabled) colors.textPrimary else colors.disabledInk,
                )
            }

            PinKey(
                enabled = enabled,
                faceColor = colors.tonalFace,
                ledgeColor = colors.tonalLedge,
                borderColor = colors.tonalBorder,
                repeatWhileHeld = true,
                onPress = { currentOnBackspace() },
                modifier = Modifier.weight(1f),
            ) {
                YmIcon(
                    YourMoneyIcons.Backspace,
                    tint = if (enabled) colors.textPrimary else colors.disabledInk,
                    size = 24.dp,
                )
            }
        }
    }
}

@Composable
private fun PinKey(
    enabled: Boolean,
    faceColor: Color,
    ledgeColor: Color,
    onPress: () -> Unit,
    modifier: Modifier = Modifier,
    borderColor: Color = Color.Unspecified,
    repeatWhileHeld: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val haptics = YourMoneyTheme.haptics
    val shapes = YourMoneyTheme.shapes
    val dimens = YourMoneyTheme.dimens
    val currentOnPress by rememberUpdatedState(onPress)
    var pointerDown by remember { mutableStateOf(false) }
    var downAtMs by remember { mutableLongStateOf(0L) }
    var visualPressed by remember { mutableStateOf(false) }
    val depth = dimens.gapXs

    LaunchedEffect(pointerDown, downAtMs) {
        if (pointerDown) {
            visualPressed = true
            if (repeatWhileHeld) {
                delay(400L)
                while (pointerDown) {
                    haptics.keyTap()
                    currentOnPress()
                    delay(100L)
                }
            }
        } else {
            val elapsed = System.currentTimeMillis() - downAtMs
            val wait = (45L - elapsed).coerceAtLeast(0L)
            if (wait > 0L) delay(wait)
            visualPressed = false
        }
    }

    val targetTravel = when {
        !enabled -> depth
        visualPressed -> depth
        else -> 0.dp
    }
    val travel by animateDpAsState(
        targetValue = targetTravel,
        animationSpec = if (visualPressed) {
            tween(durationMillis = 20, easing = LinearEasing)
        } else {
            spring(dampingRatio = 0.78f, stiffness = 1200f)
        },
        label = "pinKeyTravel",
    )

    // Hitbox fills outer slot with padding inside so neighboring keys leave zero dead gutters.
    Box(
        modifier = modifier
            .height(64.dp)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                if (!enabled) disabled()
                onClick {
                    if (enabled) currentOnPress()
                    enabled
                }
            }
            .pointerInput(enabled) {
                if (!enabled) {
                    pointerDown = false
                    return@pointerInput
                }
                awaitPointerEventScope {
                    val activePointers = mutableSetOf<PointerId>()
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        var triggeredThisFrame = false
                        for (change in event.changes) {
                            if (change.changedToDown() && !change.isConsumed) {
                                change.consume()
                                activePointers.add(change.id)
                                if (!triggeredThisFrame) {
                                    triggeredThisFrame = true
                                    downAtMs = System.currentTimeMillis()
                                    pointerDown = true
                                    haptics.keyTap()
                                    currentOnPress()
                                }
                            } else if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                                activePointers.remove(change.id)
                            }
                        }
                        if (activePointers.isEmpty()) {
                            pointerDown = false
                        }
                    }
                }
            }
            .padding(4.dp),
    ) {
        if (enabled) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = depth)
                    .background(ledgeColor, shapes.control),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = depth)
                .graphicsLayer { translationY = travel.toPx() }
                .background(if (enabled) faceColor else YourMoneyTheme.colors.disabledFace, shapes.control)
                .then(
                    if (enabled && borderColor != Color.Unspecified) {
                        Modifier.border(dimens.hairline, borderColor, shapes.control)
                    } else {
                        Modifier
                    },
                )
                .clip(shapes.control),
            contentAlignment = Alignment.Center,
            content = content,
        )
    }
}

/** Formats lockout seconds into readable Indonesian countdown (`2 menit 15 detik` / `28 detik`). */
fun formatCountdown(totalSeconds: Long): String {
    val s = totalSeconds.coerceAtLeast(0L)
    val mins = s / 60L
    val secs = s % 60L
    return when {
        mins > 0L && secs > 0L -> "$mins menit $secs detik"
        mins > 0L -> "$mins menit"
        else -> "$secs detik"
    }
}

/** Reusable 3-question recovery setup editor used in Security & Onboarding flows. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecoveryQuestionsEditor(
    questions: List<String>,
    answers: List<String>,
    onQuestionChange: (Int, String) -> Unit,
    onAnswerChange: (Int, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    var pickingIndex by remember { mutableStateOf<Int?>(null) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(dimens.gapM),
    ) {
        for (i in 0 until 3) {
            CardGroup(bordered = false) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = dimens.rowMinHeight)
                        .rowPressable(shape = shapes.cardTop) { pickingIndex = i }
                        .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dimens.gapXs)) {
                        Text("Pertanyaan ${i + 1}", style = type.caption, color = colors.textSecondary)
                        Text(questions[i], style = type.rowTitle, color = colors.textPrimary)
                    }
                    Spacer(Modifier.width(dimens.gapS))
                    YmIcon(YourMoneyIcons.ChevronRight, tint = colors.textMuted, size = 16.dp)
                }
                RowDivider()
                BasicTextField(
                    value = answers[i],
                    onValueChange = { onAnswerChange(i, it) },
                    singleLine = true,
                    textStyle = type.body.copy(color = colors.textPrimary),
                    cursorBrush = SolidColor(colors.accentLime),
                    keyboardOptions = KeyboardOptions(
                        imeAction = if (i < 2) ImeAction.Next else ImeAction.Done,
                    ),
                    decorationBox = { inner ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = dimens.touchTarget)
                                .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (answers[i].isEmpty()) {
                                Text("Jawaban (min. 2 karakter)", style = type.body, color = colors.textMuted)
                            }
                            inner()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    pickingIndex?.let { idx ->
        ModalBottomSheet(
            onDismissRequest = { pickingIndex = null },
            containerColor = colors.surface,
            shape = shapes.sheet,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = dimens.cardPadding)
                    .padding(bottom = dimens.gapL),
            ) {
                Text("Pilih pertanyaan ${idx + 1}", style = type.screenTitle, color = colors.textPrimary)
                Spacer(Modifier.height(dimens.gapM))
                RecoveryMatcher.DEFAULT_QUESTIONS.forEach { q ->
                    val alreadyUsed = questions.withIndex().any { it.index != idx && it.value == q }
                    val selected = questions[idx] == q
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = dimens.rowMinHeight)
                            .rowPressable(
                                enabled = !alreadyUsed,
                                shape = shapes.controlCompact,
                                onClick = {
                                    onQuestionChange(idx, q)
                                    pickingIndex = null
                                },
                            )
                            .padding(horizontal = dimens.gapM, vertical = dimens.gapM),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = q,
                            style = type.rowTitle,
                            color = when {
                                selected -> colors.accentLime
                                alreadyUsed -> colors.textMuted
                                else -> colors.textPrimary
                            },
                            modifier = Modifier.weight(1f),
                        )
                        if (selected) {
                            YmIcon(YourMoneyIcons.Check, tint = colors.accentLime, size = 16.dp)
                        }
                    }
                }
            }
        }
    }
}

fun buildRecoveryPairsIfValid(questions: List<String>, answers: List<String>): List<RecoveryPair>? {
    if (questions.size != 3 || answers.size != 3) return null
    if (questions.any { it.isBlank() }) return null
    if (answers.any { RecoveryMatcher.normalize(it).length < 2 }) return null
    return questions.indices.map { i -> RecoveryPair(questions[i].trim(), answers[i].trim()) }
}
