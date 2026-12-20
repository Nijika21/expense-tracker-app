package com.nijika21.yourmoney.ui.talangan

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nijika21.yourmoney.domain.money.Rupiah
import com.nijika21.yourmoney.ui.components.CardGroup
import com.nijika21.yourmoney.ui.components.CollapsingLargeTitle
import com.nijika21.yourmoney.ui.components.CollapsingScreenScaffold
import com.nijika21.yourmoney.ui.components.DangerButton
import com.nijika21.yourmoney.ui.components.EmptyState
import com.nijika21.yourmoney.ui.components.RowDivider
import com.nijika21.yourmoney.ui.components.SlidingTrack
import com.nijika21.yourmoney.ui.components.WalletPickerSheet
import com.nijika21.yourmoney.ui.components.cardRowShape
import com.nijika21.yourmoney.ui.components.rememberCollapseSource
import com.nijika21.yourmoney.ui.components.rowPressable
import com.nijika21.yourmoney.ui.icons.YmIcon
import com.nijika21.yourmoney.ui.icons.YourMoneyIcons
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme

@Composable
fun TalanganScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TalanganViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val haptics = YourMoneyTheme.haptics

    LaunchedEffect(viewModel) {
        viewModel.events.collect { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    val listState = rememberLazyListState()
    val collapseSource = rememberCollapseSource(listState)
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    var activeOpenItem by remember { mutableStateOf<TalanganItemUi?>(null) }
    var activeSettledItem by remember { mutableStateOf<TalanganItemUi?>(null) }
    var matchingTarget by remember { mutableStateOf<TalanganItemUi?>(null) }
    var walletPickerTarget by remember { mutableStateOf<TalanganItemUi?>(null) }

    CollapsingScreenScaffold(
        collapseSource = collapseSource,
        title = "Talangan",
        onBack = onBack,
        modifier = modifier,
    ) { topInset ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(
                start = dimens.screenPadding,
                end = dimens.screenPadding,
                top = topInset,
                bottom = dimens.gapXl,
            ),
        ) {
            item(key = "title") {
                Spacer(Modifier.height(dimens.gapS))
                CollapsingLargeTitle("Talangan", collapseSource)
                Spacer(Modifier.height(dimens.gapL))
            }

            item(key = "tabs") {
                SlidingTrack(
                    options = listOf(
                        "Belum lunas (${state.openItems.size})",
                        "Lunas (${state.settledItems.size})",
                    ),
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it },
                )
                Spacer(Modifier.height(dimens.gapL))
            }

            if (selectedTab == 0) {
                item(key = "summary") {
                    CardGroup(bordered = false) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(dimens.cardPadding),
                            verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
                        ) {
                            Text(
                                text = "Total belum lunas",
                                style = type.label,
                                color = colors.textSecondary,
                            )
                            Text(
                                text = Rupiah.format(state.openTotal),
                                style = type.titleMoney,
                                color = colors.warning,
                            )
                        }
                    }
                    Spacer(Modifier.height(dimens.gapL))
                }

                if (state.openItems.isEmpty()) {
                    item(key = "open_empty") {
                        EmptyState("Tidak ada talangan yang belum lunas.")
                    }
                } else {
                    item(key = "open_list") {
                        val lastIndex = state.openItems.lastIndex
                        CardGroup(bordered = false) {
                            state.openItems.forEachIndexed { idx, item ->
                                if (idx > 0) RowDivider()
                                TalanganRow(
                                    item = item,
                                    shape = cardRowShape(idx, lastIndex),
                                    onClick = { activeOpenItem = item },
                                )
                            }
                        }
                    }
                }
            } else {
                if (state.settledItems.isEmpty()) {
                    item(key = "settled_empty") {
                        EmptyState("Belum ada talangan yang lunas.")
                    }
                } else {
                    item(key = "settled_list") {
                        val lastIndex = state.settledItems.lastIndex
                        CardGroup(bordered = false) {
                            state.settledItems.forEachIndexed { idx, item ->
                                if (idx > 0) RowDivider()
                                TalanganRow(
                                    item = item,
                                    shape = cardRowShape(idx, lastIndex),
                                    onClick = { activeSettledItem = item },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    activeOpenItem?.let { item ->
        OpenTalanganActionSheet(
            item = item,
            onMatchExisting = {
                activeOpenItem = null
                matchingTarget = item
                viewModel.loadRepaymentCandidates(item)
            },
            onRecordNewIncome = {
                activeOpenItem = null
                walletPickerTarget = item
            },
            onMarkSettledOnly = {
                haptics.confirm()
                activeOpenItem = null
                viewModel.markSettledOnly(item.id)
            },
            onCancelTalangan = {
                haptics.reject()
                activeOpenItem = null
                viewModel.removeTalanganFlag(item.id)
            },
            onDismiss = { activeOpenItem = null },
        )
    }

    matchingTarget?.let { target ->
        RepaymentCandidateSheet(
            target = target,
            loading = state.candidatesLoading,
            candidates = state.candidates,
            onPick = { candidate ->
                haptics.confirm()
                matchingTarget = null
                viewModel.clearCandidates()
                viewModel.offsetWithExisting(target.id, candidate.id)
            },
            onDismiss = {
                matchingTarget = null
                viewModel.clearCandidates()
            },
        )
    }

    walletPickerTarget?.let { target ->
        WalletPickerSheet(
            wallets = state.walletChoices,
            selectedId = null,
            onPick = { walletId ->
                haptics.confirm()
                walletPickerTarget = null
                viewModel.settleWithNewIncome(target.id, walletId)
            },
            onDismiss = { walletPickerTarget = null },
        )
    }

    activeSettledItem?.let { item ->
        SettledTalanganSheet(
            item = item,
            onCancelTalangan = {
                haptics.reject()
                activeSettledItem = null
                viewModel.removeTalanganFlag(item.id)
            },
            onDismiss = { activeSettledItem = null },
        )
    }
}

@Composable
private fun TalanganRow(
    item: TalanganItemUi,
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
                text = item.keterangan,
                style = type.rowTitle,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(dimens.gapS),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${item.walletName} · ${item.dateLabel}",
                    style = type.rowMeta,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (item.isSettled) {
                    StatusPill("Lunas")
                }
            }
        }
        Spacer(Modifier.width(dimens.gapM))
        Text(
            text = item.amountLabel,
            style = type.bodyMoney,
            color = if (item.isSettled) colors.masuk else colors.warning,
            maxLines = 1,
        )
    }
}

@Composable
private fun StatusPill(text: String) {
    val colors = YourMoneyTheme.colors
    Text(
        text = text,
        style = YourMoneyTheme.typography.pillLabel,
        color = colors.masuk,
        maxLines = 1,
        modifier = Modifier
            .background(colors.pillOtomatisBg, YourMoneyTheme.shapes.chip)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OpenTalanganActionSheet(
    item: TalanganItemUi,
    onMatchExisting: () -> Unit,
    onRecordNewIncome: () -> Unit,
    onMarkSettledOnly: () -> Unit,
    onCancelTalangan: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = shapes.sheet,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = dimens.screenPadding)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(dimens.gapM),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapXs)) {
                Text(
                    text = item.keterangan,
                    style = type.screenTitle,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${item.amountLabel} · ${item.walletName} · ${item.dateLabel}",
                    style = type.body,
                    color = colors.textSecondary,
                )
            }
            CardGroup(bordered = false) {
                ActionSheetRow(
                    title = "Cocokkan dengan uang masuk",
                    color = colors.textPrimary,
                    shape = cardRowShape(0, 3),
                    onClick = onMatchExisting,
                )
                RowDivider()
                ActionSheetRow(
                    title = "Catat pelunasan baru",
                    color = colors.textPrimary,
                    shape = cardRowShape(1, 3),
                    onClick = onRecordNewIncome,
                )
                RowDivider()
                ActionSheetRow(
                    title = "Tandai lunas tanpa catat",
                    color = colors.textPrimary,
                    shape = cardRowShape(2, 3),
                    onClick = onMarkSettledOnly,
                )
                RowDivider()
                ActionSheetRow(
                    title = "Batal talangan",
                    color = colors.danger,
                    shape = cardRowShape(3, 3),
                    onClick = onCancelTalangan,
                )
            }
            Spacer(Modifier.height(dimens.gapM))
        }
    }
}

