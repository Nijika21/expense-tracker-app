package com.nijika21.yourmoney.ui.tutorial

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.nijika21.yourmoney.ui.components.PrimaryButton
import com.nijika21.yourmoney.ui.components.TonalButton
import com.nijika21.yourmoney.ui.components.pressable
import com.nijika21.yourmoney.ui.nav.NavTab
import com.nijika21.yourmoney.ui.theme.YourMoneyMotion
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme
import kotlin.math.roundToInt

@Immutable
data class SpotlightStep(
    val target: SpotlightTarget,
    val tab: NavTab,
    val title: String,
    val body: String,
    val requiresFabMenu: Boolean = false,
)

val TutorialSteps: List<SpotlightStep> = listOf(
    SpotlightStep(
        target = SpotlightTarget.HOME_HERO,
        tab = NavTab.HOME,
        title = "Ringkasan saldo real-time",
        body = "Lihat total saldo seluruh dompet serta total pemasukan dan pengeluaran hari ini.",
    ),
    SpotlightStep(
        target = SpotlightTarget.FAB_BUTTON,
        tab = NavTab.HOME,
        title = "Tombol cepat",
        body = "Ketuk untuk mencatat pengeluaran tunai. Tekan dan tahan untuk membuka pintasan lainnya.",
    ),
    SpotlightStep(
        target = SpotlightTarget.FAB_SHORTCUT_CARD,
        tab = NavTab.HOME,
        title = "Pintasan catatan",
        body = "Pilih catatan non-tunai, uang masuk, samakan saldo, atau jawab pengingat malam.",
        requiresFabMenu = true,
    ),
    SpotlightStep(
        target = SpotlightTarget.BOTTOM_NAV_BAR,
        tab = NavTab.HOME,
        title = "Pindah tab dengan mudah",
        body = "Ketuk ikon di bawah atau geser layar ke kiri dan kanan untuk berpindah halaman.",
    ),
    SpotlightStep(
        target = SpotlightTarget.RIWAYAT_FILTER,
        tab = NavTab.RIWAYAT,
        title = "Cari & saring riwayat",
        body = "Temukan transaksi berdasarkan nama, jenis, dompet, atau urutkan dari nominal terbesar.",
    ),
    SpotlightStep(
        target = SpotlightTarget.DOMPET_SAMAKAN,
        tab = NavTab.DOMPET,
        title = "Samakan saldo fisik",
        body = "Cocokkan perkiraan saldo di aplikasi dengan uang tunai atau rekening Anda kapan saja.",
    ),
)

