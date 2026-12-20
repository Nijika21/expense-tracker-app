package com.nijika21.yourmoney.ui.dompet

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nijika21.yourmoney.domain.model.WalletJenis
import com.nijika21.yourmoney.domain.money.CurrencyFormat
import com.nijika21.yourmoney.ui.components.AddCustomWalletSheet
import com.nijika21.yourmoney.ui.components.EditCustomWalletSheet
import com.nijika21.yourmoney.ui.components.CardGroup
import com.nijika21.yourmoney.ui.components.CollapsingLargeTitle
import com.nijika21.yourmoney.ui.components.CollapsingScreenScaffold
import com.nijika21.yourmoney.ui.components.PrimaryButton
import com.nijika21.yourmoney.ui.components.RowDivider
import com.nijika21.yourmoney.ui.components.RupiahGroupingTransformation
import com.nijika21.yourmoney.ui.components.SectionHeader
import com.nijika21.yourmoney.ui.components.TonalButton
import com.nijika21.yourmoney.ui.components.WalletRow
import com.nijika21.yourmoney.ui.components.cardRowShape
import com.nijika21.yourmoney.ui.components.pressable
import com.nijika21.yourmoney.ui.components.rememberCollapseSource
import com.nijika21.yourmoney.ui.components.rowPressable
import com.nijika21.yourmoney.ui.icons.YmIcon
import com.nijika21.yourmoney.ui.icons.YourMoneyIcons
import com.nijika21.yourmoney.ui.theme.YourMoneyMotion
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme
import com.nijika21.yourmoney.ui.tutorial.SpotlightTarget
import com.nijika21.yourmoney.ui.tutorial.spotlightTarget

