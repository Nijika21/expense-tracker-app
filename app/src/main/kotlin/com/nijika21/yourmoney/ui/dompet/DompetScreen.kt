package com.nijika21.yourmoney.ui.dompet

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.nijika21.yourmoney.ui.components.CardGroup
import com.nijika21.yourmoney.ui.components.PrimaryButton
import com.nijika21.yourmoney.ui.components.RowDivider
import com.nijika21.yourmoney.ui.components.ScreenHeader
import com.nijika21.yourmoney.ui.components.WalletRow
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme

/**
 * Per-wallet detail. The Total + per-wallet list Home used to show inline
 * (§6 item 11, moved here verbatim). Tapping a wallet opens its setup sheet
 * (M5, Dompet-07 opening balance + Reconcile-06) — see [WalletDetailSheet].
 */
@Composable
fun DompetScreen(
    state: DompetUiState,
    onOpenWallet: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .padding(horizontal = dimens.screenPadding),
    ) {
        Spacer(Modifier.height(dimens.gapM))
        ScreenHeader(title = "Dompet")
        Spacer(Modifier.height(dimens.gapM))

        CardGroup {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Total", style = type.label, color = colors.textSecondary)
                    Text(
                        if (state.saldoAwalKosong) {
                            "saldo awal belum diisi"
                        } else {
                            "perkiraan, belum dicocokkan"
                        },
                        style = type.caption,
                        color = colors.textSecondary,
                    )
                }
                Text(
                    state.totalSaldo,
                    style = type.titleMoney,
                    color = colors.textPrimary,
                )
            }
            val shapes = YourMoneyTheme.shapes
            val lastIndex = state.wallets.lastIndex
            state.wallets.forEachIndexed { index, wallet ->
                RowDivider()
                WalletRow(
                    row = wallet,
                    shape = if (index == lastIndex) shapes.cardBottom else RectangleShape,
                    onClick = onOpenWallet,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletDetailSheetHost(
    state: WalletSheetState,
    onSaldoAwalInput: (String) -> Unit,
    onSaldoAsliInput: (String) -> Unit,
    onSimpanSaldoAwal: () -> Unit,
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
        WalletDetail(
            state = state,
            onSaldoAwalInput = onSaldoAwalInput,
            onSaldoAsliInput = onSaldoAsliInput,
            onSimpanSaldoAwal = onSimpanSaldoAwal,
            onCocokkanSaldo = onCocokkanSaldo,
        )
    }
}

@Composable
private fun WalletDetail(
    state: WalletSheetState,
    onSaldoAwalInput: (String) -> Unit,
    onSaldoAsliInput: (String) -> Unit,
    onSimpanSaldoAwal: () -> Unit,
    onCocokkanSaldo: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimens.screenPadding)
            .imePadding()
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(dimens.gapS),
    ) {
        Text(state.walletNama, style = type.screenTitle, color = colors.textPrimary)
        Text("Saldo saat ini: ${state.saldoSaatIni}", style = type.rowMeta, color = colors.textSecondary)

        Spacer(Modifier.height(dimens.gapM))
        Text("SALDO AWAL", style = type.sectionTitle, color = colors.textSecondary)
        Text(
            "Dipakai untuk menghitung saldo — ubah kalau salah saat setup.",
            style = type.caption,
            color = colors.textMuted,
        )
        Spacer(Modifier.height(dimens.gapXs))
        AmountInput(value = state.saldoAwalInput, onValueChange = onSaldoAwalInput)
        Spacer(Modifier.height(dimens.gapXs))
        PrimaryButton(
            text = "Simpan saldo awal",
            onClick = onSimpanSaldoAwal,
            enabled = !state.menyimpan && state.saldoAwalInput.isNotEmpty(),
        )

        Spacer(Modifier.height(dimens.gapL))
        Text("COCOKKAN SALDO", style = type.sectionTitle, color = colors.textSecondary)
        Text(
            "Ketik angka yang benar-benar terlihat di aplikasi bank/e-wallet. " +
                "Selisihnya dicatat sebagai koreksi, di luar Keluar dan Masuk.",
            style = type.caption,
            color = colors.textMuted,
        )
        Spacer(Modifier.height(dimens.gapXs))
        AmountInput(
            value = state.saldoAsliInput,
            onValueChange = onSaldoAsliInput,
            placeholder = "Saldo asli sekarang",
        )
        Spacer(Modifier.height(dimens.gapXs))
        PrimaryButton(
            text = "Cocokkan",
            onClick = onCocokkanSaldo,
            enabled = !state.menyimpan && state.saldoAsliInput.isNotEmpty(),
        )
        state.hasilCocok?.let {
            Spacer(Modifier.height(dimens.gapXs))
            Text(it, style = type.rowMeta, color = colors.textSecondary)
        }

        Spacer(Modifier.height(dimens.gapL))
    }
}

/** A plain digit field — no caret-tap/grouping tricks (§8), since these are typed fresh, not edited in place. */
@Composable
private fun AmountInput(value: String, onValueChange: (String) -> Unit, placeholder: String? = null) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        textStyle = type.bodyMoney.copy(color = colors.textPrimary),
        cursorBrush = SolidColor(colors.accentLime),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        decorationBox = { inner ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(colors.card, YourMoneyTheme.shapes.field)
                    .border(dimens.hairline, colors.border, YourMoneyTheme.shapes.field)
                    .padding(dimens.cardPadding),
            ) {
                Text("Rp", style = type.bodyMoney, color = colors.textMuted)
                Spacer(Modifier.width(dimens.gapXs))
                if (value.isEmpty() && placeholder != null) {
                    Text(placeholder, style = type.body, color = colors.textMuted)
                } else {
                    inner()
                }
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
    )
}
