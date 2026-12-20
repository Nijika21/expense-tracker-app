package com.nijika21.yourmoney.ui.home

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.nijika21.yourmoney.domain.ledger.BudgetHealth
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.domain.money.Rupiah
import com.nijika21.yourmoney.ui.components.CardGroup
import com.nijika21.yourmoney.ui.components.CollapsingScreenScaffold
import com.nijika21.yourmoney.ui.components.DangerButton
import com.nijika21.yourmoney.ui.components.EmptyState
import com.nijika21.yourmoney.ui.components.PrimaryButton
import com.nijika21.yourmoney.ui.components.RollingMoneyText
import com.nijika21.yourmoney.ui.components.RowDivider
import com.nijika21.yourmoney.ui.components.SectionHeader
import com.nijika21.yourmoney.ui.components.TonalButton
import com.nijika21.yourmoney.ui.components.TxRow
import com.nijika21.yourmoney.ui.components.TxRowUi
import com.nijika21.yourmoney.ui.components.cardRowShape
import com.nijika21.yourmoney.ui.components.pressable
import com.nijika21.yourmoney.ui.components.rememberCollapseSource
import com.nijika21.yourmoney.ui.components.rowPressable
import com.nijika21.yourmoney.ui.icons.YmIcon
import com.nijika21.yourmoney.ui.icons.YourMoneyIcons
import com.nijika21.yourmoney.ui.review.NotificationReviewSheet
import com.nijika21.yourmoney.ui.review.ReviewNotificationUi
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme
import com.nijika21.yourmoney.ui.tutorial.SpotlightTarget
import com.nijika21.yourmoney.ui.tutorial.spotlightTarget

