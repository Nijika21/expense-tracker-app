package com.nijika21.yourmoney.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.nijika21.yourmoney.domain.money.Rupiah
import com.nijika21.yourmoney.ui.format.RupiahOffsets
import com.nijika21.yourmoney.ui.theme.YourMoneyMotion
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Grouped tonal card (`docs/DESIGN.md` Law #6).
 *
 * Defaults to `bordered = false` on the dark canvas (`#161B23` on `#0C0F17` separates
 * cleanly via luminance without box-in-box borders). Pass `bordered = true` only when
 * placed on a lighter elevated surface.
 */
@Composable
fun CardGroup(
    modifier: Modifier = Modifier,
    shape: Shape = YourMoneyTheme.shapes.card,
    bordered: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = YourMoneyTheme.colors

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.card, shape)
            .then(
                if (bordered) {
                    Modifier.border(YourMoneyTheme.dimens.hairline, colors.border, shape)
                } else {
                    Modifier
                },
            )
            .clip(shape),
        content = content,
    )
}

/** 1dp hairline between sibling rows inside a [CardGroup]. */
@Composable
fun RowDivider(modifier: Modifier = Modifier) {
    Spacer(
        modifier
            .fillMaxWidth()
            .height(YourMoneyTheme.dimens.hairline)
            .background(YourMoneyTheme.colors.border),
    )
}

/**
 * Uppercase tracked section label (`docs/DESIGN.md` Law #3).
 * Owns zero external vertical margin so callers enforce strict 8dp intra-group
 * and 24dp inter-section spacing without accidental double spacers.
 */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = YourMoneyTheme.typography.sectionTitle,
        color = YourMoneyTheme.colors.textSecondary,
        modifier = modifier,
    )
}

private val TACTILE_DEPTH = 4.dp

/**
 * Physical push-down button (`docs/DESIGN.md` Law #12).
 *
 * Asymmetric keycap physics: crisp 40ms bottom-out on press, snappy spring rebound
 * on release, and fixed outer height whether enabled or disabled (so enabling `Simpan`
 * rises the face smoothly without shifting siblings). Enforces Big Pad Text (`16h / 12v`).
 */
