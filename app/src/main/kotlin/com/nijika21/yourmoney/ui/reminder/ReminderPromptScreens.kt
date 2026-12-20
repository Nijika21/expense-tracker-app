package com.nijika21.yourmoney.ui.reminder

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nijika21.yourmoney.domain.money.Rupiah
import com.nijika21.yourmoney.platform.notification.ReminderNotifier
import com.nijika21.yourmoney.ui.components.CardGroup
import com.nijika21.yourmoney.ui.components.CollapsingLargeTitle
import com.nijika21.yourmoney.ui.components.CollapsingScreenScaffold
import com.nijika21.yourmoney.ui.components.PrimaryButton
import com.nijika21.yourmoney.ui.components.RowDivider
import com.nijika21.yourmoney.ui.components.TonalButton
import com.nijika21.yourmoney.ui.components.cardRowShape
import com.nijika21.yourmoney.ui.components.pressable
import com.nijika21.yourmoney.ui.components.rememberCollapseSource
import com.nijika21.yourmoney.ui.components.rowPressable
import com.nijika21.yourmoney.ui.icons.YmIcon
import com.nijika21.yourmoney.ui.icons.YourMoneyIcons
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme

/**
 * Screen 03 — Pengingat Malam.
 * Shown when the user taps the ongoing silent notification or opens a pending day.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PengingatMalamScreen(
    state: ReminderPromptUiState,
    onCatatSekarang: () -> Unit,
    onTidakAdaPengeluaran: () -> Unit,
    onSnooze: (Int) -> Unit,
    onOpenAntrean: () -> Unit,
    onTutup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val haptics = YourMoneyTheme.haptics

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = dimens.screenPadding),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = dimens.gapS),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(dimens.touchTarget)
                    .semantics { contentDescription = "Tutup" }
                    .pressable(shape = shapes.controlCompact, onClick = onTutup),
                contentAlignment = Alignment.Center,
            ) {
                YmIcon(YourMoneyIcons.Close, tint = colors.textPrimary)
            }
            Spacer(Modifier.weight(1f))
            if (!state.isToday) {
                Text(
                    state.activeDateLabel,
                    style = type.label,
                    color = colors.accentLime,
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.Start,
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(colors.accentLime, shapes.segmentTrack),
                contentAlignment = Alignment.Center,
            ) {
                YmIcon(
                    icon = YourMoneyIcons.Bell,
                    tint = colors.accentLimeInk,
                    size = 24.dp,
                )
            }

            Spacer(Modifier.height(dimens.gapL))

            Text(
                if (state.isToday) {
                    "Ada pengeluaran tunai hari ini?"
                } else {
                    "Ada pengeluaran tunai ${state.activeDateLabel}?"
                },
                style = type.screenTitle,
                color = colors.textPrimary,
            )

            state.overdueBanner?.let { banner ->
                Spacer(Modifier.height(dimens.gapL))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressable(
                            shape = shapes.controlCompact,
                            fill = colors.hintNonTunaiBg,
                            onClick = onOpenAntrean,
                        )
                        .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        banner,
                        style = type.label,
                        color = colors.hintNonTunaiTeks,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(dimens.gapS))
                    YmIcon(
                        icon = YourMoneyIcons.ChevronRight,
                        tint = colors.hintNonTunaiTeks,
                        size = 16.dp,
                    )
                }
            }

            Spacer(Modifier.height(dimens.gapXl))

            PrimaryButton(
                text = "Catat",
                onClick = onCatatSekarang,
                shape = shapes.ctaLime,
            )

            Spacer(Modifier.height(dimens.gapM))

            TonalButton(
                text = "Tidak ada",
                onClick = onTidakAdaPengeluaran,
            )

            Spacer(Modifier.height(dimens.gapL))

            Text(
                "Tunda",
                style = type.caption,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(dimens.gapS))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(dimens.gapS),
                verticalArrangement = Arrangement.spacedBy(dimens.gapS),
            ) {
                state.snoozePresets.forEach { minutes ->
                    Text(
                        ReminderNotifier.formatSnoozeShort(minutes),
                        style = type.label,
                        color = colors.textPrimary,
                        modifier = Modifier
                            .pressable(
                                shape = shapes.chip,
                                fill = colors.tonalFace,
                                onClick = {
                                    haptics.confirm()
                                    onSnooze(minutes)
                                },
                            )
                            .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                    )
                }
            }

            Spacer(Modifier.height(dimens.gapL))
        }
    }
}

/**
 * Screen 11 — Konfirmasi Nol.
 */