@Composable
fun HomeScreen(
    state: HomeUiState,
    pendingReminderCount: Int,
    onOpenReminder: () -> Unit,
    onOpenTransaction: (String) -> Unit,
    onAnswerDuplicate: (String, Boolean) -> Unit,
    onOpenUnmatched: (String) -> Unit,
    onRefreshDetectedApps: () -> Unit = {},
    onRefreshOnResume: () -> Unit = onRefreshDetectedApps,
    onActivateDetectedWallet: (String) -> Unit = {},
    onDismissDetectedWallet: (String) -> Unit = {},
    onConfirmReview: (RawNotification, String, Jenis, String?, Long, Long, String, Boolean) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onIgnoreReview: (RawNotification, Boolean) -> Unit = { _, _ -> },
    onOpenBudget: () -> Unit = {},
    onOpenTalangan: () -> Unit = {},
    focusSpotlightHero: Boolean = false,
    bottomBarClearance: Dp = 88.dp,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val haptics = YourMoneyTheme.haptics

    val listState = rememberLazyListState()
    val collapseSource = rememberCollapseSource(listState)
    var activeReviewId by rememberSaveable { mutableStateOf<String?>(null) }
    val activeReview = state.pendingReviews.firstOrNull { it.id == activeReviewId }

    LaunchedEffect(state.pendingReviews, activeReviewId, state.loading) {
        if (activeReviewId != null && !state.loading && activeReview == null) {
            activeReviewId = null
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        onRefreshOnResume()
    }

    LaunchedEffect(focusSpotlightHero) {
        if (focusSpotlightHero) {
            listState.animateScrollToItem(0)
        }
    }

    CollapsingScreenScaffold(
        collapseSource = collapseSource,
        collapseRange = 88.dp,
        trailing = {
            ReminderIconButton(
                hasPending = pendingReminderCount > 0,
                onClick = onOpenReminder,
            )
        },
        uncollapsedTitle = {
            if (state.hariLabel.isNotEmpty()) {
                Text(
                    text = state.hariLabel,
                    style = type.rowTitle,
                    color = colors.textSecondary,
                )
            }
        },
        collapsedTitle = {
            Column {
                Text("Total saldo", style = type.rowMeta, color = colors.textSecondary)
                Text(state.totalSaldo, style = type.bodyMoney, color = colors.textPrimary)
            }
        },
        modifier = modifier,
    ) { topBarHeight ->
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                start = dimens.screenPadding,
                end = dimens.screenPadding,
                top = topBarHeight,
                bottom = bottomBarClearance,
            ),
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            val openTalanganTotal = state.openTalanganTotal?.takeIf { state.openTalanganCount > 0 }
            val hasSafeToSpend = state.safeToSpendLabel != null
            val hasOpenTalangan = openTalanganTotal != null

            item(key = "hero") {
                Spacer(Modifier.height(dimens.gapS))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .spotlightTarget(SpotlightTarget.HOME_HERO)
                        .background(colors.card, shapes.card)
                        .border(dimens.hairline, colors.border, shapes.card)
                        .padding(dimens.cardPadding),
                ) {
                    Text("Total saldo", style = type.heroLabel, color = colors.textSecondary)
                    Spacer(Modifier.height(dimens.gapXs))
                    RollingMoneyText(
                        formatted = state.totalSaldo,
                        rawValue = state.totalSaldoRaw,
                        loading = state.loading,
                        style = type.displayMoney,
                        color = colors.textPrimary,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(dimens.cardPadding))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(dimens.gapM),
                    ) {
                        StatCard(
                            label = "Masuk",
                            value = state.masukHariIni,
                            rawValue = state.masukHariIniRaw,
                            loading = state.loading,
                            valueColor = colors.masuk,
                            modifier = Modifier.weight(1f),
                        )
                        StatCard(
                            label = "Keluar",
                            value = state.keluarHariIni,
                            rawValue = state.keluarHariIniRaw,
                            loading = state.loading,
                            valueColor = colors.keluar,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    state.koreksiHariIni?.let {
                        Spacer(Modifier.height(dimens.gapM))
                        Text("Koreksi $it", style = type.rowMeta, color = colors.koreksi)
                    }
                }
                Spacer(Modifier.height(if (hasSafeToSpend || hasOpenTalangan) dimens.gapM else dimens.gapL))
            }

            state.safeToSpendLabel?.let { safeLabel ->
                item(key = "safeToSpend") {
                    val safeColor = when (state.safeToSpendHealth) {
                        BudgetHealth.HEALTHY -> colors.masuk
                        BudgetHealth.CAUTION -> colors.warning
                        BudgetHealth.OVER -> colors.keluar
                    }
                    CardGroup(bordered = false) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = dimens.touchTarget)
                                .rowPressable(shape = shapes.card, onClick = onOpenBudget)
                                .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Aman hari ini",
                                    style = type.rowMeta,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                )
                                state.safeToSpendDetail?.let { detail ->
                                    Text(
                                        text = " · $detail",
                                        style = type.rowMeta,
                                        color = colors.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Spacer(Modifier.width(dimens.gapM))
                            Text(
                                text = safeLabel,
                                style = type.bodyMoney,
                                color = safeColor,
                                maxLines = 1,
                                softWrap = false,
                            )
                            Spacer(Modifier.width(dimens.gapXs))
                            YmIcon(YourMoneyIcons.ChevronRight, tint = colors.textMuted, size = 16.dp)
                        }
                    }
                    Spacer(Modifier.height(if (hasOpenTalangan) dimens.gapM else dimens.gapL))
                }
            }

            openTalanganTotal?.let { total ->
                item(key = "openTalangan") {
                    CardGroup(bordered = false) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = dimens.rowMinHeight)
                                .rowPressable(shape = shapes.card, onClick = onOpenTalangan)
                                .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
                            ) {
                                Text(
                                    text = "Talangan belum lunas",
                                    style = type.rowTitle,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${state.openTalanganCount} transaksi",
                                    style = type.caption,
                                    color = colors.textMuted,
                                    maxLines = 1,
                                )
                            }
                            Spacer(Modifier.width(dimens.gapM))
                            Text(
                                text = total,
                                style = type.bodyMoney,
                                color = colors.warning,
                                maxLines = 1,
                                softWrap = false,
                            )
                            Spacer(Modifier.width(dimens.gapS))
                            YmIcon(YourMoneyIcons.ChevronRight, tint = colors.textMuted, size = 16.dp)
                        }
                    }
                    Spacer(Modifier.height(dimens.gapL))
                }
            }

            state.detectedNewApp?.let { app ->
                item(key = "detected_${app.presetId}") {
                    DetectedNewAppCard(
                        app = app,
                        onAdd = {
                            haptics.confirm()
                            onActivateDetectedWallet(app.presetId)
                        },
                        onDismiss = {
                            haptics.reject()
                            onDismissDetectedWallet(app.presetId)
                        },
                    )
                    Spacer(Modifier.height(dimens.gapL))
                }
            }

            if (state.pendingReviews.isNotEmpty()) {
                item(key = "reviews") {
                    SectionHeader("Perlu dicek")
                    Spacer(Modifier.height(dimens.gapS))
                    CardGroup(modifier = Modifier.animateContentSize()) {
                        val lastIndex = state.pendingReviews.lastIndex
                        state.pendingReviews.forEachIndexed { index, item ->
                            if (index > 0) RowDivider()
                            ReviewNotificationRow(
                                item = item,
                                shape = cardRowShape(index, lastIndex),
                                onClick = { activeReviewId = item.id },
                            )
                        }
                    }
                    Spacer(Modifier.height(dimens.gapL))
                }
            }

            if (state.duplicateQuestions.isNotEmpty()) {
                item(key = "dup") {
                    SectionHeader("Transaksi ganda?")
                    Spacer(Modifier.height(dimens.gapS))
                    CardGroup(modifier = Modifier.animateContentSize()) {
                        state.duplicateQuestions.forEachIndexed { index, row ->
                            if (index > 0) RowDivider()
                            DuplicateRow(
                                row = row,
                                onAnswer = { id, same ->
                                    if (same) haptics.reject() else haptics.confirm()
                                    onAnswerDuplicate(id, same)
                                },
                            )
                        }
                    }
                    Spacer(Modifier.height(dimens.gapL))
                }
            }

            if (state.unmatched.isNotEmpty()) {
                item(key = "unmatched") {
                    SectionHeader("Perlu dicocokkan")
                    Spacer(Modifier.height(dimens.gapS))
                    TxCardGroup(state.unmatched, onOpenUnmatched)
                    Spacer(Modifier.height(dimens.gapL))
                }
            }

            if (state.hariKosong) {
                if (!state.loading) {
                    item(key = "empty") {
                        EmptyState("Belum ada transaksi hari ini.")
                    }
                }
            } else {
                val hasNonTunai = state.nonTunaiOtomatis.isNotEmpty() || state.nonTunaiManual.isNotEmpty()
                val hasTunai = state.tunaiManual.isNotEmpty() || state.tunaiOtomatis.isNotEmpty()

                if (hasNonTunai) {
                    item(key = "nonTunai") {
                        SectionHeader("Non-tunai")
                        Spacer(Modifier.height(dimens.gapS))
                        SplitTxSection(
                            primaryRows = state.nonTunaiOtomatis,
                            secondaryRows = state.nonTunaiManual,
                            secondaryLabel = "Manual",
                            secondaryPillBg = colors.pillManualBg,
                            secondaryPillTeks = colors.pillManualTeks,
                            onClick = onOpenTransaction,
                            shape = shapes.card,
                        )
                        Spacer(Modifier.height(dimens.gapL))
                    }
                }

                if (hasTunai) {
                    item(key = "tunai") {
                        SectionHeader("Tunai")
                        Spacer(Modifier.height(dimens.gapS))
                        SplitTxSection(
                            primaryRows = state.tunaiManual,
                            secondaryRows = state.tunaiOtomatis,
                            secondaryLabel = "Otomatis",
                            secondaryPillBg = colors.pillOtomatisBg,
                            secondaryPillTeks = colors.pillOtomatisTeks,
                            onClick = onOpenTransaction,
                            shape = shapes.card,
                        )
                        Spacer(Modifier.height(dimens.gapM))
                    }
                }
            }
        }
    }

    activeReview?.let { item ->
        NotificationReviewSheet(
            item = item,
            activeWallets = state.activeWalletChoices,
            onConfirm = { raw, walletId, jenis, walletTujuanId, nominal, biayaAdmin, keterangan, rememberPattern ->
                onConfirmReview(raw, walletId, jenis, walletTujuanId, nominal, biayaAdmin, keterangan, rememberPattern)
                activeReviewId = null
            },
            onIgnore = { raw, rememberIgnore ->
                onIgnoreReview(raw, rememberIgnore)
                activeReviewId = null
            },
            onDismiss = { activeReviewId = null },
        )
    }
}

