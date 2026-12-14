package com.nijika21.yourmoney.ui.nav

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nijika21.yourmoney.ui.components.RowDivider
import com.nijika21.yourmoney.ui.components.pressable
import com.nijika21.yourmoney.ui.icons.AnimatedDompetIcon
import com.nijika21.yourmoney.ui.icons.AnimatedFabPlusIcon
import com.nijika21.yourmoney.ui.icons.AnimatedHomeIcon
import com.nijika21.yourmoney.ui.icons.AnimatedLainnyaIcon
import com.nijika21.yourmoney.ui.icons.AnimatedRiwayatIcon
import com.nijika21.yourmoney.ui.icons.YmIcon
import com.nijika21.yourmoney.ui.icons.YourMoneyIcons
import com.nijika21.yourmoney.ui.theme.YourMoneyMotion
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme
import kotlin.math.roundToInt

enum class NavTab {
    HOME,
    RIWAYAT,
    DOMPET,
    LAINNYA,
}

enum class FabShortcut(val label: String, val icon: ImageVector) {
    NON_TUNAI("Non-tunai", YourMoneyIcons.CardPay),
    UANG_MASUK("Uang masuk", YourMoneyIcons.ArrowDownLeft),
    SAMAKAN_SALDO("Samakan saldo", YourMoneyIcons.ScaleBalance),
    JAWAB_PENGINGAT("Jawab pengingat", YourMoneyIcons.Bell),
}

/**
 * Icon-only 56dp Bottom Nav (`docs/DESIGN.md` Law #9 & #10) with:
 * - Zero text labels; 24dp custom spring-animated Canvas icons.
 * - Continuous pager-tracked lime indicator capsule bridging the center FAB slot.
 * - Pending amber badge dot on `Lainnya` when reminder days are unanswered.
 * - Raised 56dp tactile FAB with hybrid `<300ms` tap / `>=300ms` long-press drag-or-tap menu.
 */
