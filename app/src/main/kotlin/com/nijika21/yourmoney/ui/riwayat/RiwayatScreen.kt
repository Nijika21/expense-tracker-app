package com.nijika21.yourmoney.ui.riwayat

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import com.nijika21.yourmoney.domain.model.TransactionSort
import com.nijika21.yourmoney.ui.components.CardGroup
import com.nijika21.yourmoney.ui.components.CollapsingLargeTitle
import com.nijika21.yourmoney.ui.components.CollapsingScreenScaffold
import com.nijika21.yourmoney.ui.components.EmptyState
import com.nijika21.yourmoney.ui.components.PrimaryButton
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
import com.nijika21.yourmoney.ui.tutorial.SpotlightTarget
import com.nijika21.yourmoney.ui.tutorial.spotlightTarget

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RiwayatScreen(
    state: RiwayatUiState,
    pagedItems: LazyPagingItems<RiwayatListItem>,
    onSelectPeriod: (RiwayatPeriod) -> Unit,
    onStepPeriod: (Int) -> Unit,
    onQueryChange: (String) -> Unit,
    onSelectWallet: (String?) -> Unit,
    onSelectJenis: (RiwayatJenisFilter?) -> Unit,
    onSelectSort: (TransactionSort) -> Unit,
    onResetFilters: (Boolean) -> Unit,
    onTransactionClick: (String) -> Unit,
    onOpenMonthlySummary: (String) -> Unit,
    onDismissMonthlyBanner: (String) -> Unit,
    onRefreshOnResume: () -> Unit = {},
    csvFileName: String = "your-money-riwayat.csv",
    onSuppressNextLock: () -> Unit = {},
    onExportCsv: (Uri) -> Unit = {},
    focusSpotlightFilter: Boolean = false,
    modifier: Modifier = Modifier,
    bottomBarClearance: Dp = 88.dp,
) {
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        onRefreshOnResume()
    }
    val csvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        if (uri != null) onExportCsv(uri)
    }
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val haptics = YourMoneyTheme.haptics
    val focusManager = LocalFocusManager.current

    val listState = rememberLazyListState()
    val collapseSource = rememberCollapseSource(listState)
    var filterSheetOpen by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(focusSpotlightFilter) {
        if (focusSpotlightFilter) {
            val filterIndex = if (state.previousMonthBannerLabel != null) 2 else 1
            listState.animateScrollToItem(filterIndex)
        }
    }

    LaunchedEffect(state.period, state.periodLabel, state.sort) {
        if (listState.firstVisibleItemIndex > 0) {
            listState.scrollToItem(0)
        }
    }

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
                                border = colors.accentTonalLedge,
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
                                .semantics { contentDescription = "Tutup pemberitahuan" }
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

            item(key = "searchAndFilters") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .spotlightTarget(SpotlightTarget.RIWAYAT_FILTER),
                    horizontalArrangement = Arrangement.spacedBy(dimens.gapS),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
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
                            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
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
                                    .semantics { contentDescription = "Hapus pencarian" }
                                    .pressable(shape = shapes.chip) { onQueryChange("") },
                                contentAlignment = Alignment.Center,
                            ) {
                                YmIcon(YourMoneyIcons.Close, tint = colors.textSecondary, size = 16.dp)
                            }
                        } else {
                            Spacer(Modifier.width(dimens.gapM))
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(dimens.touchTarget)
                            .semantics { contentDescription = "Filter dan urutkan" }
                            .pressable(
                                shape = shapes.control,
                                fill = if (state.hasActiveFilterOrSort) colors.accentTonalFace else colors.card,
                                border = if (state.hasActiveFilterOrSort) colors.accentTonalLedge else Color.Unspecified,
                            ) {
                                haptics.tabTick()
                                filterSheetOpen = true
                            },
                    ) {
                        YmIcon(
                            YourMoneyIcons.Sliders,
                            tint = if (state.hasActiveFilterOrSort) colors.accentLime else colors.textSecondary,
                            size = 20.dp,
                            modifier = Modifier.align(Alignment.Center),
                        )
                        if (state.hasActiveFilterOrSort) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = dimens.gapS, end = dimens.gapS)
                                    .size(dimens.dotSize)
                                    .background(colors.accentLime, CircleShape),
                            )
                        }
                    }
                }

                if (state.hasActiveFilterOrSort) {
                    Spacer(Modifier.height(dimens.gapS))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(dimens.gapS),
                        verticalArrangement = Arrangement.spacedBy(dimens.gapS),
                    ) {
                        state.selectedJenis?.let { jenis ->
                            ActiveFilterPill(jenis.label) { onSelectJenis(null) }
                        }
                        state.selectedWalletId?.let { wid ->
                            val wName = state.wallets.firstOrNull { it.id == wid }?.nama ?: wid
                            ActiveFilterPill(wName) { onSelectWallet(null) }
                        }
                        if (state.sort != TransactionSort.TERBARU) {
                            ActiveFilterPill(state.sort.label) { onSelectSort(TransactionSort.TERBARU) }
                        }
                    }
                }
                Spacer(Modifier.height(dimens.gapM))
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
                            .semantics { contentDescription = "Periode sebelumnya" }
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
                            .semantics { contentDescription = "Periode berikutnya" }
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
                PrimaryButton(
                    text = "Ringkasan bulanan",
                    onClick = { onOpenMonthlySummary(state.activeYearMonth) },
                )
                Spacer(Modifier.height(dimens.gapS))
                TonalButton(
                    text = "Ekspor CSV",
                    shape = shapes.controlCompact,
                    onClick = {
                        onSuppressNextLock()
                        csvLauncher.launch(csvFileName)
                    },
                )
                Spacer(Modifier.height(dimens.gapL))
            }

            if (pagedItems.itemCount == 0 && pagedItems.loadState.refresh !is LoadState.Loading) {
                item(key = "empty") {
                    if (state.query.isNotBlank() || state.hasActiveFilterOrSort) {
                        Column(verticalArrangement = Arrangement.spacedBy(dimens.gapM)) {
                            EmptyState("Tidak ada transaksi yang cocok.")
                            TonalButton(
                                text = "Reset filter",
                                shape = shapes.controlCompact,
                                onClick = { onResetFilters(true) },
                            )
                        }
                    } else {
                        EmptyState("Belum ada transaksi pada periode ini.")
                    }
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
                                else -> RectangleShape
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

    if (filterSheetOpen) {
        RiwayatFilterSheet(
            state = state,
            onSelectSort = onSelectSort,
            onSelectJenis = onSelectJenis,
            onSelectWallet = onSelectWallet,
            onReset = { onResetFilters(false) },
            onDismiss = { filterSheetOpen = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun RiwayatFilterSheet(
    state: RiwayatUiState,
    onSelectSort: (TransactionSort) -> Unit,
    onSelectJenis: (RiwayatJenisFilter?) -> Unit,
    onSelectWallet: (String?) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val haptics = YourMoneyTheme.haptics

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface,
        shape = shapes.sheet,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = dimens.screenPadding)
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Filter & Urutkan",
                    style = type.screenTitle,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                if (state.hasActiveFilterOrSort) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = dimens.touchTarget)
                            .pressable(shape = shapes.controlCompact) {
                                haptics.tabTick()
                                onReset()
                            }
                            .padding(horizontal = dimens.gapM),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Reset",
                            style = type.label.copy(fontWeight = FontWeight.W600),
                            color = colors.accentLime,
                        )
                    }
                }
            }

            Spacer(Modifier.height(dimens.gapL))
            SectionHeader("URUTKAN")
            Spacer(Modifier.height(dimens.gapS))
            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                TransactionSort.entries.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(dimens.gapS),
                    ) {
                        pair.forEach { option ->
                            val selected = state.sort == option
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = dimens.touchTarget)
                                    .pressable(
                                        shape = shapes.controlCompact,
                                        fill = if (selected) colors.accentTonalFace else colors.card,
                                        border = if (selected) colors.accentTonalLedge else Color.Unspecified,
                                        onClick = {
                                            haptics.tabTick()
                                            onSelectSort(option)
                                        },
                                    )
                                    .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = option.label,
                                    style = type.label.copy(
                                        fontWeight = if (selected) FontWeight.W700 else FontWeight.W500,
                                    ),
                                    color = if (selected) colors.accentLime else colors.textPrimary,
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

            Spacer(Modifier.height(dimens.gapL))
            SectionHeader("JENIS")
            Spacer(Modifier.height(dimens.gapS))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(dimens.gapS),
                verticalArrangement = Arrangement.spacedBy(dimens.gapS),
            ) {
                SheetChoiceChip("Semua", state.selectedJenis == null) { onSelectJenis(null) }
                RiwayatJenisFilter.entries.forEach { option ->
                    SheetChoiceChip(option.label, state.selectedJenis == option) { onSelectJenis(option) }
                }
            }

            Spacer(Modifier.height(dimens.gapL))
            SectionHeader("DOMPET")
            Spacer(Modifier.height(dimens.gapS))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(dimens.gapS),
                verticalArrangement = Arrangement.spacedBy(dimens.gapS),
            ) {
                SheetChoiceChip("Semua", state.selectedWalletId == null) { onSelectWallet(null) }
                state.wallets.forEach { w ->
                    SheetChoiceChip(w.nama, state.selectedWalletId == w.id) { onSelectWallet(w.id) }
                }
            }

            Spacer(Modifier.height(dimens.gapL))
            PrimaryButton(
                text = "Selesai",
                shape = shapes.controlCompact,
                onClick = onDismiss,
            )
            Spacer(Modifier.height(dimens.gapL))
        }
    }
}