@Composable
private fun DetectedNewAppCard(
    app: DetectedNewAppUi,
    onAdd: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes

    CardGroup {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(dimens.cardPadding),
            verticalArrangement = Arrangement.spacedBy(dimens.gapS),
        ) {
            Text(
                text = "${app.nama} terdeteksi",
                style = type.rowTitle,
                color = colors.textPrimary,
            )
            Text(
                text = "Tambahkan ke dompet untuk mencatat notifikasi transaksi otomatis.",
                style = type.caption,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(dimens.gapXs))
            Row(horizontalArrangement = Arrangement.spacedBy(dimens.gapM)) {
                TonalButton(
                    text = "Abaikan",
                    shape = shapes.controlCompact,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                PrimaryButton(
                    text = "Tambahkan",
                    shape = shapes.controlCompact,
                    onClick = onAdd,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun ReviewNotificationRow(
    item: ReviewNotificationUi,
    shape: Shape,
    onClick: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = dimens.rowMinHeight)
            .rowPressable(shape = shape, onClick = onClick)
            .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
        ) {
            Text(
                text = item.draft.suggestedKeterangan.ifBlank { item.walletName },
                style = type.rowTitle,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${item.walletName} · ${item.timeLabel}",
                style = type.rowMeta,
                color = colors.warning,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(dimens.gapM))
        item.draft.suggestedNominal?.takeIf { it > 0L }?.let { nominal ->
            Text(
                text = Rupiah.grouped(nominal),
                style = type.bodyMoney,
                color = colors.textPrimary,
            )
            Spacer(Modifier.width(dimens.gapS))
        }
        YmIcon(YourMoneyIcons.ChevronRight, tint = colors.textMuted, size = 16.dp)
    }
}

@Composable
private fun StatCard(
    label: String,
    value: String,
    rawValue: Long,
    loading: Boolean,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    Column(
        modifier = modifier
            .background(colors.surface, YourMoneyTheme.shapes.controlCompact)
            .padding(dimens.gapM),
        verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
    ) {
        Text(label.uppercase(), style = type.statLabel, color = colors.textSecondary)
        RollingMoneyText(
            formatted = value,
            rawValue = rawValue,
            loading = loading,
            style = type.statMoney,
            color = valueColor,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun SplitTxSection(
    primaryRows: List<TxRowUi>,
    secondaryRows: List<TxRowUi>,
    secondaryLabel: String,
    secondaryPillBg: Color,
    secondaryPillTeks: Color,
    onClick: (String) -> Unit,
    shape: Shape = YourMoneyTheme.shapes.card,
) {
    val dimens = YourMoneyTheme.dimens
    Column(modifier = Modifier.animateContentSize()) {
        if (primaryRows.isNotEmpty()) {
            TxCardGroup(primaryRows, onClick, shape = shape)
        }
        if (secondaryRows.isNotEmpty()) {
            if (primaryRows.isNotEmpty()) Spacer(Modifier.height(dimens.cardPadding))
            SubLabelPill(secondaryLabel, secondaryPillBg, secondaryPillTeks)
            Spacer(Modifier.height(dimens.gapS))
            TxCardGroup(secondaryRows, onClick, shape = shape)
        }
    }
}

@Composable
private fun SubLabelPill(label: String, pillBg: Color, pillTeks: Color) {
    Text(
        text = label,
        style = YourMoneyTheme.typography.pillLabel,
        color = pillTeks,
        modifier = Modifier
            .background(pillBg, YourMoneyTheme.shapes.chip)
            .padding(horizontal = YourMoneyTheme.dimens.gapM, vertical = YourMoneyTheme.dimens.gapXs),
    )
}

@Composable
private fun TxCardGroup(
    rows: List<TxRowUi>,
    onClick: (String) -> Unit,
    shape: Shape = YourMoneyTheme.shapes.card,
) {
    CardGroup(shape = shape, modifier = Modifier.animateContentSize()) {
        val lastIndex = rows.lastIndex
        rows.forEachIndexed { index, row ->
            if (index > 0) RowDivider()
            TxRow(row = row, onClick = onClick, shape = cardRowShape(index, lastIndex))
        }
    }
}

@Composable
private fun DuplicateRow(row: DuplicateRowUi, onAnswer: (String, Boolean) -> Unit) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(dimens.cardPadding),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                row.keterangan,
                style = type.rowTitle,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            Text(row.amount, style = type.bodyMoney, color = colors.textPrimary)
        }
        Spacer(Modifier.height(dimens.gapXs))
        Text(row.meta, style = type.rowMeta, color = colors.textMuted)
        Spacer(Modifier.height(dimens.gapS))
        row.twin?.let { twin ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surface, shapes.controlCompact)
                    .padding(dimens.gapM),
                verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
            ) {
                Text("Mirip dengan", style = type.caption, color = colors.textMuted)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = twin.keterangan,
                        style = type.caption,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(dimens.gapS))
                    Text(
                        text = twin.amount,
                        style = type.caption,
                        color = colors.textSecondary,
                    )
                }
                Text(twin.meta, style = type.caption, color = colors.textMuted)
            }
            Spacer(Modifier.height(dimens.gapS))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(dimens.gapM)) {
            DangerButton(
                text = "Hapus satu",
                shape = shapes.controlCompact,
                onClick = { onAnswer(row.id, true) },
                modifier = Modifier.weight(1f),
            )
            TonalButton(
                text = "Bukan ganda",
                shape = shapes.controlCompact,
                onClick = { onAnswer(row.id, false) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ReminderIconButton(
    hasPending: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    Box(
        modifier = modifier
            .size(YourMoneyTheme.dimens.touchTarget)
            .semantics {
                contentDescription = if (hasPending) "Pengingat tunai tertunda" else "Pengaturan pengingat"
            }
            .pressable(shape = YourMoneyTheme.shapes.controlCompact, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        YmIcon(
            icon = YourMoneyIcons.Bell,
            tint = if (hasPending) colors.textPrimary else colors.textSecondary,
        )
        if (hasPending) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-8).dp, y = 8.dp)
                    .size(YourMoneyTheme.dimens.dotSize)
                    .background(colors.warning, CircleShape),
            )
        }
    }
}
