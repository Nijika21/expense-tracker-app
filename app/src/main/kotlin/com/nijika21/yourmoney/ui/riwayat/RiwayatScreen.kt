package com.nijika21.yourmoney.ui.riwayat

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.ui.components.CardGroup
import com.nijika21.yourmoney.ui.components.CollapsingLargeTitle
import com.nijika21.yourmoney.ui.components.CollapsingScreenScaffold
import com.nijika21.yourmoney.ui.components.EmptyState
import com.nijika21.yourmoney.ui.components.RowDivider
import com.nijika21.yourmoney.ui.components.SectionHeader
import com.nijika21.yourmoney.ui.components.SlidingTrack
import com.nijika21.yourmoney.ui.components.TonalButton
import com.nijika21.yourmoney.ui.components.TxRow
import com.nijika21.yourmoney.ui.components.pressable
import com.nijika21.yourmoney.ui.components.rememberCollapseSource
import com.nijika21.yourmoney.ui.icons.YmIcon
import com.nijika21.yourmoney.ui.icons.YourMoneyIcons
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme

@Composable
fun RiwayatScreen(
    state: RiwayatUiState,
    pagedItems: LazyPagingItems<RiwayatListItem>,
    onSelectPeriod: (RiwayatPeriod) -> Unit,
    onStepPeriod: (Int) -> Unit,
    onQueryChange: (String) -> Unit,
    onToggleWallet: (String?) -> Unit,
    onToggleJenis: (Jenis?) -> Unit,
    onTransactionClick: (String) -> Unit,
    onOpenMonthlySummary: (String) -> Unit,
    onDismissMonthlyBanner: (String) -> Unit,
    modifier: Modifier = Modifier,
    bottomBarClearance: Dp = 88.dp,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val haptics = YourMoneyTheme.haptics

    val listState = rememberLazyListState()
    val collapseSource = rememberCollapseSource(listState)

    CollapsingScreenScaffold(
        collapseSource = collapseSource,
        title = "Riwayat",
        modifier = modifier,
    ) { topInset ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(
                start = dimens.screenPadding,
                end = dimens.screenPadding,
                top = topInset,
                bottom = bottomBarClearance,
            ),
        ) {
            item(key = "title") {
                CollapsingLargeTitle("Riwayat", collapseSource)
                Spacer(Modifier.height(dimens.gapM))
            }

            state.previousMonthBannerLabel?.let { bannerLabel ->
                item(key = "monthBanner") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pressable(
                                shape = shapes.control,
                                fill = colors.accentTonalFace,
                                onClick = { onOpenMonthlySummary(state.previousMonthIso) },
                            )
                            .padding(start = dimens.cardPadding, end = dimens.gapS, top = dimens.gapS, bottom = dimens.gapS),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        YmIcon(YourMoneyIcons.FileText, tint = colors.accentLime, size = 20.dp)
                        Spacer(Modifier.width(dimens.gapM))
                        Text(
                            text = bannerLabel,
                            style = type.label.copy(fontWeight = FontWeight.W600),
                            color = colors.accentLime,
                            modifier = Modifier.weight(1f),
                        )
                        Box(
                            modifier = Modifier
                                .size(dimens.touchTarget)
                                .pressable(shape = shapes.chip) {
                                    onDismissMonthlyBanner(state.previousMonthIso)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            YmIcon(YourMoneyIcons.Close, tint = colors.textSecondary, size = 16.dp)
                        }
                    }
                    Spacer(Modifier.height(dimens.gapM))
                }
            }

            item(key = "periodSwitch") {
                SlidingTrack(
                    options = RiwayatPeriod.entries.map { it.label },
                    selectedIndex = state.period.ordinal,
                    onSelect = { onSelectPeriod(RiwayatPeriod.entries[it]) },
                )
                Spacer(Modifier.height(dimens.gapM))
            }

            item(key = "periodNav") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Box(
                        modifier = Modifier
                            .size(dimens.touchTarget)
                            .pressable(shape = shapes.controlCompact, fill = colors.card) {
                                haptics.tabTick()
                                onStepPeriod(-1)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        YmIcon(YourMoneyIcons.ChevronLeft, tint = colors.textPrimary, size = 20.dp)
                    }
                    Text(
                        text = state.periodLabel,
                        style = type.rowTitle,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Box(
                        modifier = Modifier
                            .size(dimens.touchTarget)
                            .pressable(
                                enabled = state.canGoNext,
                                shape = shapes.controlCompact,
                                fill = if (state.canGoNext) colors.card else colors.surface,
                            ) {
                                haptics.tabTick()
                                onStepPeriod(1)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        YmIcon(
                            YourMoneyIcons.ChevronRight,
                            tint = if (state.canGoNext) colors.textPrimary else colors.textMuted,
                            size = 20.dp,
                        )
                    }
                }
                Spacer(Modifier.height(dimens.gapM))
            }

            item(key = "summaryCard") {
                CardGroup(bordered = false) {
                    SummaryRow("Masuk", state.masuk, colors.masuk)
                    RowDivider()
                    SummaryRow("Keluar", state.keluar, colors.keluar)
                    RowDivider()
                    SummaryRow(
                        label = "Selisih",
                        value = state.selisih,
                        valueColor = if (state.selisihPositive) colors.textPrimary else colors.keluar,
                        bold = true,
                    )
                }
                Spacer(Modifier.height(dimens.gapM))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(dimens.gapM),
                ) {
                    ChannelSplitCard("Non-tunai", state.keluarNonTunai, Modifier.weight(1f))
                    ChannelSplitCard("Tunai", state.keluarTunai, Modifier.weight(1f))
                }
                Spacer(Modifier.height(dimens.gapM))
                TonalButton(
                    text = "Ringkasan bulanan",
                    accent = true,
                    onClick = { onOpenMonthlySummary(state.activeYearMonth) },
                )
                Spacer(Modifier.height(dimens.gapL))
            }

            item(key = "searchAndFilters") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = dimens.touchTarget)
                        .background(colors.card, shapes.control)
                        .padding(start = dimens.cardPadding, end = dimens.gapXs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    YmIcon(YourMoneyIcons.Search, tint = colors.textMuted, size = 16.dp)
                    Spacer(Modifier.width(dimens.gapS))
                    BasicTextField(
                        value = state.query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = type.body.copy(color = colors.textPrimary),
                        cursorBrush = SolidColor(colors.accentLime),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        decorationBox = { inner ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = dimens.gapM),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (state.query.isEmpty()) {
                                    Text("Cari transaksi atau catatan", style = type.body, color = colors.textMuted)
                                }
                                inner()
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    if (state.query.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(dimens.touchTarget)
                                .pressable(shape = shapes.chip) { onQueryChange("") },
                            contentAlignment = Alignment.Center,
                        ) {
                            YmIcon(YourMoneyIcons.Close, tint = colors.textSecondary, size = 16.dp)
                        }
                    } else {
                        Spacer(Modifier.width(dimens.gapM))
                    }
                }
                Spacer(Modifier.height(dimens.gapS))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(dimens.gapS),
                ) {
                    FilterChip("Semua", state.selectedWalletId == null && state.selectedJenis == null) {
                        onToggleWallet(null)
                        onToggleJenis(null)
                    }
                    FilterChip("Keluar", state.selectedJenis == Jenis.KELUAR) { onToggleJenis(Jenis.KELUAR) }
                    FilterChip("Masuk", state.selectedJenis == Jenis.MASUK) { onToggleJenis(Jenis.MASUK) }
                    FilterChip("Pindah", state.selectedJenis == Jenis.PINDAH_DOMPET) {
                        onToggleJenis(Jenis.PINDAH_DOMPET)
                    }
                    state.wallets.forEach { w ->
                        FilterChip(w.nama, state.selectedWalletId == w.id) { onToggleWallet(w.id) }
                    }
                }
                Spacer(Modifier.height(dimens.gapM))
            }

            if (pagedItems.itemCount == 0 && pagedItems.loadState.refresh !is LoadState.Loading) {
                item(key = "empty") {
                    EmptyState("Belum ada transaksi di periode ini.")
                }
            } else {
                items(
                    count = pagedItems.itemCount,
                    key = { idx ->
                        when (val item = pagedItems.peek(idx)) {
                            is RiwayatListItem.DayHeader -> item.key
                            is RiwayatListItem.Row -> "tx_${item.tx.id}"
                            null -> "placeholder_$idx"
                        }
                    },
                ) { idx ->
                    when (val item = pagedItems[idx]) {
                        is RiwayatListItem.DayHeader -> {
                            Spacer(Modifier.height(if (idx == 0) dimens.gapS else dimens.gapL))
                            SectionHeader(item.label)
                            Spacer(Modifier.height(dimens.gapS))
                        }

                        is RiwayatListItem.Row -> {
                            val prev = if (idx > 0) pagedItems.peek(idx - 1) else null
                            val next = if (idx + 1 < pagedItems.itemCount) pagedItems.peek(idx + 1) else null
                            val isFirst = prev !is RiwayatListItem.Row
                            val isLast = next !is RiwayatListItem.Row
                            val shape = when {
                                isFirst && isLast -> shapes.card
                                isFirst -> shapes.cardTop
                                isLast -> shapes.cardBottom
                                else -> androidx.compose.ui.graphics.RectangleShape
                            }
                            Column(Modifier.background(colors.card, shape)) {
                                if (!isFirst) RowDivider()
                                TxRow(row = item.tx, onClick = onTransactionClick, shape = shape)
                            }
                        }

                        null -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryRow(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    bold: Boolean = false,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = type.label, color = colors.textSecondary, modifier = Modifier.weight(1f))
        Text(
            text = value,
            style = type.bodyMoney.copy(fontWeight = if (bold) FontWeight.W700 else FontWeight.W600),
            color = valueColor,
        )
    }
}

@Composable
private fun ChannelSplitCard(
    label: String,
    amount: String,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens

    Column(
        modifier = modifier
            .background(colors.card, YourMoneyTheme.shapes.card)
            .padding(dimens.cardPadding),
        verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
    ) {
        Text(label, style = type.caption, color = colors.textSecondary)
        Text(amount, style = type.bodyMoney, color = colors.textPrimary, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun FilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val dimens = YourMoneyTheme.dimens
    val haptics = YourMoneyTheme.haptics

    Box(
        modifier = Modifier
            .heightIn(min = dimens.touchTarget)
            .pressable(
                shape = YourMoneyTheme.shapes.chip,
                fill = if (selected) colors.accentTonalFace else colors.card,
                onClick = {
                    haptics.tabTick()
                    onClick()
                },
            )
            .padding(horizontal = dimens.cardPadding, vertical = dimens.gapS),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = YourMoneyTheme.typography.caption.copy(
                fontWeight = if (selected) FontWeight.W700 else FontWeight.W500,
            ),
            color = if (selected) colors.accentLime else colors.textSecondary,
        )
    }
}