@Composable
fun TactileSurface(
    onClick: () -> Unit,
    shape: Shape,
    faceColor: Color,
    ledgeColor: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    borderColor: Color = Color.Unspecified,
    depth: Dp = TACTILE_DEPTH,
    content: @Composable BoxScope.() -> Unit,
) {
    val haptics = YourMoneyTheme.haptics
    val dimens = YourMoneyTheme.dimens
    val scope = rememberCoroutineScope()
    val currentOnClick by rememberUpdatedState(onClick)
    var pointerDown by remember { mutableStateOf(false) }
    var visualPressed by remember { mutableStateOf(false) }
    var downAtMs by remember { mutableLongStateOf(0L) }
    var dispatching by remember { mutableStateOf(false) }

    LaunchedEffect(pointerDown, downAtMs) {
        if (pointerDown) {
            visualPressed = true
            haptics.buttonPress()
        } else {
            val elapsed = System.currentTimeMillis() - downAtMs
            val wait = (55L - elapsed).coerceAtLeast(0L)
            if (wait > 0L) delay(wait)
            visualPressed = false
        }
    }

    val depressed = visualPressed && enabled

    // Disabled buttons rest flush at the bottom (depth); enabling rises them up to 0.dp.
    val targetTravel = when {
        !enabled -> depth
        depressed -> depth
        else -> 0.dp
    }
    val travel by animateDpAsState(
        targetValue = targetTravel,
        animationSpec = if (depressed) YourMoneyMotion.pressDownDp else YourMoneyMotion.keycapReboundDp,
        label = "tactileTravel",
    )
    val renderedFaceColor = if (depressed) lerp(faceColor, Color.Black, 0.08f) else faceColor

    Box(
        modifier = modifier
            .semantics(mergeDescendants = true) {
                role = Role.Button
                if (!enabled) disabled()
                onClick {
                    if (enabled) currentOnClick()
                    enabled
                }
            }
            .pointerInput(enabled) {
                if (!enabled) {
                    pointerDown = false
                    return@pointerInput
                }
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    downAtMs = System.currentTimeMillis()
                    pointerDown = true
                    var aborted = false
                    val pointerId = down.id
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                        if (change.isConsumed) {
                            aborted = true
                            break
                        }
                        if ((change.position - down.position).getDistance() > slop) {
                            aborted = true
                            break
                        }
                        val inside = change.position.x in 0f..size.width.toFloat() &&
                            change.position.y in 0f..size.height.toFloat()
                        if (!change.pressed) {
                            if (!aborted && inside && !dispatching) {
                                change.consume()
                                val capturedDownAt = downAtMs
                                dispatching = true
                                scope.launch {
                                    val elapsed = System.currentTimeMillis() - capturedDownAt
                                    val wait = (45L - elapsed).coerceAtLeast(0L)
                                    if (wait > 0L) delay(wait)
                                    try {
                                        currentOnClick()
                                    } finally {
                                        dispatching = false
                                    }
                                }
                            }
                            break
                        }
                    }
                    pointerDown = false
                }
            },
    ) {
        if (enabled) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .padding(top = depth)
                    .background(ledgeColor, shape),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = depth)
                .graphicsLayer { translationY = travel.toPx() }
                .background(renderedFaceColor, shape)
                .then(
                    if (borderColor.isSpecified) {
                        Modifier.border(dimens.hairline, borderColor, shape)
                    } else {
                        Modifier
                    },
                )
                .clip(shape)
                .heightIn(min = dimens.touchTarget)
                .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
            contentAlignment = Alignment.Center,
            content = content,
        )
    }
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = YourMoneyTheme.shapes.control,
) {
    val colors = YourMoneyTheme.colors

    TactileSurface(
        onClick = onClick,
        shape = shape,
        faceColor = if (enabled) colors.accentLime else colors.disabledFace,
        ledgeColor = colors.accentLimeLedge,
        enabled = enabled,
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            style = YourMoneyTheme.typography.button,
            color = if (enabled) colors.accentLimeInk else colors.disabledInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Crisp elevated slate secondary button with clear rim and darker shadow ledge. */
@Composable
fun TonalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = YourMoneyTheme.shapes.control,
) {
    val colors = YourMoneyTheme.colors

    TactileSurface(
        onClick = onClick,
        shape = shape,
        faceColor = if (enabled) colors.tonalFace else colors.disabledFace,
        ledgeColor = if (enabled) colors.tonalLedge else colors.disabledFace,
        borderColor = if (enabled) colors.tonalBorder else Color.Unspecified,
        enabled = enabled,
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            style = YourMoneyTheme.typography.button,
            color = if (enabled) colors.textPrimary else colors.disabledInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Confirms something destructive. Never the lime button. */
@Composable
fun DangerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = YourMoneyTheme.shapes.control,
) {
    val colors = YourMoneyTheme.colors

    TactileSurface(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        faceColor = if (enabled) colors.danger else colors.disabledFace,
        ledgeColor = if (enabled) colors.dangerLedge else colors.disabledFace,
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            style = YourMoneyTheme.typography.button,
            color = if (enabled) colors.keluarInk else colors.disabledInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Shared unsaved-edits dialog (`docs/DESIGN.md` Law #5: 4-corner 28dp `dialog` shape,
 * concentric 12dp inner buttons, quiet copy).
 */
@Composable
fun BuangPerubahanDialog(
    onBuang: () -> Unit,
    onKembali: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val haptics = YourMoneyTheme.haptics

    AlertDialog(
        onDismissRequest = onKembali,
        containerColor = colors.surface,
        shape = shapes.dialog,
        title = {
            Text(
                "Buang perubahan?",
                style = YourMoneyTheme.typography.screenTitle,
                color = colors.textPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapM)) {
                DangerButton(
                    text = "Buang",
                    shape = shapes.controlCompact,
                    onClick = {
                        haptics.reject()
                        onBuang()
                    },
                )
                TonalButton(
                    text = "Lanjut ubah",
                    shape = shapes.controlCompact,
                    onClick = onKembali,
                )
            }
        },
        confirmButton = {},
    )
}

/**
 * Unified spring-driven sliding segmented track (`docs/DESIGN.md` Law #5 & #12).
 *
 * Uses `Modifier.offset { IntOffset(...) }` so thumb animation skips composition and
 * measurement, snaps directly on initial layout without sliding from 0, enforces
 * `48dp` touch targets, and fires `haptics.tabTick()` on option change.
 */
@Composable
fun SlidingTrack(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    trackColor: Color = YourMoneyTheme.colors.card,
    trackShape: Shape = YourMoneyTheme.shapes.control,
    pillShape: Shape = YourMoneyTheme.shapes.controlCompact,
    thumbColorFor: ((Int) -> Color)? = null,
    selectedInkFor: ((Int) -> Color)? = null,
) {
    val colors = YourMoneyTheme.colors
    val dimens = YourMoneyTheme.dimens
    val haptics = YourMoneyTheme.haptics
    val density = LocalDensity.current

    val pillBounds = remember(options.size) {
        mutableStateListOf<Rect?>().apply { addAll(List(options.size) { null }) }
    }
    var settledOnce by remember(options.size) { mutableStateOf(false) }

    val target = pillBounds.getOrNull(selectedIndex)
    LaunchedEffect(target) {
        if (target != null && !settledOnce) settledOnce = true
    }

    val xPx by animateFloatAsState(
        targetValue = target?.left ?: 0f,
        animationSpec = if (settledOnce) YourMoneyMotion.trackSpringFloat else tween(0),
        label = "slidingTrackX",
    )
    val widthPx by animateFloatAsState(
        targetValue = target?.width ?: 0f,
        animationSpec = if (settledOnce) YourMoneyMotion.trackSpringFloat else tween(0),
        label = "slidingTrackW",
    )
    val thumbColor by animateColorAsState(
        targetValue = thumbColorFor?.invoke(selectedIndex) ?: colors.cardElevated,
        animationSpec = tween(YourMoneyMotion.COLOR_MS),
        label = "slidingTrackFill",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(trackColor, trackShape)
            .padding(dimens.gapXs),
    ) {
        if (target != null && widthPx > 0f) {
            Box(
                Modifier
                    .offset { IntOffset(xPx.roundToInt(), 0) }
                    .size(
                        width = with(density) { widthPx.toDp() },
                        height = with(density) { target.height.toDp() },
                    )
                    .background(thumbColor, pillShape),
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(dimens.gapXs)) {
            options.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                val selectedInk = selectedInkFor?.invoke(index) ?: colors.textPrimary
                val ink by animateColorAsState(
                    targetValue = if (selected) selectedInk else colors.textSecondary,
                    animationSpec = tween(YourMoneyMotion.COLOR_MS),
                    label = "slidingTrackInk",
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = dimens.touchTarget)
                        .onGloballyPositioned { coords ->
                            val bounds = coords.boundsInParent()
                            if (pillBounds[index] != bounds) pillBounds[index] = bounds
                        }
                        .pressable(
                            shape = pillShape,
                            press = if (selected) selectedInk else colors.textPrimary,
                            scaleDown = 0.98f,
                        ) {
                            if (!selected) {
                                haptics.tabTick()
                                onSelect(index)
                            }
                        }
                        .padding(horizontal = dimens.gapM),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = YourMoneyTheme.typography.segment.copy(
                            fontWeight = if (selected) FontWeight.W700 else FontWeight.W600,
                        ),
                        color = ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun BottomActionBar(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val dimens = YourMoneyTheme.dimens

    Column(modifier.fillMaxWidth().background(colors.background)) {
        RowDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = dimens.screenPadding, vertical = dimens.gapM),
            horizontalArrangement = Arrangement.spacedBy(dimens.gapM),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

@Composable
fun EmptyState(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = YourMoneyTheme.typography.body,
        color = YourMoneyTheme.colors.textSecondary,
        textAlign = TextAlign.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = YourMoneyTheme.dimens.gapXl),
    )
}

/**
 * Formats raw rupiah digits (`205000` -> `205.000`, empty -> `0`) while keeping
 * Android's native IME cursor synchronized via [RupiahOffsets].
 */
object RupiahGroupingTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val digits = text.text
        if (digits.isEmpty()) {
            return TransformedText(
                AnnotatedString("0"),
                object : OffsetMapping {
                    override fun originalToTransformed(offset: Int) = 0
                    override fun transformedToOriginal(offset: Int) = 0
                },
            )
        }
        val digitCount = digits.length
        val formatted = buildString(digitCount + digitCount / 3) {
            digits.forEachIndexed { idx, ch ->
                if (idx > 0 && (digitCount - idx) % 3 == 0) append('.')
                append(ch)
            }
        }
        val offsetMapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int) =
                RupiahOffsets.rawToFormatted(offset, digitCount, prefixLength = 0)
                    .coerceIn(0, formatted.length)
            override fun transformedToOriginal(offset: Int) =
                RupiahOffsets.formattedToRaw(offset, digitCount, prefixLength = 0)
                    .coerceIn(0, digitCount)
        }
        return TransformedText(AnnotatedString(formatted), offsetMapping)
    }
}
