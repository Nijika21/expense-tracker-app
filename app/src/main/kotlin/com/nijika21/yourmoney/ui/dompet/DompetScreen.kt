package com.nijika21.yourmoney.ui.dompet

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
import com.nijika21.yourmoney.ui.components.pressable
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme

/**
 * Per-wallet detail (design 07). Design 07 dropped Home's old Total card along
 * with the inline list — the 24r wallet card now carries just the dot-tagged
 * wallet rows with their status sublabels. Tapping a wallet opens its
 * saldo-awal sheet ([WalletDetail]); "Samakan saldo sekarang" opens the separate
 * global Reconcile sheet ([ReconcileSheetHost]) — one flow, reached from one
 * place, rather than a per-wallet "Cocokkan" section repeated on every row's
 * sheet. PENGINGAT and FILE render their rows but stay inert — M4/M6/M9 own the
 * logic, and this pass must not pretend those milestones exist.
 */
@Composable
fun DompetScreen(
    state: DompetUiState,
    onOpenWallet: (String) -> Unit,
    onSamakanSaldo: () -> Unit,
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
            .verticalScroll(rememberScrollState())
            .padding(horizontal = dimens.screenPadding),
    ) {
        Spacer(Modifier.height(dimens.gapM))
        ScreenHeader(title = "Dompet")
        Spacer(Modifier.height(dimens.gapM))

        CardGroup(shape = YourMoneyTheme.shapes.cardWallet, bordered = false) {
            val lastIndex = state.wallets.lastIndex
            state.wallets.forEachIndexed { index, wallet ->
                if (index > 0) RowDivider()
                WalletRow(
                    row = wallet,
                    shape = when {
                        lastIndex == 0 -> YourMoneyTheme.shapes.card
                        index == 0 -> YourMoneyTheme.shapes.cardTop
                        index == lastIndex -> YourMoneyTheme.shapes.cardBottom
                        else -> RectangleShape
                    },
                    onClick = onOpenWallet,
                )
            }
        }

        Spacer(Modifier.height(dimens.gapM))
        PrimaryButton(text = "Samakan Saldo Sekarang", onClick = onSamakanSaldo, shape = YourMoneyTheme.shapes.ctaLime)

        Spacer(Modifier.height(dimens.gapL))
        Text(
            "PENDINGAT",
            style = type.sectionTitle,
            color = colors.textSecondary,
            modifier = Modifier.padding(bottom = dimens.gapS),
        )
        CardGroup {
            PengingatRow(
                label = "Catat tunai",
                meta = "tiap hari · 21:00",
                right = { PengingatToggle() },
            )
            RowDivider()
            PengingatRow(
                label = "Samakan saldo mingguan",
                meta = "Minggu · 20:00",
                right = { PengingatToggle() },
            )
            RowDivider()
            PengingatRow(
                label = "Samakan saldo bulanan",
                meta = "akhir bulan · wajib",
                right = {
                    Text("selalu", style = type.label, color = colors.textMuted)
                },
            )
        }

        Spacer(Modifier.height(dimens.gapL))
        Text(
            "FILE",
            style = type.sectionTitle,
            color = colors.textSecondary,
            modifier = Modifier.padding(bottom = dimens.gapS),
        )
        CardGroup {
            InertRow(
                label = "Folder PDF",
                // M6 hasn't shipped a real path setting yet — this is the
                // sensible default location, same one the mockup names.
                meta = "Your Money / Riwayat",
                action = "Ubah",
            )
            RowDivider()
            InertRow(
                // No real "last backup" timestamp exists yet either (M9 hasn't
                // started) — saying so plainly beats inventing one.
                label = "Backup data",
                meta = "Belum pernah",
                action = "Simpan",
            )
        }
        Spacer(Modifier.height(dimens.gapL))
    }
}

/**
 * A PENGINGAT-section row (design 07): label, schedule meta, and the trailing
 * control. The toggle rows render visually off and inert — the actual reminder
 * schedule and its persistence are M4, and this pass must not pretend M4 exists.
 */
@Composable
private fun PengingatRow(
    label: String,
    meta: String,
    right: @Composable () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = YourMoneyTheme.dimens.cardPadding, vertical = YourMoneyTheme.dimens.gapS),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = type.rowTitle, color = colors.textPrimary)
            Text(meta, style = type.caption, color = colors.textMuted)
        }
        right()
    }
}

/**
 * The design's 46×27 pill toggle, drawn in its honest off state. Not a control
 * yet — M4 owns the real switch, so there is nothing to tap here.
 */
@Composable
private fun PengingatToggle() {
    val colors = YourMoneyTheme.colors

    Box(
        modifier = Modifier
            .width(46.dp)
            .height(27.dp)
            .background(colors.cardElevated, CircleShape)
            .border(YourMoneyTheme.dimens.hairline, colors.border, CircleShape)
            .padding(start = 3.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .size(21.dp)
                .background(colors.textSecondary, CircleShape),
        )
    }
}

/**
 * A FILE-section row: title, meta line, and a lime action link that does
 * nothing yet — M6/M9 own the logic behind "Ubah"/"Simpan"; this is the UI
 * the account holder asked to have ready before those milestones land.
 */
@Composable
private fun InertRow(label: String, meta: String, action: String) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = YourMoneyTheme.dimens.cardPadding, vertical = YourMoneyTheme.dimens.gapS),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = type.rowTitle, color = colors.textPrimary)
            Text(meta, style = type.caption, color = colors.textMuted)
        }
        Text(action, style = type.label, color = colors.accentLimeDim)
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
            text = "Simpan Saldo Awal",
            onClick = onSimpanSaldoAwal,
            enabled = !state.menyimpan && state.saldoAwalInput.isNotEmpty(),
        )

        Spacer(Modifier.height(dimens.gapL))
    }
}

/**
 * The global "Samakan saldo sekarang" sheet — one [ModalBottomSheet], two
 * steps swapped inside it rather than two separate sheets, so picking a
 * wallet feels like advancing in place instead of closing one dialog to open
 * another. Step 2 is the same compare-and-correct UI [WalletDetail]'s old
 * Cocokkan section had, moved here rather than rewritten.
 */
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
        if (state.pilihDompet) {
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

@Composable
private fun ReconcileWalletPicker(wallets: List<WalletChoiceUi>, onPick: (String) -> Unit) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimens.screenPadding)
            .navigationBarsPadding(),
    ) {
        Text("Samakan saldo dompet mana?", style = type.screenTitle, color = colors.textPrimary)
        Spacer(Modifier.height(dimens.gapM))
        wallets.forEach { wallet ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .pressable { onPick(wallet.id) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(wallet.nama, style = type.rowTitle, color = colors.textPrimary)
            }
        }
        Spacer(Modifier.height(dimens.gapXl))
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

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimens.screenPadding)
            .imePadding()
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(dimens.gapS),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "←",
                style = type.rowTitle,
                color = colors.textSecondary,
                modifier = Modifier.pressable { onKembali() }.padding(dimens.gapXs),
            )
            Spacer(Modifier.width(dimens.gapS))
            Text(state.walletNama, style = type.screenTitle, color = colors.textPrimary)
        }
        Text("Perkiraan aplikasi: ${state.saldoPrediksi}", style = type.rowMeta, color = colors.textSecondary)

        Spacer(Modifier.height(dimens.gapM))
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
