package com.nijika21.yourmoney.ui.detail

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.width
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
import com.nijika21.yourmoney.ui.components.CardGroup
import com.nijika21.yourmoney.ui.components.DangerButton
import com.nijika21.yourmoney.ui.components.PrimaryButton
import com.nijika21.yourmoney.ui.components.RowDivider
import com.nijika21.yourmoney.ui.components.RupiahGroupingTransformation
import com.nijika21.yourmoney.ui.components.SecondaryButton
import com.nijika21.yourmoney.ui.components.jenisColor
import com.nijika21.yourmoney.ui.components.rowPressable
import com.nijika21.yourmoney.ui.icons.YmIcon
import com.nijika21.yourmoney.ui.icons.YourMoneyIcons
import com.nijika21.yourmoney.ui.theme.YourMoneyMotion
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme
import java.time.LocalDate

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

    val adaPerubahan by rememberUpdatedState(state.dirty)

    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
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
                pilihDompet || pilihWaktu || pilihPasangan -> {
                    pilihDompet = false
                    pilihWaktu = false
                    pilihPasangan = false
                }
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
    val shapes = YourMoneyTheme.shapes
    val haptics = YourMoneyTheme.haptics

    var mintaKonfirmasi by remember { mutableStateOf(false) }
    var catatanFocused by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .animateContentSize()
            .padding(horizontal = dimens.screenPadding)
            .imePadding()
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(dimens.gapM),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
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
                        .background(colors.card, shapes.controlCompact)
                        .border(dimens.hairline, colors.border, shapes.controlCompact)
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
                }
            } else {
                Text(state.amount, style = type.titleMoney, color = jenisColor(state.jenis))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                Badge(if (state.otomatis) "Otomatis" else "Manual")
                if (state.sudahDiubah) Badge("Diedit")
            }
        }

        CardGroup(shape = shapes.controlCompact) {
            if (state.dapatDiubah) {
                EditableRow("Dompet", state.walletNama, onClick = onPilihDompet)
            } else {
                DetailRow("Dompet", state.walletNama)
            }
            state.walletTujuanNama?.let {
                RowDivider()
                DetailRow("Ke", it)
            }
            RowDivider()
            if (state.dapatDiubah) {
                EditableRow("Waktu", state.waktu, onClick = onPilihWaktu)
            } else {
                DetailRow("Waktu", state.waktu)
            }
            if (state.biayaBisaDiedit) {
                RowDivider()
                BiayaEditRow(
                    digits = state.biayaAdminDraft,
                    onDigitsChange = onSetBiayaAdmin,
                )
            }
            if (state.bisaSambungkanPindah && state.kandidatPindah.isNotEmpty()) {
                RowDivider()
                EditableRow(
                    label = "Gabung transfer",
                    value = "${state.kandidatPindah.size} cocok",
                    onClick = onPilihPasangan,
                )
            }
        }

        BasicTextField(
            value = catatanDraft,
            onValueChange = onCatatan,
            textStyle = type.body.copy(color = colors.textPrimary),
            cursorBrush = SolidColor(colors.accentLime),
            decorationBox = { inner ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(colors.card, shapes.controlCompact)
                        .border(dimens.hairline, colors.border, shapes.controlCompact)
                        .padding(dimens.cardPadding),
                ) {
                    if (catatanDraft.isEmpty() && !catatanFocused) {
                        Text("Tulis catatan...", style = type.body, color = colors.textMuted)
                    }
                    inner()
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 80.dp)
                .onFocusChanged { catatanFocused = it.isFocused },
        )

        AnimatedContent(
            targetState = state.dirty,
            transitionSpec = {
                fadeIn(tween(YourMoneyMotion.SHEET_SWAP_MS)) togetherWith
                    fadeOut(tween(140))
            },
            label = "detailPrimaryAction",
        ) { isDirty ->
            if (isDirty) {
                PrimaryButton(
                    text = "Simpan",
                    shape = shapes.controlCompact,
                    onClick = {
                        haptics.confirm()
                        onSimpanPerubahan()
                    },
                    enabled = state.bisaSimpan,
                )
            } else {
                SecondaryButton(
                    text = "Hapus",
                    shape = shapes.controlCompact,
                    onClick = { mintaKonfirmasi = true },
                    borderColor = colors.danger,
                    textColor = colors.danger,
                )
            }
        }

        Spacer(Modifier.height(dimens.gapM))
    }

    if (mintaKonfirmasi) {
        HapusKonfirmasiDialog(
            onHapus = {
                haptics.reject()
                onHapus()
            },
            onDismissRequest = { mintaKonfirmasi = false },
        )
    }
}