@Composable
fun DompetScreen(
    state: DompetUiState,
    onOpenWallet: (String) -> Unit,
    onSamakanSaldo: () -> Unit,
    onKelolaDompet: () -> Unit,
    onDismissGap: (String) -> Unit = {},
    focusSpotlightSamakan: Boolean = false,
    bottomBarClearance: Dp = 88.dp,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val scrollState = rememberScrollState()
    val collapseSource = rememberCollapseSource(scrollState)

    LaunchedEffect(focusSpotlightSamakan) {
        if (focusSpotlightSamakan) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    CollapsingScreenScaffold(
        collapseSource = collapseSource,
        title = "Dompet",
        modifier = modifier,
    ) { topBarHeight ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(scrollState)
                .padding(
                    start = dimens.screenPadding,
                    end = dimens.screenPadding,
                    top = topBarHeight,
                    bottom = bottomBarClearance,
                ),
        ) {
            Spacer(Modifier.height(dimens.gapS))
            CollapsingLargeTitle("Dompet", collapseSource)
            Spacer(Modifier.height(dimens.gapL))

            state.activeGap?.let { gap ->
                CardGroup {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(dimens.cardPadding),
                        verticalArrangement = Arrangement.spacedBy(dimens.gapS),
                    ) {
                        Text(gap.title, style = type.rowTitle, color = colors.warning)
                        Text(gap.detail, style = type.caption, color = colors.textSecondary)
                        Spacer(Modifier.height(dimens.gapXs))
                        Row(horizontalArrangement = Arrangement.spacedBy(dimens.gapM)) {
                            TonalButton(
                                text = "Tutup",
                                shape = shapes.controlCompact,
                                onClick = { onDismissGap(gap.id) },
                                modifier = Modifier.weight(1f),
                            )
                            PrimaryButton(
                                text = "Samakan saldo",
                                shape = shapes.controlCompact,
                                onClick = {
                                    onDismissGap(gap.id)
                                    onSamakanSaldo()
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(dimens.gapL))
            }

            SectionHeader("Perkiraan saldo")
            Spacer(Modifier.height(dimens.gapS))

            CardGroup {
                val lastIndex = state.wallets.lastIndex
                state.wallets.forEachIndexed { index, wallet ->
                    if (index > 0) RowDivider()
                    WalletRow(
                        row = wallet,
                        shape = cardRowShape(index, lastIndex),
                        onClick = onOpenWallet,
                    )
                }
            }

            Spacer(Modifier.height(dimens.gapL))
            PrimaryButton(
                text = "Samakan saldo",
                onClick = onSamakanSaldo,
                modifier = Modifier.spotlightTarget(SpotlightTarget.DOMPET_SAMAKAN),
            )
            Spacer(Modifier.height(dimens.gapM))
            TonalButton(
                text = "Kelola dompet",
                onClick = onKelolaDompet,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageWalletsSheetHost(
    state: ManageWalletsSheetState,
    onToggleWallet: (String, Boolean) -> Unit,
    onActivatePreset: (String) -> Unit,
    onAddCustomWallet: (String, WalletJenis, String?) -> String?,
    onUpdateCustomWallet: (String, String, WalletJenis, String?) -> String? = { _, _, _, _ -> null },
    onDeleteCustomWallet: (String) -> Unit = {},
    onAddCustomWalletFx: ((String, WalletJenis, String?, String, Long) -> String?)? = null,
    onUpdateCustomWalletFx: ((String, String, WalletJenis, String?, String, Long) -> String?)? = null,
    onDismiss: () -> Unit,
) {
    if (!state.terbuka) return

    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showAddSheet by rememberSaveable { mutableStateOf(false) }
    var editingWalletId by rememberSaveable { mutableStateOf<String?>(null) }
    val editingWallet = state.customWallets.firstOrNull { it.id == editingWalletId }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        shape = shapes.sheet,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = dimens.screenPadding)
                .padding(bottom = dimens.gapL),
        ) {
            Text("Kelola dompet", style = type.screenTitle, color = colors.textPrimary)
            Spacer(Modifier.height(dimens.gapM))

            if (state.automatedWallets.isNotEmpty()) {
                SectionHeader("Otomatis")
                Spacer(Modifier.height(dimens.gapS))
                CardGroup(bordered = false) {
                    val lastIdx = state.automatedWallets.lastIndex
                    state.automatedWallets.forEachIndexed { idx, item ->
                        if (idx > 0) RowDivider()
                        val meta = if (item.detected) "Terpasang · Otomatis" else "Otomatis"
                        ManageWalletRow(
                            nama = item.nama,
                            meta = meta,
                            metaAccent = item.detected,
                            aktif = item.aktif,
                            shape = cardRowShape(idx, lastIdx),
                            onClick = { onToggleWallet(item.id, !item.aktif) },
                        )
                    }
                }
                Spacer(Modifier.height(dimens.gapL))
            }

            SectionHeader("Dompet lain")
            Spacer(Modifier.height(dimens.gapS))
            CardGroup(bordered = false) {
                val totalRows = state.customWallets.size + 1
                state.customWallets.forEachIndexed { idx, item ->
                    if (idx > 0) RowDivider()
                    val jenisLabel = if (item.jenis == WalletJenis.BANK) "Bank" else "E-wallet"
                    val baseMeta = if (item.packageHint != null) {
                        "Otomatis · ${item.linkedAppLabel ?: item.packageHint}"
                    } else {
                        "Manual · $jenisLabel"
                    }
                    val meta = buildString {
                        if (item.parentWalletId != null) append("Kantong · ")
                        append(baseMeta)
                        if (CurrencyFormat.isForeign(item.currencyCode)) {
                            append(" · ${item.currencyCode}")
                        }
                    }
                    ManageWalletRow(
                        nama = item.nama,
                        meta = meta,
                        metaAccent = false,
                        aktif = item.aktif,
                        shape = cardRowShape(idx, totalRows - 1),
                        onClick = { onToggleWallet(item.id, !item.aktif) },
                        onEdit = { editingWalletId = item.id },
                    )
                }
                if (state.customWallets.isNotEmpty()) RowDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = dimens.rowMinHeight)
                        .rowPressable(shape = cardRowShape(state.customWallets.size, totalRows - 1)) {
                            showAddSheet = true
                        }
                        .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(dimens.gapM),
                ) {
                    YmIcon(YourMoneyIcons.Plus, tint = colors.accentLime, size = 20.dp)
                    Text(
                        text = "Tambah dompet",
                        style = type.rowTitle,
                        color = colors.accentLime,
                        modifier = Modifier.weight(1f),
                    )
                    YmIcon(YourMoneyIcons.ChevronRight, tint = colors.textMuted, size = 16.dp)
                }
            }

            Spacer(Modifier.height(dimens.gapM))
            Text(
                text = "Tunai selalu aktif. Dompet nonaktif disembunyikan tanpa menghapus riwayat.",
                style = type.caption,
                color = colors.textMuted,
            )
            Spacer(Modifier.height(dimens.gapL))
            PrimaryButton(
                text = "Selesai",
                shape = shapes.controlCompact,
                onClick = onDismiss,
            )
        }
    }

    if (showAddSheet) {
        AddCustomWalletSheet(
            onSubmit = onAddCustomWallet,
            onDismiss = { showAddSheet = false },
            availablePresets = state.availablePresets,
            detectedPresetIds = state.detectedPresetIds,
            launchableApps = state.launchableApps,
            onActivatePreset = onActivatePreset,
            onSubmitFx = onAddCustomWalletFx,
        )
    }

    if (editingWallet != null) {
        EditCustomWalletSheet(
            initialId = editingWallet.id,
            initialNama = editingWallet.nama,
            initialJenis = editingWallet.jenis,
            initialLinkedPackageName = editingWallet.packageHint,
            canHardDelete = editingWallet.canHardDelete,
            launchableApps = state.launchableApps,
            onSave = onUpdateCustomWallet,
            onDeletePermanently = onDeleteCustomWallet,
            onDismiss = { editingWalletId = null },
            initialCurrencyCode = editingWallet.currencyCode,
            initialExchangeRateToIdr = editingWallet.exchangeRateToIdr,
            onSaveFx = onUpdateCustomWalletFx,
        )
    }
}

@Composable
private fun ManageWalletRow(
    nama: String,
    meta: String,
    metaAccent: Boolean,
    aktif: Boolean,
    shape: androidx.compose.ui.graphics.Shape,
    onClick: () -> Unit,
    onEdit: (() -> Unit)? = null,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val indicatorFill by animateColorAsState(
        targetValue = if (aktif) colors.accentLime else Color.Transparent,
        animationSpec = tween(YourMoneyMotion.COLOR_MS),
        label = "manageWalletFill",
    )
    val indicatorBorder by animateColorAsState(
        targetValue = if (aktif) colors.accentLime else colors.borderStrong,
        animationSpec = tween(YourMoneyMotion.COLOR_MS),
        label = "manageWalletBorder",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = dimens.rowMinHeight)
            .rowPressable(shape = shape, onClick = onClick)
            .padding(horizontal = dimens.cardPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = dimens.gapM),
            verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
        ) {
            Text(
                text = nama,
                style = type.rowTitle,
                color = if (aktif) colors.textPrimary else colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = meta,
                style = type.rowMeta,
                color = if (metaAccent && aktif) colors.masuk else colors.textMuted,
            )
        }
        if (onEdit != null) {
            Spacer(Modifier.width(dimens.gapS))
            Box(
                modifier = Modifier
                    .size(dimens.touchTarget)
                    .pressable(shape = shapes.controlCompact, onClick = onEdit),
                contentAlignment = Alignment.Center,
            ) {
                YmIcon(YourMoneyIcons.Edit, tint = colors.textSecondary, size = 20.dp)
            }
            Spacer(Modifier.width(dimens.gapXs))
        } else {
            Spacer(Modifier.width(dimens.gapM))
        }
        Box(
            modifier = Modifier
                .size(24.dp)
                .background(indicatorFill, CircleShape)
                .border(dimens.hairline, indicatorBorder, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (aktif) {
                YmIcon(YourMoneyIcons.Check, tint = colors.accentLimeInk, size = 16.dp)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletDetailSheetHost(
    state: WalletSheetState,
    onSaldoAwalInput: (String) -> Unit,
    onSimpanSaldoAwal: () -> Unit,
    onOpenReview: (String) -> Unit = {},
    onRateInput: (String) -> Unit = {},
    onSimpanKurs: () -> Unit = {},
    onAddSubWallet: (parentWalletId: String, nama: String) -> String? = { _, _ -> null },
    onDismiss: () -> Unit,
) {
    if (!state.terbuka) return

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = YourMoneyTheme.colors.surface,
        shape = YourMoneyTheme.shapes.sheet,
    ) {
        WalletDetail(
            state = state,
            onSaldoAwalInput = onSaldoAwalInput,
            onSimpanSaldoAwal = onSimpanSaldoAwal,
            onOpenReview = onOpenReview,
            onRateInput = onRateInput,
            onSimpanKurs = onSimpanKurs,
            onAddSubWallet = onAddSubWallet,
        )
    }
}

@Composable
private fun WalletDetail(
    state: WalletSheetState,
    onSaldoAwalInput: (String) -> Unit,
    onSimpanSaldoAwal: () -> Unit,
    onOpenReview: (String) -> Unit,
    onRateInput: (String) -> Unit,
    onSimpanKurs: () -> Unit,
    onAddSubWallet: (parentWalletId: String, nama: String) -> String?,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val haptics = YourMoneyTheme.haptics
    val isForeign = CurrencyFormat.isForeign(state.currencyCode)
    var showAddSubWallet by rememberSaveable(state.walletId) { mutableStateOf(false) }
    var subWalletName by rememberSaveable(state.walletId) { mutableStateOf("") }
    var subWalletError by rememberSaveable(state.walletId) { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = dimens.screenPadding)
            .imePadding()
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(dimens.gapM),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(dimens.gapXs)) {
            Text(state.walletNama, style = type.screenTitle, color = colors.textPrimary)
            state.parentWalletName?.let { parentName ->
                Text(
                    text = "Kantong dari $parentName",
                    style = type.pillLabel,
                    color = colors.textSecondary,
                    maxLines = 1,
                    modifier = Modifier
                        .background(colors.card, shapes.chip)
                        .border(dimens.hairline, colors.border, shapes.chip)
                        .padding(horizontal = dimens.gapM, vertical = dimens.gapXs),
                )
            }
            Text("Saldo ${state.saldoSaatIni}", style = type.rowMeta, color = colors.textSecondary)
            state.reportedBalanceHint?.let { hint ->
                Text(hint, style = type.caption, color = colors.warning)
            }
        }

        if (state.belumTerbaca > 0 && state.walletId != null) {
            TonalButton(
                text = "Cek ${state.belumTerbaca} notifikasi belum terbaca",
                shape = shapes.controlCompact,
                onClick = { onOpenReview(state.walletId) },
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
            Text("SALDO AWAL", style = type.sectionTitle, color = colors.textSecondary)
            Text(
                "Saldo awal sebelum mulai mencatat.",
                style = type.caption,
                color = colors.textMuted,
            )
            AmountInput(
                value = state.saldoAwalInput,
                onValueChange = onSaldoAwalInput,
                currencyCode = state.currencyCode,
            )
        }

        val parsedSaldo = if (isForeign) {
            CurrencyFormat.parseDecimalInputToMinor(state.saldoAwalInput, state.currencyCode)
        } else {
            state.saldoAwalInput.toLongOrNull()
        }
        val initialParsedSaldo = if (isForeign) {
            CurrencyFormat.parseDecimalInputToMinor(state.initialSaldoAwal, state.currencyCode)
        } else {
            state.initialSaldoAwal.toLongOrNull()
        }
        val hasSaldoChanged = parsedSaldo != null && parsedSaldo != initialParsedSaldo
        PrimaryButton(
            text = "Simpan",
            shape = shapes.controlCompact,
            onClick = {
                haptics.confirm()
                onSimpanSaldoAwal()
            },
            enabled = !state.menyimpan && hasSaldoChanged,
        )

        if (isForeign) {
            val parsedRate = state.rateInput.toLongOrNull()
            val rateValid = parsedRate != null && parsedRate >= 1L
            val rateChanged = rateValid && state.rateInput != state.initialRateInput
            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                Text("KURS MANUAL", style = type.sectionTitle, color = colors.textSecondary)
                BasicTextField(
                    value = state.rateInput,
                    onValueChange = onRateInput,
                    textStyle = type.bodyMoney.copy(color = colors.textPrimary),
                    cursorBrush = SolidColor(colors.accentLime),
                    singleLine = true,
                    visualTransformation = RupiahGroupingTransformation,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    decorationBox = { inner ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = dimens.touchTarget)
                                .background(colors.card, shapes.controlCompact)
                                .border(dimens.hairline, colors.border, shapes.controlCompact)
                                .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "1 ${state.currencyCode} = Rp",
                                style = type.bodyMoney,
                                color = colors.textMuted,
                            )
                            Spacer(Modifier.width(dimens.gapS))
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (state.rateInput.isEmpty()) {
                                    Text(
                                        text = CurrencyFormat.defaultRateFor(state.currencyCode).toString(),
                                        style = type.body,
                                        color = colors.textMuted,
                                    )
                                }
                                inner()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (state.rateInput.isNotEmpty() && !rateValid) {
                    Text("Kurs minimal Rp1.", style = type.caption, color = colors.danger)
                }
                TonalButton(
                    text = "Simpan kurs",
                    shape = shapes.controlCompact,
                    enabled = !state.menyimpan && rateChanged && rateValid,
                    onClick = {
                        haptics.confirm()
                        onSimpanKurs()
                    },
                )
            }
        }

        if (!state.isCash && state.parentWalletId == null && state.walletId != null) {
            TonalButton(
                text = "Tambah kantong",
                shape = shapes.controlCompact,
                onClick = {
                    subWalletName = ""
                    subWalletError = null
                    showAddSubWallet = true
                },
            )
        }

        Spacer(Modifier.height(dimens.gapM))
    }

    if (showAddSubWallet && state.walletId != null) {
        AlertDialog(
            onDismissRequest = { showAddSubWallet = false },
            containerColor = colors.surface,
            shape = shapes.dialog,
            title = {
                Text("Tambah kantong", style = type.screenTitle, color = colors.textPrimary)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(dimens.gapM)) {
                    Text(
                        text = "Kantong baru berada di bawah ${state.walletNama}.",
                        style = type.body,
                        color = colors.textSecondary,
                    )
                    BasicTextField(
                        value = subWalletName,
                        onValueChange = {
                            subWalletName = it.take(24)
                            subWalletError = null
                        },
                        textStyle = type.rowTitle.copy(color = colors.textPrimary),
                        cursorBrush = SolidColor(colors.accentLime),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        decorationBox = { inner ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = dimens.touchTarget)
                                    .background(colors.card, shapes.controlCompact)
                                    .border(dimens.hairline, colors.border, shapes.controlCompact)
                                    .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (subWalletName.isEmpty()) {
                                    Text(
                                        text = "Contoh: Tabungan, Dana Darurat",
                                        style = type.body,
                                        color = colors.textMuted,
                                    )
                                }
                                inner()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    subWalletError?.let { err ->
                        Text(err, style = type.caption, color = colors.danger)
                    }
                    PrimaryButton(
                        text = "Tambah",
                        shape = shapes.controlCompact,
                        enabled = subWalletName.isNotBlank(),
                        onClick = {
                            val err = onAddSubWallet(state.walletId, subWalletName.trim())
                            if (err != null) {
                                subWalletError = err
                            } else {
                                haptics.confirm()
                                showAddSubWallet = false
                                subWalletName = ""
                                subWalletError = null
                            }
                        },
                    )
                    TonalButton(
                        text = "Batal",
                        shape = shapes.controlCompact,
                        onClick = { showAddSubWallet = false },
                    )
                }
            },
            confirmButton = {},
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReconcileSheetHost(
    state: ReconcileSheetState,
    onPilihWallet: (String) -> Unit,
    onKembali: () -> Unit,
    onSaldoAsliInput: (String) -> Unit,
    onCocokkanSaldo: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!state.terbuka) return

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = YourMoneyTheme.colors.surface,
        shape = YourMoneyTheme.shapes.sheet,
    ) {
        AnimatedContent(
            targetState = state.pilihDompet,
            transitionSpec = {
                val forward = !targetState
                (slideInHorizontally(tween(YourMoneyMotion.SHEET_SWAP_MS)) { if (forward) it / 4 else -it / 4 } +
                    fadeIn(tween(YourMoneyMotion.SHEET_SWAP_MS)))
                    .togetherWith(
                        slideOutHorizontally(tween(160)) { if (forward) -it / 4 else it / 4 } +
                            fadeOut(tween(140)),
                    ).using(SizeTransform(clip = false))
            },
            label = "reconcileStep",
        ) { picking ->
            if (picking) {
                ReconcileWalletPicker(wallets = state.wallets, onPick = onPilihWallet)
            } else {
                ReconcileCocokkan(
                    state = state,
                    onKembali = onKembali,
                    onSaldoAsliInput = onSaldoAsliInput,
                    onCocokkanSaldo = onCocokkanSaldo,
                    onDismiss = onDismiss,
                )
            }
        }
    }
}

@Composable
private fun ReconcileWalletPicker(wallets: List<WalletChoiceUi>, onPick: (String) -> Unit) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = dimens.screenPadding)
            .navigationBarsPadding(),
    ) {
        Text("Pilih dompet", style = type.screenTitle, color = colors.textPrimary)
        Spacer(Modifier.height(dimens.gapM))
        wallets.forEach { wallet ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = dimens.rowMinHeight)
                    .rowPressable(shape = shapes.controlCompact) { onPick(wallet.id) }
                    .padding(horizontal = dimens.gapM, vertical = dimens.gapM),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    wallet.nama,
                    style = type.rowTitle,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                YmIcon(YourMoneyIcons.ChevronRight, tint = colors.textMuted, size = 16.dp)
            }
        }
        Spacer(Modifier.height(dimens.gapL))
    }
}