@Composable
fun KonfirmasiNolScreen(
    state: ReminderPromptUiState,
    onAdaSayaMauCatat: () -> Unit,
    onYaTandaiNol: () -> Unit,
    onKembali: () -> Unit,
    modifier: Modifier = Modifier,
    onTandaiTercatat: () -> Unit = {},
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val haptics = YourMoneyTheme.haptics
    val hasCashExpense = state.cashKeluarActiveDayRaw > 0L

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = dimens.screenPadding),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = dimens.gapS),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(dimens.touchTarget)
                    .pressable(shape = shapes.controlCompact, onClick = onKembali),
                contentAlignment = Alignment.Center,
            ) {
                YmIcon(YourMoneyIcons.ArrowBack, tint = colors.textPrimary)
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                if (state.isToday) {
                    "Tidak ada pengeluaran tunai hari ini?"
                } else {
                    "Tidak ada pengeluaran tunai pada ${state.activeDateLabel}?"
                },
                style = type.screenTitle,
                color = colors.textPrimary,
            )

            Spacer(Modifier.height(dimens.gapS))

            Text(
                "Termasuk parkir, jajan, atau transportasi?",
                style = type.body,
                color = colors.textSecondary,
            )

            Spacer(Modifier.height(dimens.gapL))

            CardGroup(bordered = false) {
                SummaryLine(
                    label = "Tunai keluar",
                    value = state.cashKeluarActiveDay,
                )
                RowDivider()
                SummaryLine(
                    label = "Saldo tunai",
                    value = state.saldoTunai,
                )
            }

            if (hasCashExpense) {
                Spacer(Modifier.height(dimens.gapM))
                Text(
                    text = "Sudah ada pengeluaran tunai ${Rupiah.format(state.cashKeluarActiveDayRaw)} di hari ini. Tidak bisa ditandai Rp 0.",
                    style = type.caption,
                    color = colors.warning,
                )
            }

            Spacer(Modifier.height(dimens.gapXl))

            if (hasCashExpense) {
                PrimaryButton(
                    text = "Tandai sudah tercatat",
                    onClick = {
                        haptics.confirm()
                        onTandaiTercatat()
                    },
                    shape = shapes.ctaLime,
                )
                Spacer(Modifier.height(dimens.gapM))
                TonalButton(
                    text = "Catat pengeluaran",
                    onClick = onAdaSayaMauCatat,
                )
            } else {
                PrimaryButton(
                    text = "Catat pengeluaran",
                    onClick = onAdaSayaMauCatat,
                    shape = shapes.ctaLime,
                )
            }

            Spacer(Modifier.height(dimens.gapM))

            TonalButton(
                text = "Ya, Rp 0",
                enabled = !hasCashExpense,
                onClick = {
                    haptics.confirm()
                    onYaTandaiNol()
                },
            )

            Spacer(Modifier.height(dimens.gapL))
        }
    }
}

/**
 * Screen 12 — Antrean Hari Tertunggak.
 */
@Composable
fun AntreanTertunggakScreen(
    state: ReminderPromptUiState,
    onJawabHari: (String) -> Unit,
    onMulaiDariHariIni: () -> Unit,
    onKembali: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val scrollState = rememberScrollState()
    val collapseSource = rememberCollapseSource(scrollState)

    CollapsingScreenScaffold(
        collapseSource = collapseSource,
        title = "Belum dijawab",
        onBack = onKembali,
        modifier = modifier,
    ) { topInset ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(scrollState)
                .padding(horizontal = dimens.screenPadding),
        ) {
            Spacer(Modifier.height(topInset))
            CollapsingLargeTitle("Belum dijawab", collapseSource)
            Spacer(Modifier.height(dimens.gapXs))
            Text(
                if (state.pendingCount == 0) {
                    "Semua hari sudah dijawab."
                } else {
                    "${state.pendingCount} hari belum dijawab"
                },
                style = type.rowTitle,
                color = if (state.pendingCount > 0) colors.warning else colors.success,
            )

            Spacer(Modifier.height(dimens.gapL))

            if (state.queueRows.isNotEmpty()) {
                CardGroup(bordered = false) {
                    val last = state.queueRows.lastIndex
                    state.queueRows.forEachIndexed { index, row ->
                        if (index > 0) RowDivider()
                        val rowShape = cardRowShape(index, last)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = dimens.rowMinHeight)
                                .let {
                                    if (row.pending) {
                                        it.rowPressable(shape = rowShape) { onJawabHari(row.isoDate) }
                                    } else {
                                        it
                                    }
                                }
                                .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    row.title,
                                    style = type.rowTitle,
                                    color = if (row.pending) colors.textPrimary else colors.textSecondary,
                                )
                                if (row.subtitle.isNotBlank()) {
                                    Text(
                                        row.subtitle,
                                        style = type.rowMeta,
                                        color = if (row.pending) colors.warning else colors.textMuted,
                                    )
                                }
                            }
                            if (row.pending) {
                                Text(
                                    "Jawab",
                                    style = type.label.copy(fontWeight = FontWeight.W600),
                                    color = colors.accentLime,
                                )
                                Spacer(Modifier.width(dimens.gapXs))
                                YmIcon(
                                    icon = YourMoneyIcons.ChevronRight,
                                    tint = colors.accentLime,
                                    size = 16.dp,
                                )
                            } else {
                                YmIcon(
                                    icon = YourMoneyIcons.Check,
                                    tint = colors.success,
                                    size = 16.dp,
                                )
                            }
                        }
                    }
                }
            }

            if (state.pendingCount > 0) {
                Spacer(Modifier.height(dimens.gapL))
                PrimaryButton(
                    text = "Jawab sekarang",
                    onClick = onMulaiDariHariIni,
                    shape = shapes.ctaLime,
                )
            }

            Spacer(Modifier.height(dimens.gapXl))
        }
    }
}

@Composable
private fun SummaryLine(label: String, value: String) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = dimens.rowMinHeight)
            .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = type.label, color = colors.textSecondary, modifier = Modifier.weight(1f))
        Text(value, style = type.bodyMoney, color = colors.textPrimary)
    }
}