@Composable
private fun HapusKonfirmasiDialog(
    onHapus: () -> Unit,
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
            Text("Hapus transaksi?", style = type.screenTitle, color = colors.textPrimary)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapM)) {
                Text("Tidak bisa dikembalikan.", style = type.body, color = colors.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(dimens.gapM)) {
                    DangerButton(
                        text = "Hapus",
                        shape = shapes.controlCompact,
                        onClick = onHapus,
                        modifier = Modifier.weight(1f),
                    )
                    SecondaryButton(
                        text = "Batal",
                        shape = shapes.controlCompact,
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
    val dimens = YourMoneyTheme.dimens

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = dimens.rowMinHeight)
            .rowPressable(onClick = onClick)
            .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = type.label, color = colors.textSecondary)
        Spacer(Modifier.width(dimens.gapM))
        Text(
            value,
            style = type.rowTitle,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(dimens.gapXs))
        YmIcon(YourMoneyIcons.ChevronRight, tint = colors.textMuted, size = 16.dp)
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
    val shapes = YourMoneyTheme.shapes

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = shapes.sheet,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = dimens.screenPadding)
                .navigationBarsPadding(),
        ) {
            Text("Dompet", style = YourMoneyTheme.typography.screenTitle, color = colors.textPrimary)
            Spacer(Modifier.height(dimens.gapM))
            wallets.forEach { wallet ->
                val selected = wallet.id == selectedId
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
                        style = YourMoneyTheme.typography.rowTitle,
                        color = if (selected) colors.accentLime else colors.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    if (selected) {
                        YmIcon(YourMoneyIcons.Check, tint = colors.accentLime, size = 20.dp)
                    }
                }
            }
            Spacer(Modifier.height(dimens.gapL))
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
    val dimens = YourMoneyTheme.dimens
    var focused by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = dimens.rowMinHeight)
            .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Biaya", style = type.label, color = colors.textSecondary)
        Spacer(Modifier.width(dimens.gapM))
        BasicTextField(
            value = digits,
            onValueChange = onDigitsChange,
            textStyle = type.rowTitle.copy(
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
                        "Opsional",
                        style = type.rowTitle.copy(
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
                .weight(1f)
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
    val shapes = YourMoneyTheme.shapes
    val haptics = YourMoneyTheme.haptics

    var picked by remember { mutableStateOf<LinkCandidateUi?>(null) }
    var biayaDigits by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = shapes.sheet,
    ) {
        AnimatedContent(
            targetState = picked,
            transitionSpec = {
                val forward = targetState != null
                (slideInHorizontally(tween(YourMoneyMotion.SHEET_SWAP_MS)) { if (forward) it / 4 else -it / 4 } +
                    fadeIn(tween(YourMoneyMotion.SHEET_SWAP_MS)))
                    .togetherWith(
                        slideOutHorizontally(tween(160)) { if (forward) -it / 4 else it / 4 } +
                            fadeOut(tween(140)),
                    ).using(SizeTransform(clip = false))
            },
            label = "linkTransferStep",
        ) { selected ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = dimens.screenPadding)
                    .imePadding()
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(dimens.gapM),
            ) {
                if (selected == null) {
                    Text("Gabung transfer", style = type.screenTitle, color = colors.textPrimary)
                    if (candidates.isEmpty()) {
                        Text(
                            "Belum ada pasangan.",
                            style = type.body,
                            color = colors.textMuted,
                            modifier = Modifier.padding(vertical = dimens.gapL),
                        )
                    } else {
                        CardGroup(shape = shapes.controlCompact) {
                            candidates.forEachIndexed { idx, cand ->
                                if (idx > 0) RowDivider()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = dimens.rowMinHeight)
                                        .rowPressable {
                                            picked = cand
                                            biayaDigits = cand.suggestedBiayaDigits
                                        }
                                        .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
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
                                    Spacer(Modifier.width(dimens.gapS))
                                    Text(
                                        cand.amount,
                                        style = type.bodyMoney,
                                        color = jenisColor(cand.jenis),
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Text("Konfirmasi transfer", style = type.screenTitle, color = colors.textPrimary)
                    CardGroup(shape = shapes.controlCompact) {
                        DetailRow("Dari", selected.sourceNama)
                        RowDivider()
                        DetailRow("Ke", selected.destNama)
                        RowDivider()
                        DetailRow("Nominal", selected.transferNominal)
                        if (selected.bisaBiaya) {
                            RowDivider()
                            BiayaEditRow(
                                digits = biayaDigits,
                                onDigitsChange = { raw ->
                                    biayaDigits = raw.filter { it.isDigit() }.trimStart('0').take(12)
                                },
                            )
                        }
                    }
                    PrimaryButton(
                        text = "Gabung",
                        shape = shapes.controlCompact,
                        onClick = {
                            haptics.confirm()
                            onConfirm(selected.id, biayaDigits)
                        },
                    )
                    SecondaryButton(
                        text = "Ganti",
                        shape = shapes.controlCompact,
                        onClick = { picked = null },
                    )
                }
                Spacer(Modifier.height(dimens.gapL))
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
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
        Text(label, style = type.label, color = colors.textSecondary)
        Spacer(Modifier.width(dimens.gapM))
        Text(
            value,
            style = type.rowTitle,
            color = colors.textPrimary,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun Badge(text: String) {
    val colors = YourMoneyTheme.colors
    Text(
        text,
        style = YourMoneyTheme.typography.pillLabel,
        color = colors.textSecondary,
        modifier = Modifier
            .background(colors.cardElevated, YourMoneyTheme.shapes.chip)
            .padding(horizontal = YourMoneyTheme.dimens.gapM, vertical = YourMoneyTheme.dimens.gapXs),
    )
}
