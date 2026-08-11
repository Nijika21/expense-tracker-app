package com.nijika21.yourmoney.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nijika21.yourmoney.ui.cashentry.WaktuTanggalSheet
import com.nijika21.yourmoney.ui.cashentry.WalletChoice
import com.nijika21.yourmoney.ui.components.DangerButton
import com.nijika21.yourmoney.ui.components.PrimaryButton
import com.nijika21.yourmoney.ui.components.SecondaryButton
import com.nijika21.yourmoney.ui.components.jenisColor
import com.nijika21.yourmoney.ui.components.pressable
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme
import java.time.LocalDate

/**
 * Hosts [TransactionDetail] in a `ModalBottomSheet` and runs §8.4's dirty-dismiss
 * prompt and the pickers.
 *
 * The contents are a stateless composable taking the state plus callbacks, and the
 * sheet does nothing but host them (§6.8). If corrections outgrow a sheet later,
 * promoting this to a route is a hosting change rather than a rewrite.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionSheetHost(
    state: TransactionSheetState,
    catatanDraft: String,
    onCatatan: (String) -> Unit,
    onSetWallet: (String) -> Unit,
    onSetWaktu: (LocalDate, Int?) -> Unit,
    onSimpanPerubahan: () -> Unit,
    onDismiss: () -> Unit,
    onBuangPerubahan: () -> Unit,
    onHapus: () -> Unit,
) {
    if (!state.terbuka) return

    // Two problems on the device, both fixed here rather than in the content:
    // the half-height sheet left the delete confirmation clipped at the screen
    // edge until it was dragged up by hand, and the system keyboard covered the
    // note field — the exact hazard §6.8 warns to budget for. Full height plus a
    // scrollable body means the field can always be brought above the keyboard.
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // §8.4 dirty-dismiss: null = editing, one of the two confirm prompts below.
    var penutupan by remember { mutableStateOf<TutupPrompt?>(null) }
    var pilihDompet by remember { mutableStateOf(false) }
    var pilihWaktu by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = {
            when {
                // Tapping the scrim while a picker is up means "Edit kembali" —
                // a stray tap must never be able to throw edits away. The dirty-
                // dismiss prompt is its own AlertDialog now, with its own scrim,
                // so it isn't part of this sheet's dismiss routing anymore.
                pilihDompet || pilihWaktu -> {
                    pilihDompet = false
                    pilihWaktu = false
                }
                // Closing while dirty asks first, cheap when clean.
                state.dirty -> penutupan = TutupPrompt.SIMPAN
                else -> onDismiss()
            }
        },
        sheetState = sheetState,
        containerColor = YourMoneyTheme.colors.surface,
        shape = YourMoneyTheme.shapes.sheet,
    ) {
        TransactionDetail(
            state = state,
            catatanDraft = catatanDraft,
            onCatatan = onCatatan,
            onPilihDompet = { pilihDompet = true },
            onPilihWaktu = { pilihWaktu = true },
            onSimpanPerubahan = onSimpanPerubahan,
            onHapus = onHapus,
        )
    }

    when (penutupan) {
        null -> Unit
        TutupPrompt.SIMPAN -> TutupPromptDialog(
            label = "Simpan perubahan ini?",
            hint = "Ya, simpan untuk menuliskan semua yang baru kau ubah.",
            primary = "Ya, simpan",
            onPrimary = onSimpanPerubahan,
            danger = "Buang perubahan",
            onDanger = { penutupan = TutupPrompt.BUANG },
            onDismissRequest = { penutupan = null },
        )
        TutupPrompt.BUANG -> TutupPromptDialog(
            label = "Yakin ingin membuang perubahan ini?",
            hint = "Perubahan yang belum disimpan akan hilang.",
            primary = "Ya, buang",
            onPrimary = onBuangPerubahan,
            danger = "Batal",
            onDanger = { penutupan = null },
            onDismissRequest = { penutupan = null },
        )
    }

    if (pilihDompet) {
        DompetSheet(
            wallets = state.options,
            selectedId = state.draftWalletId,
            onPick = {
                onSetWallet(it)
                pilihDompet = false
            },
            onDismiss = { pilihDompet = false },
        )
    }

    if (pilihWaktu) {
        WaktuTanggalSheet(
            initialEpochDay = state.draftEpochDay,
            initialMenit = state.draftMenit,
            onConfirm = { date, menit ->
                onSetWaktu(date, menit)
                pilihWaktu = false
            },
            onDismiss = { pilihWaktu = false },
        )
    }
}

/** One of the two dirty-dismiss prompts from §8.4, as its own popup — a real
 * `AlertDialog` (own window, own scrim) stacked over the sheet rather than a
 * state swap of the sheet's own content. Tap-outside routes back to editing
 * via [onDismissRequest], same semantics the sheet-hosted version had. */