@Composable
private fun ReconcileCocokkan(
    state: ReconcileSheetState,
    onKembali: () -> Unit,
    onSaldoAsliInput: (String) -> Unit,
    onCocokkanSaldo: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val haptics = YourMoneyTheme.haptics

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = dimens.screenPadding)
            .imePadding()
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(dimens.gapM),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(dimens.gapXs)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.wallets.size > 1) {
                    Box(
                        modifier = Modifier
                            .size(dimens.touchTarget)
                            .semantics { contentDescription = "Kembali" }
                            .pressable(shape = shapes.controlCompact, onClick = onKembali),
                        contentAlignment = Alignment.Center,
                    ) {
                        YmIcon(YourMoneyIcons.ArrowBack, tint = colors.textSecondary)
                    }
                    Spacer(Modifier.width(dimens.gapXs))
                }
                Text(state.walletNama, style = type.screenTitle, color = colors.textPrimary)
            }
            Text("Tercatat: ${state.saldoPrediksi}", style = type.rowMeta, color = colors.textSecondary)
        }

        Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
            Text(
                "Selisih saldo akan dicatat sebagai penyesuaian.",
                style = type.caption,
                color = colors.textMuted,
            )
            AmountInput(
                value = state.saldoAsliInput,
                onValueChange = onSaldoAsliInput,
                placeholder = "Saldo asli",
                currencyCode = state.currencyCode,
            )
            if (state.reportedBalanceValue != null && state.reportedBalanceLabel != null) {
                TonalButton(
                    text = "Isi dari notifikasi · ${state.reportedBalanceLabel}",
                    shape = shapes.controlCompact,
                    onClick = {
                        val fillValue = if (CurrencyFormat.isForeign(state.currencyCode)) {
                            CurrencyFormat.formatMinorBare(
                                state.reportedBalanceValue,
                                state.currencyCode,
                                grouped = false,
                            )
                        } else {
                            state.reportedBalanceValue.toString()
                        }
                        onSaldoAsliInput(fillValue)
                    },
                )
            }
        }

        val parsedAsli = if (CurrencyFormat.isForeign(state.currencyCode)) {
            CurrencyFormat.parseDecimalInputToMinor(state.saldoAsliInput, state.currencyCode)
        } else {
            state.saldoAsliInput.toLongOrNull()
        }
        PrimaryButton(
            text = "Samakan",
            shape = shapes.controlCompact,
            onClick = {
                haptics.confirm()
                onCocokkanSaldo()
            },
            enabled = !state.menyimpan && parsedAsli != null,
        )

        Spacer(Modifier.height(dimens.gapM))
    }

    if (state.hasilCocok != null) {
        CocokkanHasilDialog(
            walletNama = state.walletNama,
            saldoBaru = state.saldoPrediksi,
            hasil = state.hasilCocok,
            onDismissRequest = onDismiss,
        )
    }
}