@Composable
private fun ActionSheetRow(
    title: String,
    color: Color,
    shape: Shape,
    onClick: () -> Unit,
) {
    val dimens = YourMoneyTheme.dimens
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = dimens.rowMinHeight)
            .rowPressable(shape = shape, onClick = onClick)
            .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = YourMoneyTheme.typography.rowTitle,
            color = color,
            modifier = Modifier.weight(1f),
        )
        YmIcon(YourMoneyIcons.ChevronRight, tint = YourMoneyTheme.colors.textMuted, size = 16.dp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RepaymentCandidateSheet(
    target: TalanganItemUi,
    loading: Boolean,
    candidates: List<RepaymentCandidateUi>,
    onPick: (RepaymentCandidateUi) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = shapes.sheet,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = dimens.screenPadding)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(dimens.gapM),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapXs)) {
                Text("Pilih uang masuk", style = type.screenTitle, color = colors.textPrimary)
                Text(
                    text = "Transaksi masuk 30 hari terakhir untuk ${target.amountLabel}.",
                    style = type.caption,
                    color = colors.textSecondary,
                )
            }
            when {
                loading -> {
                    EmptyState("Memuat kandidat…")
                }
                candidates.isEmpty() -> {
                    EmptyState("Belum ada uang masuk yang belum terhubung dalam 30 hari terakhir.")
                }
                else -> {
                    LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                        itemsIndexed(candidates, key = { _, item -> item.id }) { idx, candidate ->
                            if (idx > 0) RowDivider()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = dimens.rowMinHeight)
                                    .rowPressable(shape = shapes.controlCompact) { onPick(candidate) }
                                    .padding(horizontal = dimens.gapM, vertical = dimens.gapM),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
                                ) {
                                    Text(
                                        text = candidate.keterangan,
                                        style = type.rowTitle,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(dimens.gapS),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "${candidate.walletName} · ${candidate.dateLabel}",
                                            style = type.rowMeta,
                                            color = colors.textMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (candidate.amountMatches) {
                                            StatusPill("Nominal cocok")
                                        }
                                    }
                                }
                                Spacer(Modifier.width(dimens.gapM))
                                Text(
                                    text = candidate.amountLabel,
                                    style = type.bodyMoney,
                                    color = colors.masuk,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(dimens.gapM))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettledTalanganSheet(
    item: TalanganItemUi,
    onCancelTalangan: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = shapes.sheet,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = dimens.screenPadding)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(dimens.gapM),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapXs)) {
                Text(
                    text = item.keterangan,
                    style = type.screenTitle,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${item.amountLabel} · ${item.walletName} · ${item.dateLabel}",
                    style = type.body,
                    color = colors.textSecondary,
                )
            }
            DangerButton(
                text = "Batalkan status talangan",
                shape = shapes.controlCompact,
                onClick = onCancelTalangan,
            )
            Spacer(Modifier.height(dimens.gapM))
        }
    }
}