@Composable
private fun TutupPromptDialog(
    label: String,
    hint: String,
    primary: String,
    onPrimary: () -> Unit,
    danger: String,
    onDanger: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens

    AlertDialog(
        onDismissRequest = onDismissRequest,
        containerColor = colors.surface,
        shape = YourMoneyTheme.shapes.sheet,
        title = { Text(label, style = type.screenTitle, color = colors.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapM)) {
                Text(hint, style = type.body, color = colors.textSecondary)
                PrimaryButton(
                    text = primary,
                    onClick = onPrimary,
                    shape = YourMoneyTheme.shapes.ctaLime,
                )
                DangerButton(text = danger, onClick = onDanger)
            }
        },
        confirmButton = {},
    )
}

@Composable
fun TransactionDetail(
    state: TransactionSheetState,
    catatanDraft: String,
    onCatatan: (String) -> Unit,
    onPilihDompet: () -> Unit,
    onPilihWaktu: () -> Unit,
    onSimpanPerubahan: () -> Unit,
    onHapus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens

    var mintaKonfirmasi by remember { mutableStateOf(false) }
    // The hint is about an empty field, not empty text — it should clear the
    // moment the field is tapped, not linger until the first character lands.
    var catatanFocused by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = dimens.screenPadding)
            // A text field inside a sheet needs both, or the keyboard covers it.
            .imePadding()
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(dimens.gapS),
    ) {
        Text(state.keterangan, style = type.screenTitle, color = colors.textPrimary)
        Text(state.amount, style = type.titleMoney, color = jenisColor(state.jenis))

        Row(horizontalArrangement = Arrangement.spacedBy(dimens.gapS)) {
            Badge(if (state.otomatis) "otomatis" else "dicatat sendiri")
            if (state.sudahDiubah) Badge("pernah diubah")
            if (state.dirty) Badge("belum disimpan", accent = true)
        }

        Spacer(Modifier.height(dimens.gapS))

        // §8.4: manual rows edit the wallet and time in place; automatic rows
        // show the same information read-only (provenance is not user-owned).
        if (state.dapatDiubah) {
            EditableRow("Dompet", state.walletNama, onClick = onPilihDompet)
        } else {
            DetailRow("Dompet", state.walletNama)
        }
        state.walletTujuanNama?.let { DetailRow("Ke dompet", it) }
        if (state.dapatDiubah) {
            EditableRow("Waktu", state.waktu, onClick = onPilihWaktu)
        } else {
            DetailRow("Waktu", state.waktu)
        }

        Spacer(Modifier.height(dimens.gapM))
        Text("Catatan", style = type.label, color = colors.textSecondary)
        // No separate Simpan for the note by design: it is part of the §8.4 dirty
        // triple, and it commits with "Simpan Perubahan" (or is discarded with it).
        BasicTextField(
            value = catatanDraft,
            onValueChange = onCatatan,
            textStyle = type.body.copy(color = colors.textPrimary),
            cursorBrush = SolidColor(colors.accentLime),
            decorationBox = { inner ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(colors.card, YourMoneyTheme.shapes.field)
                        .border(dimens.hairline, colors.border, YourMoneyTheme.shapes.field)
                        .padding(dimens.cardPadding),
                ) {
                    if (catatanDraft.isEmpty() && !catatanFocused) {
                        Text(
                            "Tambahkan catatan (opsional)",
                            style = type.caption,
                            color = colors.textMuted,
                        )
                    }
                    inner()
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .onFocusChanged { catatanFocused = it.isFocused },
        )

        Spacer(Modifier.height(dimens.gapM))

        // §8.4 morph: while dirty the slot is the save button — deleting returns
        // once the change is saved or discarded. Clean, it is the delete flow.
        //
        // Gated on `dirty` alone, not `dirty && dapatDiubah`: an automatic row
        // can still go dirty through Catatan even though its Dompet/Waktu stay
        // read-only (no `EditableRow` exists for them to draft through), and
        // that catatan-only edit needs a way to actually save — "a notification
        // row can only get its description edited" is the whole point, and a
        // description edit with no reachable save button isn't that.
        if (state.dirty) {
            PrimaryButton(
                text = "Simpan Perubahan",
                onClick = onSimpanPerubahan,
                shape = YourMoneyTheme.shapes.ctaLime,
            )
        } else {
            SecondaryButton(
                text = "Hapus Transaksi",
                onClick = { mintaKonfirmasi = true },
                borderColor = colors.danger,
                textColor = colors.danger,
            )
        }

        Spacer(Modifier.height(dimens.gapL))
    }

    if (mintaKonfirmasi) {
        HapusKonfirmasiDialog(
            onHapus = onHapus,
            onDismissRequest = { mintaKonfirmasi = false },
        )
    }
}