/** Interactive 6-step spotlight scrim + collision-safe tooltip overlay. */
@Composable
fun SpotlightTutorialOverlay(
    stepIndex: Int,
    registry: SpotlightRegistry,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeIndex = stepIndex.coerceIn(0, TutorialSteps.lastIndex)
    val step = TutorialSteps[safeIndex]
    val targetRect = registry.rects[step.target]

    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val haptics = YourMoneyTheme.haptics
    val density = LocalDensity.current

    BackHandler {
        if (safeIndex > 0) onPrev() else onFinish()
    }

    var settledOnce by remember { mutableStateOf(false) }
    val animatedRect = remember { Animatable(Rect.Zero, Rect.VectorConverter) }

    LaunchedEffect(targetRect, safeIndex) {
        if (targetRect == null) return@LaunchedEffect
        if (!settledOnce) {
            animatedRect.snapTo(targetRect)
            settledOnce = true
        } else {
            animatedRect.animateTo(
                targetValue = targetRect,
                animationSpec = tween(
                    durationMillis = YourMoneyMotion.ROUTE_ENTER_MS,
                    easing = YourMoneyMotion.EmphasizedDecelerate,
                ),
            )
        }
    }

    val systemPadding = WindowInsets.systemBars.asPaddingValues()
    val safeTopPx = with(density) { (systemPadding.calculateTopPadding() + dimens.gapS).toPx() }
    val safeBottomInsetPx = with(density) { (systemPadding.calculateBottomPadding() + dimens.gapM).toPx() }
    val screenPadPx = with(density) { dimens.screenPadding.roundToPx() }
    val cutoutPadPx = with(density) { dimens.gapS.toPx() }
    val cutoutRadiusPx = with(density) { 20.dp.toPx() }
    val ringWidthPx = with(density) { 2.dp.toPx() }
    val caretSizePx = with(density) { 10.dp.toPx() }
    val caretGapPx = with(density) { 12.dp.toPx() }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val maxWidthPx = constraints.maxWidth.toFloat()
        val maxHeightPx = constraints.maxHeight.toFloat()
        val safeBottomPx = (maxHeightPx - safeBottomInsetPx).coerceAtLeast(safeTopPx + 1f)

        val currentRect = animatedRect.value
        val hasCutout = settledOnce && !currentRect.isEmpty
        val cutout = if (hasCutout) {
            Rect(
                left = (currentRect.left - cutoutPadPx).coerceAtLeast(0f),
                top = (currentRect.top - cutoutPadPx).coerceAtLeast(0f),
                right = (currentRect.right + cutoutPadPx).coerceAtMost(maxWidthPx),
                bottom = (currentRect.bottom + cutoutPadPx).coerceAtMost(maxHeightPx),
            )
        } else {
            Rect.Zero
        }

        // Scrim blocks touches underneath so the user cannot accidentally fire hidden targets.
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent().changes.forEach { it.consume() }
                        }
                    }
                },
        ) {
            val scrimColor = colors.background.copy(alpha = 0.78f)
            if (hasCutout && cutout.width > 0f && cutout.height > 0f) {
                val path = Path().apply {
                    addRoundRect(
                        RoundRect(
                            rect = cutout,
                            cornerRadius = CornerRadius(cutoutRadiusPx, cutoutRadiusPx),
                        ),
                    )
                }
                clipPath(path, clipOp = ClipOp.Difference) {
                    drawRect(scrimColor)
                }
                drawRoundRect(
                    color = colors.accentLime,
                    topLeft = Offset(cutout.left, cutout.top),
                    size = Size(cutout.width, cutout.height),
                    cornerRadius = CornerRadius(cutoutRadiusPx, cutoutRadiusPx),
                    style = Stroke(width = ringWidthPx),
                )
            } else {
                drawRect(scrimColor)
            }
        }

        var placedCardX by remember { mutableIntStateOf(0) }
        var placedCardY by remember { mutableIntStateOf(0) }
        var placedCardWidth by remember { mutableIntStateOf(0) }
        var placedCardHeight by remember { mutableIntStateOf(0) }
        var placedBelow by remember { mutableStateOf(true) }

        // Draw directional caret anchored cleanly against tooltip edge.
        if (hasCutout && placedCardWidth > 0) {
            val caretTipX = cutout.center.x.coerceIn(
                placedCardX + with(density) { 28.dp.toPx() },
                placedCardX + placedCardWidth - with(density) { 28.dp.toPx() },
            )
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cardTop = placedCardY.toFloat()
                val cardBottom = (placedCardY + placedCardHeight).toFloat()
                val caretPath = Path().apply {
                    if (placedBelow && cardTop >= cutout.bottom) {
                        moveTo(caretTipX - caretSizePx, cardTop + 1f)
                        lineTo(caretTipX, (cardTop - caretSizePx).coerceAtLeast(cutout.bottom + 2f))
                        lineTo(caretTipX + caretSizePx, cardTop + 1f)
                        close()
                    } else if (!placedBelow && cardBottom <= cutout.top) {
                        moveTo(caretTipX - caretSizePx, cardBottom - 1f)
                        lineTo(caretTipX, (cardBottom + caretSizePx).coerceAtMost(cutout.top - 2f))
                        lineTo(caretTipX + caretSizePx, cardBottom - 1f)
                        close()
                    }
                }
                if (!caretPath.isEmpty) {
                    drawPath(caretPath, color = colors.cardElevated)
                }
            }
        }

        Layout(
            content = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.cardElevated, shapes.card)
                        .border(dimens.hairline, colors.borderStrong, shapes.card)
                        .padding(dimens.cardPadding),
                    verticalArrangement = Arrangement.spacedBy(dimens.gapM),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${safeIndex + 1} dari ${TutorialSteps.size}",
                            style = type.caption.copy(fontWeight = FontWeight.W700),
                            color = colors.accentLime,
                        )
                        Spacer(Modifier.weight(1f))
                        Box(
                            modifier = Modifier
                                .heightIn(min = dimens.touchTarget)
                                .semantics { contentDescription = "Lewati panduan" }
                                .pressable(shape = shapes.chip) {
                                    haptics.tabTick()
                                    onFinish()
                                }
                                .padding(horizontal = dimens.gapM),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Lewati",
                                style = type.label.copy(fontWeight = FontWeight.W600),
                                color = colors.textSecondary,
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(dimens.gapXs)) {
                        Text(
                            text = step.title,
                            style = type.sectionTitle,
                            color = colors.textPrimary,
                        )
                        Text(
                            text = step.body,
                            style = type.body,
                            color = colors.textSecondary,
                        )
                    }

                    val isLast = safeIndex == TutorialSteps.lastIndex
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(dimens.gapS),
                    ) {
                        if (safeIndex > 0) {
                            TonalButton(
                                text = "Kembali",
                                onClick = {
                                    haptics.tabTick()
                                    onPrev()
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        PrimaryButton(
                            text = if (isLast) "Selesai" else "Lanjut",
                            onClick = {
                                if (isLast) {
                                    haptics.confirm()
                                    onFinish()
                                } else {
                                    haptics.buttonPress()
                                    onNext()
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            },
        ) { measurables, layoutConstraints ->
            val maxCardWidth = (layoutConstraints.maxWidth - screenPadPx * 2).coerceAtLeast(1)
            val cardPlaceable = measurables.first().measure(
                Constraints(maxWidth = maxCardWidth),
            )
            val cw = cardPlaceable.width
            val ch = cardPlaceable.height

            val cx = if (hasCutout) {
                (cutout.center.x - cw / 2f).roundToInt()
                    .coerceIn(screenPadPx, (layoutConstraints.maxWidth - screenPadPx - cw).coerceAtLeast(screenPadPx))
            } else {
                screenPadPx
            }

            val spaceBelow = if (hasCutout) safeBottomPx - cutout.bottom - caretGapPx else 0f
            val spaceAbove = if (hasCutout) cutout.top - safeTopPx - caretGapPx else 0f
            val preferBelow = !hasCutout || spaceBelow >= ch || spaceBelow >= spaceAbove

            val rawY = if (!hasCutout) {
                ((safeTopPx + safeBottomPx - ch) / 2f).roundToInt()
            } else if (preferBelow) {
                (cutout.bottom + caretGapPx).roundToInt()
            } else {
                (cutout.top - caretGapPx - ch).roundToInt()
            }

            val minY = safeTopPx.roundToInt()
            val maxY = (safeBottomPx - ch).roundToInt().coerceAtLeast(minY)
            val cy = rawY.coerceIn(minY, maxY)

            placedCardX = cx
            placedCardY = cy
            placedCardWidth = cw
            placedCardHeight = ch
            placedBelow = preferBelow

            layout(layoutConstraints.maxWidth, layoutConstraints.maxHeight) {
                cardPlaceable.placeRelative(cx, cy)
            }
        }
    }
}