@Composable
fun YourMoneyBottomNavOverlay(
    selectedTab: NavTab,
    pagerPosition: Float,
    pendingReminderCount: Int,
    fabMenuOpen: Boolean,
    onSelectTab: (NavTab) -> Unit,
    onCatatTap: () -> Unit,
    onFabMenuOpenChange: (Boolean) -> Unit,
    onShortcut: (FabShortcut) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val dimens = YourMoneyTheme.dimens
    val haptics = YourMoneyTheme.haptics
    val density = LocalDensity.current

    var hoveredShortcut by remember { mutableStateOf<FabShortcut?>(null) }
    val shortcutBounds = remember { mutableStateMapOf<FabShortcut, Rect>() }
    var fabCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var barWidthPx by remember { mutableStateOf(0f) }

    val latestMenuOpen by rememberUpdatedState(fabMenuOpen)
    val latestOnCatat by rememberUpdatedState(onCatatTap)
    val latestOnMenuChange by rememberUpdatedState(onFabMenuOpenChange)
    val latestOnShortcut by rememberUpdatedState(onShortcut)

    Box(modifier = modifier.fillMaxSize()) {
        // Scrim & quick-action pills live in the same Window as the FAB so
        // continuous press-drag-release gestures never cancel across window bounds.
        AnimatedVisibility(
            visible = fabMenuOpen,
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(140)),
            modifier = Modifier.fillMaxSize().zIndex(1f),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.background.copy(alpha = 0.76f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            hoveredShortcut = null
                            onFabMenuOpenChange(false)
                        },
                    ),
            )
        }

        // Quick-action menu anchored cleanly above the raised FAB
        AnimatedVisibility(
            visible = fabMenuOpen,
            enter = fadeIn(tween(160)) +
                slideInVertically(tween(220, easing = YourMoneyMotion.EmphasizedDecelerate)) { it / 6 } +
                scaleIn(tween(220, easing = YourMoneyMotion.EmphasizedDecelerate), initialScale = 0.94f, transformOrigin = TransformOrigin(0.5f, 1f)),
            exit = fadeOut(tween(120)) +
                slideOutVertically(tween(140)) { it / 6 } +
                scaleOut(tween(140), targetScale = 0.94f, transformOrigin = TransformOrigin(0.5f, 1f)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = dimens.navHeight + dimens.fabSize / 2 + dimens.gapL)
                .zIndex(2f),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(dimens.gapS),
            ) {
                FabShortcut.entries.forEach { shortcut ->
                    val highlighted = hoveredShortcut == shortcut
                    val showDot = shortcut == FabShortcut.JAWAB_PENGINGAT && pendingReminderCount > 0
                    val scale by animateFloatAsState(
                        targetValue = if (highlighted) 1.06f else 1f,
                        animationSpec = YourMoneyMotion.snappySpringFloat,
                        label = "shortcutScale",
                    )

                    Row(
                        modifier = Modifier
                            .onGloballyPositioned { shortcutBounds[shortcut] = it.boundsInRoot() }
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            }
                            .heightIn(min = dimens.touchTarget)
                            .pressable(
                                shape = YourMoneyTheme.shapes.control,
                                fill = if (highlighted) colors.cardElevated else colors.card,
                                border = if (highlighted) colors.accentLime else colors.borderStrong,
                                scaleDown = 0.97f,
                                onClick = {
                                    haptics.confirm()
                                    hoveredShortcut = null
                                    onFabMenuOpenChange(false)
                                    onShortcut(shortcut)
                                },
                            )
                            .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        YmIcon(
                            icon = shortcut.icon,
                            tint = if (highlighted) colors.accentLime else colors.textPrimary,
                            size = 20.dp,
                        )
                        Spacer(Modifier.width(dimens.gapM))
                        Text(
                            text = shortcut.label,
                            style = YourMoneyTheme.typography.rowTitle,
                            color = if (highlighted) colors.accentLime else colors.textPrimary,
                        )
                        if (showDot) {
                            Spacer(Modifier.width(dimens.gapS))
                            Box(
                                Modifier
                                    .size(dimens.dotSize)
                                    .background(colors.warning, CircleShape),
                            )
                        }
                    }
                }
            }
        }

        // Bottom bar + raised center FAB
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .zIndex(3f),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = dimens.fabSize / 2)
                    .background(colors.background),
            ) {
                RowDivider()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .height(dimens.navHeight)
                        .onGloballyPositioned { barWidthPx = it.size.width.toFloat() },
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NavIconSlot(
                            tab = NavTab.HOME,
                            selected = selectedTab == NavTab.HOME,
                            showPendingDot = false,
                            onClick = {
                                if (selectedTab != NavTab.HOME) haptics.tabTick()
                                onSelectTab(NavTab.HOME)
                            },
                            modifier = Modifier.weight(1f),
                        )
                        NavIconSlot(
                            tab = NavTab.RIWAYAT,
                            selected = selectedTab == NavTab.RIWAYAT,
                            showPendingDot = false,
                            onClick = {
                                if (selectedTab != NavTab.RIWAYAT) haptics.tabTick()
                                onSelectTab(NavTab.RIWAYAT)
                            },
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.weight(1f))
                        NavIconSlot(
                            tab = NavTab.DOMPET,
                            selected = selectedTab == NavTab.DOMPET,
                            showPendingDot = false,
                            onClick = {
                                if (selectedTab != NavTab.DOMPET) haptics.tabTick()
                                onSelectTab(NavTab.DOMPET)
                            },
                            modifier = Modifier.weight(1f),
                        )
                        NavIconSlot(
                            tab = NavTab.LAINNYA,
                            selected = selectedTab == NavTab.LAINNYA,
                            showPendingDot = pendingReminderCount > 0,
                            onClick = {
                                if (selectedTab != NavTab.LAINNYA) haptics.tabTick()
                                onSelectTab(NavTab.LAINNYA)
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    // Continuous pager-tracked lime indicator pill (maps page 0..3 -> 5-slot centers 0,1,3,4)
                    if (barWidthPx > 0f) {
                        val slotWidth = barWidthPx / 5f
                        val clampedPos = pagerPosition.coerceIn(0f, 3f)
                        val visualSlot = when {
                            clampedPos <= 1f -> clampedPos
                            clampedPos < 2f -> 1f + (clampedPos - 1f) * 2f
                            else -> clampedPos + 1f
                        }
                        val indicatorWidthPx = with(density) { 20.dp.toPx() }
                        val xPx = visualSlot * slotWidth + (slotWidth - indicatorWidthPx) / 2f
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(bottom = 6.dp)
                                .offset { IntOffset(xPx.roundToInt(), 0) }
                                .size(width = 20.dp, height = 3.dp)
                                .background(colors.accentLime, CircleShape),
                        )
                    }
                }
            }

            // Raised center tactile FAB with tap (<300ms) + long-press drag-or-tap (>=300ms)
            var fabPressed by remember { mutableStateOf(false) }
            val fabDepth = 4.dp
            val fabTravel by animateDpAsState(
                targetValue = if (fabPressed) fabDepth else 0.dp,
                animationSpec = if (fabPressed) YourMoneyMotion.pressDownDp else YourMoneyMotion.keycapReboundDp,
                label = "fabTravel",
            )

            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .size(width = dimens.fabSize, height = dimens.fabSize + fabDepth)
                    .onGloballyPositioned { fabCoords = it }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            fabPressed = true
                            haptics.buttonPress()

                            var timedOut = false
                            val up = try {
                                withTimeout(300L) {
                                    waitForUpOrCancellation()
                                }
                            } catch (_: PointerEventTimeoutCancellationException) {
                                timedOut = true
                                null
                            }
                            if (!timedOut) {
                                fabPressed = false
                                if (up != null) {
                                    if (latestMenuOpen) {
                                        hoveredShortcut = null
                                        latestOnMenuChange(false)
                                    } else {
                                        latestOnCatat()
                                    }
                                }
                                return@awaitEachGesture
                            }

                            // Long press activated
                            fabPressed = false
                            haptics.longPress()
                            latestOnMenuChange(true)

                            var activeHover: FabShortcut? = null
                            var draggedOutsideFab = false
                            val fabRect = fabCoords?.boundsInRoot()
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull() ?: break
                                val rootPos = fabCoords?.localToRoot(change.position) ?: Offset.Zero
                                val insideFab = fabRect?.contains(rootPos) == true
                                if (!insideFab) draggedOutsideFab = true

                                val hit = if (draggedOutsideFab && !insideFab) {
                                    shortcutBounds.entries.firstOrNull { (_, rect) ->
                                        rect.contains(rootPos)
                                    }?.key
                                } else {
                                    null
                                }

                                if (hit != activeHover) {
                                    activeHover = hit
                                    hoveredShortcut = hit
                                    if (hit != null) {
                                        haptics.tabTick()
                                    }
                                }

                                if (!change.pressed) {
                                    val chosen = activeHover
                                    hoveredShortcut = null
                                    if (chosen != null) {
                                        haptics.confirm()
                                        latestOnMenuChange(false)
                                        latestOnShortcut(chosen)
                                    } else if (draggedOutsideFab) {
                                        // Dragged away onto scrim -> dismiss
                                        latestOnMenuChange(false)
                                    }
                                    // If released right over the FAB without dragging, keep menu open in tap-to-pick mode.
                                    break
                                }
                                change.consume()
                            }
                        }
                    },
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .size(dimens.fabSize)
                        .background(colors.accentLimeLedge, CircleShape),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .size(dimens.fabSize)
                        .graphicsLayer { translationY = fabTravel.toPx() }
                        .background(colors.accentLime, CircleShape)
                        .clip(CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    AnimatedFabPlusIcon(menuOpen = fabMenuOpen, tint = colors.accentLimeInk)
                }
            }
        }
    }
}

@Composable
private fun NavIconSlot(
    tab: NavTab,
    selected: Boolean,
    showPendingDot: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.08f else 1f,
        animationSpec = YourMoneyMotion.snappySpringFloat,
        label = "navSlotScale",
    )

    Box(
        modifier = modifier
            .fillMaxHeight()
            .pressable(press = Color.Transparent, scaleDown = 0.92f, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier.graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
            contentAlignment = Alignment.Center,
        ) {
            when (tab) {
                NavTab.HOME -> AnimatedHomeIcon(selected = selected)
                NavTab.RIWAYAT -> AnimatedRiwayatIcon(selected = selected)
                NavTab.DOMPET -> AnimatedDompetIcon(selected = selected)
                NavTab.LAINNYA -> AnimatedLainnyaIcon(selected = selected)
            }
            if (showPendingDot) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 3.dp, y = (-2).dp)
                        .size(6.dp)
                        .background(YourMoneyTheme.colors.warning, CircleShape),
                )
            }
        }
    }
}