@Composable
private fun ActiveFilterPill(
    label: String,
    onRemove: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val dimens = YourMoneyTheme.dimens
    val haptics = YourMoneyTheme.haptics

    Row(
        modifier = Modifier
            .heightIn(min = dimens.touchTarget)
            .pressable(
                shape = YourMoneyTheme.shapes.chip,
                fill = colors.accentTonalFace,
                border = colors.accentTonalLedge,
                onClick = {
                    haptics.tabTick()
                    onRemove()
                },
            )
            .padding(start = dimens.cardPadding, end = dimens.gapM, top = dimens.gapS, bottom = dimens.gapS),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dimens.gapXs),
    ) {
        Text(
            text = label,
            style = YourMoneyTheme.typography.pillLabel.copy(fontWeight = FontWeight.W600),
            color = colors.accentLime,
        )
        YmIcon(YourMoneyIcons.Close, tint = colors.accentLime, size = 16.dp)
    }
}

@Composable
private fun SheetChoiceChip(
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
                border = if (selected) colors.accentTonalLedge else Color.Unspecified,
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
            style = YourMoneyTheme.typography.pillLabel.copy(
                fontWeight = if (selected) FontWeight.W700 else FontWeight.W500,
            ),
            color = if (selected) colors.accentLime else colors.textSecondary,
        )
    }
}

@Composable
private fun SummaryRow(
    label: String,
    value: String,
    valueColor: Color,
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
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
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
        Text(
            text = amount,
            style = type.bodyMoney,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