@Composable
private fun CocokkanHasilDialog(
    walletNama: String,
    saldoBaru: String,
    hasil: String,
    onDismissRequest: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes

    AlertDialog(
        onDismissRequest = onDismissRequest,
        containerColor = colors.surface,
        shape = shapes.dialog,
        title = {
            Text("$walletNama: $saldoBaru", style = type.screenTitle, color = colors.textPrimary)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapM)) {
                Text(hasil, style = type.body, color = colors.textSecondary)
                PrimaryButton(
                    text = "OK",
                    shape = shapes.controlCompact,
                    onClick = onDismissRequest,
                )
            }
        },
        confirmButton = {},
    )
}

@Composable
private fun AmountInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String? = null,
    currencyCode: String = "IDR",
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val currency = CurrencyFormat.byCode(currencyCode)
    val hasDecimals = currency.decimals > 0

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        textStyle = type.bodyMoney.copy(color = colors.textPrimary),
        cursorBrush = SolidColor(colors.accentLime),
        singleLine = true,
        visualTransformation = if (hasDecimals) VisualTransformation.None else RupiahGroupingTransformation,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (hasDecimals) KeyboardType.Decimal else KeyboardType.Number,
        ),
        decorationBox = { inner ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.card, shapes.controlCompact)
                    .border(dimens.hairline, colors.border, shapes.controlCompact)
                    .padding(dimens.cardPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(currency.symbol, style = type.bodyMoney, color = colors.textMuted)
                Spacer(Modifier.width(dimens.gapS))
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty() && placeholder != null) {
                        Text(placeholder, style = type.body, color = colors.textMuted)
                    }
                    inner()
                }
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = dimens.touchTarget),
    )
}