/** Delete confirmation for §8.4, as its own popup rather than an inline swap
 * of the button row — delete moves a balance, so it keeps an explicit
 * confirm (§6.8), now with its own scrim instead of borrowing the sheet's. */
@Composable
private fun HapusKonfirmasiDialog(
    onHapus: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens

    AlertDialog(
        onDismissRequest = onDismissRequest,
        containerColor = colors.surface,
        shape = YourMoneyTheme.shapes.sheet,
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapM)) {
                Text(
                    "Hapus transaksi ini? Angkanya keluar dari saldo dan ringkasan, " +
                        "tapi jejaknya tetap tersimpan.",
                    style = type.body,
                    color = colors.textSecondary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(dimens.gapM)) {
                    // Not the lime button. Lime is the affirmative accent used
                    // for saving; wearing it here would make deleting look
                    // like the agreeable choice.
                    DangerButton(
                        text = "Ya, hapus",
                        onClick = onHapus,
                        modifier = Modifier.weight(1f),
                    )
                    SecondaryButton(
                        text = "Batal",
                        onClick = onDismissRequest,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        },
        confirmButton = {},
    )
}

enum class TutupPrompt { SIMPAN, BUANG }

@Composable
private fun EditableRow(
    label: String,
    value: String,
    onClick: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .pressable(shape = YourMoneyTheme.shapes.chip, scaleDown = 1f, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = type.label, color = colors.textSecondary)
        Spacer(Modifier.weight(1f))
        Text(
            value,
            style = type.label.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.W600),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            "ubah",
            style = type.caption,
            color = colors.accentLime,
            textAlign = TextAlign.End,
            modifier = Modifier.padding(start = YourMoneyTheme.dimens.gapS),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DompetSheet(
    wallets: List<WalletChoice>,
    selectedId: String?,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val dimens = YourMoneyTheme.dimens

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = YourMoneyTheme.shapes.sheet,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = dimens.screenPadding)
                .navigationBarsPadding(),
        ) {
            Text(
                "Dompet",
                style = YourMoneyTheme.typography.screenTitle,
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(dimens.gapM))
            wallets.forEach { wallet ->
                val selected = wallet.id == selectedId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .pressable { onPick(wallet.id) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        wallet.nama,
                        style = YourMoneyTheme.typography.rowTitle,
                        color = if (selected) colors.accentLime else colors.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    if (selected) {
                        Text(
                            "dipakai",
                            style = YourMoneyTheme.typography.caption,
                            color = colors.accentLime,
                        )
                    }
                }
            }
            Spacer(Modifier.height(dimens.gapXl))
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = type.label, color = colors.textSecondary)
        Spacer(Modifier.weight(1f))
        Text(value, style = type.body, color = colors.textPrimary, textAlign = TextAlign.End)
    }
}

@Composable
private fun Badge(text: String, accent: Boolean = false) {
    val colors = YourMoneyTheme.colors
    Text(
        text,
        style = YourMoneyTheme.typography.caption,
        color = if (accent) colors.accentLime else colors.textMuted,
        modifier = Modifier
            .background(colors.cardElevated, YourMoneyTheme.shapes.chip)
            .padding(horizontal = YourMoneyTheme.dimens.gapS, vertical = 4.dp),
    )
}