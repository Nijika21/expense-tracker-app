package com.nijika21.yourmoney.ui.nav

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import com.nijika21.yourmoney.ui.tutorial.SpotlightTarget
import com.nijika21.yourmoney.ui.tutorial.spotlightTarget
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
    pagerPosition: () -> Float,
    pendingReminderCount: Int,
    fabMenuOpen: Boolean,
    showPermissionDot: Boolean = false,
    suppressScrim: Boolean = false,
    hasNonCashWallets: Boolean = true,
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
        // Scrim & unified popup card live in the same Window as the FAB so
        // continuous press-drag-release gestures never cancel across window bounds.
        AnimatedVisibility(
            visible = fabMenuOpen && !suppressScrim,
            enter = fadeIn(tween(YourMoneyMotion.COLOR_MS)),
            exit = fadeOut(tween(220)),
            modifier = Modifier.fillMaxSize().zIndex(1f),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.background.copy(alpha = 0.72f))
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

        // Unified elevated popup card anchored cleanly centered above the raised FAB
        AnimatedVisibility(
            visible = fabMenuOpen,
            enter = fadeIn(tween(YourMoneyMotion.MODAL_EXIT_MS)) +
                slideInVertically(tween(YourMoneyMotion.MODAL_ENTER_MS, easing = YourMoneyMotion.EmphasizedDecelerate)) { it / 5 } +
                scaleIn(
                    tween(YourMoneyMotion.MODAL_ENTER_MS, easing = YourMoneyMotion.EmphasizedDecelerate),
                    initialScale = 0.90f,
                    transformOrigin = TransformOrigin(0.5f, 1f),
                ),
            exit = fadeOut(tween(220)) +
                slideOutVertically(tween(YourMoneyMotion.MODAL_EXIT_MS, easing = YourMoneyMotion.EmphasizedAccelerate)) { it / 6 } +
                scaleOut(
                    tween(YourMoneyMotion.MODAL_EXIT_MS, easing = YourMoneyMotion.EmphasizedAccelerate),
                    targetScale = 0.92f,
                    transformOrigin = TransformOrigin(0.5f, 1f),
                ),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = dimens.navHeight + dimens.fabSize / 2 + dimens.gapM)
                .zIndex(2f),
        ) {
            val shapes = YourMoneyTheme.shapes
            Column(
                modifier = Modifier
                    .width(248.dp)
                    .spotlightTarget(SpotlightTarget.FAB_SHORTCUT_CARD)
                    .background(colors.card, shapes.card)
                    .border(dimens.hairline, colors.borderStrong, shapes.card)
                    .clip(shapes.card),
            ) {
                val shortcuts = if (hasNonCashWallets) {
                    FabShortcut.entries
                } else {
                    FabShortcut.entries.filterNot { it == FabShortcut.NON_TUNAI }
                }
                shortcuts.forEachIndexed { index, shortcut ->
                    if (index > 0) RowDivider()
                    val highlighted = hoveredShortcut == shortcut
                    val showDot = shortcut == FabShortcut.JAWAB_PENGINGAT && pendingReminderCount > 0
                    val rowBg by animateColorAsState(
                        targetValue = if (highlighted) colors.cardElevated else Color.Transparent,
                        animationSpec = tween(YourMoneyMotion.COLOR_MS),
                        label = "shortcutRowBg",
                    )
                    val contentTint by animateColorAsState(
                        targetValue = if (highlighted) colors.accentLime else colors.textPrimary,
                        animationSpec = tween(YourMoneyMotion.COLOR_MS),
                        label = "shortcutRowTint",
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { shortcutBounds[shortcut] = it.boundsInRoot() }
                            .heightIn(min = dimens.rowMinHeight)
                            .pressable(
                                fill = rowBg,
                                scaleDown = 1f,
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
                            tint = contentTint,
                            size = 20.dp,
                        )
                        Spacer(Modifier.width(dimens.gapM))
                        Text(
                            text = shortcut.label,
                            style = YourMoneyTheme.typography.rowTitle,
                            color = contentTint,
                            modifier = Modifier.weight(1f),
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
                        .spotlightTarget(SpotlightTarget.BOTTOM_NAV_BAR)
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
                            onClick = { onSelectTab(NavTab.HOME) },
                            modifier = Modifier.weight(1f),
                        )
                        NavIconSlot(
                            tab = NavTab.RIWAYAT,
                            selected = selectedTab == NavTab.RIWAYAT,
                            showPendingDot = false,
                            onClick = { onSelectTab(NavTab.RIWAYAT) },
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.weight(1f))
                        NavIconSlot(
                            tab = NavTab.DOMPET,
                            selected = selectedTab == NavTab.DOMPET,
                            showPendingDot = false,
                            onClick = { onSelectTab(NavTab.DOMPET) },
                            modifier = Modifier.weight(1f),
                        )
                        NavIconSlot(
                            tab = NavTab.LAINNYA,
                            selected = selectedTab == NavTab.LAINNYA,
                            showPendingDot = pendingReminderCount > 0,
                            showPermissionDot = showPermissionDot,
                            onClick = { onSelectTab(NavTab.LAINNYA) },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    // Continuous pager-tracked lime indicator pill read inside offset {} (zero recomposition).
                    if (barWidthPx > 0f) {
                        val indicatorWidthPx = with(density) { 20.dp.toPx() }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(bottom = 4.dp)
                                .offset {
                                    val slotWidth = barWidthPx / 5f
                                    val clampedPos = pagerPosition().coerceIn(0f, 3f)
                                    val visualSlot = when {
                                        clampedPos <= 1f -> clampedPos
                                        clampedPos < 2f -> 1f + (clampedPos - 1f) * 2f
                                        else -> clampedPos + 1f
                                    }
                                    val xPx = visualSlot * slotWidth + (slotWidth - indicatorWidthPx) / 2f
                                    IntOffset(xPx.roundToInt(), 0)
                                }
                                .size(width = 20.dp, height = 4.dp)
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
                    .semantics { contentDescription = "Catat transaksi" }
                    .spotlightTarget(SpotlightTarget.FAB_BUTTON)
                    .onGloballyPositioned { fabCoords = it }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            fabPressed = true
                            haptics.buttonPress()

                            try {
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
                                val fabRect = fabCoords?.takeIf { it.isAttached }?.boundsInRoot()
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull() ?: break
                                    val attachedCoords = fabCoords?.takeIf { it.isAttached } ?: break
                                    val rootPos = attachedCoords.localToRoot(change.position)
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
                                        if (chosen != null && change.changedToUp()) {
                                            haptics.confirm()
                                            latestOnMenuChange(false)
                                            latestOnShortcut(chosen)
                                        } else if (draggedOutsideFab || !change.changedToUp()) {
                                            latestOnMenuChange(false)
                                        }
                                        break
                                    }
                                    change.consume()
                                }
                            } finally {
                                fabPressed = false
                                hoveredShortcut = null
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
    showPermissionDot: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = YourMoneyTheme.haptics
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.08f else 1f,
        animationSpec = YourMoneyMotion.snappySpringFloat,
        label = "navSlotScale",
    )

    val tabLabel = when (tab) {
        NavTab.HOME -> "Beranda"
        NavTab.RIWAYAT -> "Riwayat"
        NavTab.DOMPET -> "Dompet"
        NavTab.LAINNYA -> "Lainnya"
    }

    Box(
        modifier = modifier
            .fillMaxHeight()
            .semantics { contentDescription = tabLabel }
            .pressable(press = Color.Transparent, scaleDown = 0.92f) {
                if (!selected) haptics.tabTick()
                onClick()
            },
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
            if (showPermissionDot || showPendingDot) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 4.dp, y = (-4).dp)
                        .size(YourMoneyTheme.dimens.dotSize)
                        .background(
                            if (showPermissionDot) YourMoneyTheme.colors.danger else YourMoneyTheme.colors.warning,
                            CircleShape,
                        ),
                )
            }
        }
    }
}
