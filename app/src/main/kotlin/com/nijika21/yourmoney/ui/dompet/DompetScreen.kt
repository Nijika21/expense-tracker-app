package com.nijika21.yourmoney.ui.dompet

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nijika21.yourmoney.ui.components.CardGroup
import com.nijika21.yourmoney.ui.components.CollapsingLargeTitle
import com.nijika21.yourmoney.ui.components.CollapsingScreenScaffold
import com.nijika21.yourmoney.ui.components.PrimaryButton
import com.nijika21.yourmoney.ui.components.RowDivider
import com.nijika21.yourmoney.ui.components.RupiahGroupingTransformation
import com.nijika21.yourmoney.ui.components.SectionHeader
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
    focusSpotlightSamakan: Boolean = false,
    bottomBarClearance: Dp = 88.dp,
    modifier: Modifier = Modifier,
) {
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
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletDetailSheetHost(
    state: WalletSheetState,
    onSaldoAwalInput: (String) -> Unit,
    onSimpanSaldoAwal: () -> Unit,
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
        )
    }
}

@Composable
private fun WalletDetail(
    state: WalletSheetState,
    onSaldoAwalInput: (String) -> Unit,
    onSimpanSaldoAwal: () -> Unit,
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
            Text(state.walletNama, style = type.screenTitle, color = colors.textPrimary)
            Text("Saldo ${state.saldoSaatIni}", style = type.rowMeta, color = colors.textSecondary)
        }

        Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
            Text("SALDO AWAL", style = type.sectionTitle, color = colors.textSecondary)
            Text(
                "Saldo awal sebelum mulai menggunakan aplikasi.",
                style = type.caption,
                color = colors.textMuted,
            )
            AmountInput(value = state.saldoAwalInput, onValueChange = onSaldoAwalInput)
        }

        PrimaryButton(
            text = "Simpan",
            shape = shapes.controlCompact,
            onClick = {
                haptics.confirm()
                onSimpanSaldoAwal()
            },
            enabled = !state.menyimpan && state.saldoAwalInput.isNotEmpty(),
        )

        Spacer(Modifier.height(dimens.gapM))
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
            )
        }

        PrimaryButton(
            text = "Samakan",
            shape = shapes.controlCompact,
            onClick = {
                haptics.confirm()
                onCocokkanSaldo()
            },
            enabled = !state.menyimpan && state.saldoAsliInput.isNotEmpty(),
        )

        Spacer(Modifier.height(dimens.gapM))
    }

    if (state.hasilCocok != null) {
        CocokkanHasilDialog(
            walletNama = state.walletNama,
            saldoBaru = state.saldoPrediksi,
            hasil = state.hasilCocok,
            onDismissRequest = onKembali,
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
private fun AmountInput(value: String, onValueChange: (String) -> Unit, placeholder: String? = null) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        textStyle = type.bodyMoney.copy(color = colors.textPrimary),
        cursorBrush = SolidColor(colors.accentLime),
        singleLine = true,
        visualTransformation = RupiahGroupingTransformation,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        decorationBox = { inner ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.card, shapes.controlCompact)
                    .border(dimens.hairline, colors.border, shapes.controlCompact)
                    .padding(dimens.cardPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Rp", style = type.bodyMoney, color = colors.textMuted)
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
