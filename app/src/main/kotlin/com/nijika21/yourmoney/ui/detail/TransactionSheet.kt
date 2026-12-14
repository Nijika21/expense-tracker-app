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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.ui.cashentry.WaktuTanggalSheet
import com.nijika21.yourmoney.ui.cashentry.WalletChoice
import com.nijika21.yourmoney.ui.components.BuangPerubahanDialog
import com.nijika21.yourmoney.ui.components.DangerButton
import com.nijika21.yourmoney.ui.components.PrimaryButton
import com.nijika21.yourmoney.ui.components.RupiahGroupingTransformation
import com.nijika21.yourmoney.ui.components.SecondaryButton
import com.nijika21.yourmoney.ui.components.jenisColor
import com.nijika21.yourmoney.ui.components.rowPressable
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
    onSetNominal: (String) -> Unit,
    onSetBiayaAdmin: (String) -> Unit,
    onSambungkanPindah: (String, String) -> Unit,
    onCatatan: (String) -> Unit,
    onSetWallet: (String) -> Unit,
    onSetWaktu: (LocalDate, Int?) -> Unit,
    onSimpanPerubahan: () -> Unit,
    onDismiss: () -> Unit,
    onBuangPerubahan: () -> Unit,
    onHapus: () -> Unit,
) {
    if (!state.terbuka) return

    var mintaBuang by remember { mutableStateOf(false) }
    var pilihDompet by remember { mutableStateOf(false) }
    var pilihWaktu by remember { mutableStateOf(false) }
    var pilihPasangan by remember { mutableStateOf(false) }

    // Read through a live State: `confirmValueChange` is captured once when the
    // sheet state is first created, so closing over `state.dirty` directly would
    // pin it to whatever it was on the first composition.
    val adaPerubahan by rememberUpdatedState(state.dirty)

    // Two problems on the device, both fixed here rather than in the content:
    // the half-height sheet left the delete confirmation clipped at the screen
    // edge until it was dragged up by hand, and the system keyboard covered the
    // note field — the exact hazard §6.8 warns to budget for. Full height plus a
    // scrollable body means the field can always be brought above the keyboard.
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        // The ordering fix: a swipe down settles the sheet to Hidden *before*
        // `onDismissRequest` ever fires, so the sheet dropped away and the
        // prompt appeared over the empty space behind it — which read as a
        // glitch rather than a question. Vetoing the Hidden target while there
        // are unsaved edits keeps the sheet where it is, springs it back, and
        // lets the dialog come up over the still-visible form. The sheet only
        // leaves once the question has an answer.
        confirmValueChange = { target ->
            if (target == SheetValue.Hidden && adaPerubahan) {
                mintaBuang = true
                false
            } else {
                true
            }
        },
    )

    ModalBottomSheet(
        onDismissRequest = {
            when {
                // Tapping the scrim while a picker is up means "Edit kembali" —
                // a stray tap must never be able to throw edits away. The dirty-
                // dismiss prompt is its own AlertDialog now, with its own scrim,
                // so it isn't part of this sheet's dismiss routing anymore.
                pilihDompet || pilihWaktu || pilihPasangan -> {
                    pilihDompet = false
                    pilihWaktu = false
                    pilihPasangan = false
                }
                // Closing while dirty asks first, cheap when clean.
                state.dirty -> mintaBuang = true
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
            onSetNominal = onSetNominal,
            onSetBiayaAdmin = onSetBiayaAdmin,
            onCatatan = onCatatan,
            onPilihDompet = { pilihDompet = true },
            onPilihWaktu = { pilihWaktu = true },
            onPilihPasangan = { pilihPasangan = true },
            onSimpanPerubahan = onSimpanPerubahan,
            onHapus = onHapus,
        )
    }

    if (mintaBuang) {
        BuangPerubahanDialog(
            onBuang = onBuangPerubahan,
            onKembali = { mintaBuang = false },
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

    if (pilihPasangan) {
        SambungkanPindahSheet(
            candidates = state.kandidatPindah,
            onConfirm = { partnerId, biayaDigits ->
                pilihPasangan = false
                onSambungkanPindah(partnerId, biayaDigits)
            },
            onDismiss = { pilihPasangan = false },
        )
    }
}

@Composable
fun TransactionDetail(
    state: TransactionSheetState,
    catatanDraft: String,
    onSetNominal: (String) -> Unit,
    onSetBiayaAdmin: (String) -> Unit,
    onCatatan: (String) -> Unit,
    onPilihDompet: () -> Unit,
    onPilihWaktu: () -> Unit,
    onPilihPasangan: () -> Unit,
    onSimpanPerubahan: () -> Unit,
    onHapus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens

    var mintaKonfirmasi by remember { mutableStateOf(false) }
    var catatanFocused by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = dimens.screenPadding)
            .imePadding()
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(dimens.gapS),
    ) {
        Text(state.keterangan, style = type.screenTitle, color = colors.textPrimary)
        if (state.nominalBisaDiedit) {
            val prefix = when (state.jenis) {
                Jenis.MASUK, Jenis.KOREKSI_NAIK -> "+Rp"
                Jenis.KELUAR, Jenis.KOREKSI_TURUN -> "\u2212Rp"
                Jenis.PINDAH_DOMPET -> "\u2192 Rp"
            }
            val amountColor = jenisColor(state.jenis)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.card, YourMoneyTheme.shapes.field)
                    .border(dimens.hairline, colors.border, YourMoneyTheme.shapes.field)
                    .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(prefix, style = type.titleMoney, color = amountColor)
                BasicTextField(
                    value = state.nominalDraft,
                    onValueChange = onSetNominal,
                    textStyle = type.titleMoney.copy(color = amountColor),
                    singleLine = true,
                    cursorBrush = SolidColor(colors.accentLime),
                    visualTransformation = RupiahGroupingTransformation,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "ubah",
                    style = type.caption,
                    color = colors.accentLime,
                    modifier = Modifier.padding(start = dimens.gapS),
                )
            }
        } else {
            Text(state.amount, style = type.titleMoney, color = jenisColor(state.jenis))
        }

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

        if (state.biayaBisaDiedit) {
            BiayaEditRow(
                digits = state.biayaAdminDraft,
                onDigitsChange = onSetBiayaAdmin,
            )
        }

        if (state.bisaSambungkanPindah) {
            EditableRow(
                label = "Pindah dompet",
                value = if (state.kandidatPindah.isEmpty()) "Belum ada pasangan" else "Sambungkan",
                onClick = onPilihPasangan,
            )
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
                enabled = state.bisaSimpan,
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
                // The old wording ended "…tapi jejaknya tetap tersimpan," which
                // is true of the row in the database (§6.4 soft delete) and
                // meaningless to the person reading it: no screen shows a
                // deleted row and nothing can bring one back. A confirm dialog
                // that hints at recoverability is worse than none, so it now
                // says the thing it exists to say.
                Text(
                    "Hapus transaksi ini? Angkanya keluar dari saldo dan ringkasan, " +
                        "dan tidak bisa dikembalikan.",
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
            // `chip` is a 999dp stadium: on a full-width row it drew the press as
            // a giant lozenge across the sheet. A row wants a gentle radius.
            .rowPressable(shape = YourMoneyTheme.shapes.cardSmall, onClick = onClick),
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
                        .rowPressable(shape = YourMoneyTheme.shapes.cardSmall) { onPick(wallet.id) },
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
private fun BiayaEditRow(
    digits: String,
    onDigitsChange: (String) -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    var focused by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Biaya / Pajak", style = type.label, color = colors.textSecondary)
        Spacer(Modifier.weight(1f))
        BasicTextField(
            value = digits,
            onValueChange = onDigitsChange,
            textStyle = type.label.copy(
                fontWeight = androidx.compose.ui.text.font.FontWeight.W600,
                color = if (digits.isEmpty()) colors.textMuted else colors.textPrimary,
                textAlign = TextAlign.End,
            ),
            cursorBrush = SolidColor(colors.accentLime),
            singleLine = true,
            visualTransformation = RupiahGroupingTransformation,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done,
            ),
            decorationBox = { inner ->
                if (digits.isEmpty() && !focused) {
                    Text(
                        "0 (opsional)",
                        style = type.label.copy(
                            fontWeight = androidx.compose.ui.text.font.FontWeight.W600,
                            color = colors.textMuted,
                            textAlign = TextAlign.End,
                        ),
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    inner()
                }
            },
            modifier = Modifier
                .weight(2f)
                .onFocusChanged { focused = it.isFocused },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SambungkanPindahSheet(
    candidates: List<LinkCandidateUi>,
    onConfirm: (partnerId: String, biayaDigits: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens

    var picked by remember { mutableStateOf<LinkCandidateUi?>(null) }
    var biayaDigits by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = YourMoneyTheme.shapes.sheet,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = dimens.screenPadding)
                .imePadding()
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(dimens.gapS),
        ) {
            val selected = picked
            if (selected == null) {
                Text("Sambungkan pindah dompet", style = type.screenTitle, color = colors.textPrimary)
                Text(
                    "Pilih transaksi pasangan dari dompet lain untuk digabung jadi satu pindah dompet.",
                    style = type.caption,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(dimens.gapS))
                if (candidates.isEmpty()) {
                    Text(
                        "Belum ada transaksi lawan arah dari dompet lain yang bisa disambungkan.",
                        style = type.body,
                        color = colors.textMuted,
                        modifier = Modifier.padding(vertical = dimens.gapL),
                    )
                } else {
                    candidates.forEach { cand ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 60.dp)
                                .rowPressable(shape = YourMoneyTheme.shapes.cardSmall) {
                                    picked = cand
                                    biayaDigits = cand.suggestedBiayaDigits
                                }
                                .padding(vertical = dimens.gapS),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    cand.keterangan,
                                    style = type.rowTitle,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    cand.walletAndTime,
                                    style = type.rowMeta,
                                    color = colors.textMuted,
                                )
                            }
                            Text(
                                cand.amount,
                                style = type.bodyMoney,
                                color = jenisColor(cand.jenis),
                                modifier = Modifier.padding(start = dimens.gapS),
                            )
                        }
                    }
                }
            } else {
                Text("Gabungkan jadi pindah dompet", style = type.screenTitle, color = colors.textPrimary)
                Spacer(Modifier.height(dimens.gapXs))
                DetailRow("Dari", selected.sourceNama)
                DetailRow("Ke", selected.destNama)
                DetailRow("Nominal pindah", selected.transferNominal)
                if (selected.bisaBiaya) {
                    BiayaEditRow(
                        digits = biayaDigits,
                        onDigitsChange = { raw ->
                            biayaDigits = raw.filter { it.isDigit() }.trimStart('0').take(12)
                        },
                    )
                }
                Spacer(Modifier.height(dimens.gapM))
                PrimaryButton(
                    text = "Gabungkan",
                    onClick = { onConfirm(selected.id, biayaDigits) },
                    shape = YourMoneyTheme.shapes.ctaLime,
                )
                SecondaryButton(
                    text = "Pilih transaksi lain",
                    onClick = { picked = null },
                )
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