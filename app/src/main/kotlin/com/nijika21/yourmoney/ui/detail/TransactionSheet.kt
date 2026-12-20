package com.nijika21.yourmoney.ui.detail

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nijika21.yourmoney.domain.model.Category
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.TalanganState
import com.nijika21.yourmoney.ui.cashentry.WaktuTanggalSheet
import com.nijika21.yourmoney.ui.components.BiayaFieldRow
import com.nijika21.yourmoney.ui.components.BuangPerubahanDialog
import com.nijika21.yourmoney.ui.components.CardGroup
import com.nijika21.yourmoney.ui.components.DangerButton
import com.nijika21.yourmoney.ui.components.EditableFieldRow
import com.nijika21.yourmoney.ui.components.PrimaryButton
import com.nijika21.yourmoney.ui.components.RowDivider
import com.nijika21.yourmoney.ui.components.RupiahGroupingTransformation
import com.nijika21.yourmoney.ui.components.TonalButton
import com.nijika21.yourmoney.ui.components.WalletPickerSheet
import com.nijika21.yourmoney.ui.components.jenisColor
import com.nijika21.yourmoney.ui.components.pressable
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
    onSetKeterangan: (String) -> Unit,
    onSambungkanPindah: (String, String) -> Unit,
    onCatatan: (String) -> Unit,
    onSetWallet: (String) -> Unit,
    onSetWalletTujuan: (String) -> Unit = {},
    onSetWaktu: (LocalDate, Int?) -> Unit,
    onSimpanPerubahan: () -> Unit,
    onDismiss: () -> Unit,
    onBuangPerubahan: () -> Unit,
    onHapus: () -> Unit,
    onSetCategory: (String?, Boolean) -> Unit = { _, _ -> },
    onToggleTalangan: () -> Unit = {},
    onOpenTalangan: () -> Unit = {},
) {
    if (!state.terbuka) return

    var mintaBuang by remember { mutableStateOf(false) }
    var pilihDompet by remember { mutableStateOf(false) }
    var pilihDompetTujuan by remember { mutableStateOf(false) }
    var pilihWaktu by remember { mutableStateOf(false) }
    var pilihPasangan by remember { mutableStateOf(false) }
    var pilihKategori by remember { mutableStateOf(false) }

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
                pilihDompet || pilihDompetTujuan || pilihWaktu || pilihPasangan || pilihKategori -> {
                    pilihDompet = false
                    pilihDompetTujuan = false
                    pilihWaktu = false
                    pilihPasangan = false
                    pilihKategori = false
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
            onSetKeterangan = onSetKeterangan,
            onCatatan = onCatatan,
            onPilihDompet = { pilihDompet = true },
            onPilihDompetTujuan = { pilihDompetTujuan = true },
            onPilihWaktu = { pilihWaktu = true },
            onPilihPasangan = { pilihPasangan = true },
            onPilihKategori = { pilihKategori = true },
            onToggleTalangan = onToggleTalangan,
            onOpenTalangan = onOpenTalangan,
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
        WalletPickerSheet(
            wallets = state.options,
            selectedId = state.draftWalletId,
            onPick = {
                onSetWallet(it)
                pilihDompet = false
            },
            onDismiss = { pilihDompet = false },
        )
    }

    if (pilihDompetTujuan) {
        WalletPickerSheet(
            wallets = state.walletTujuanOptions,
            selectedId = state.draftWalletTujuanId,
            onPick = {
                onSetWalletTujuan(it)
                pilihDompetTujuan = false
            },
            onDismiss = { pilihDompetTujuan = false },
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

    if (pilihKategori) {
        KategoriPickerSheet(
            categories = state.categories,
            selectedId = state.categoryIdDraft,
            merchantLabel = state.keterangan,
            initialSaveRule = state.saveMerchantRule,
            onConfirm = { id, saveRule ->
                onSetCategory(id, saveRule)
                pilihKategori = false
            },
            onDismiss = { pilihKategori = false },
        )
    }
}

@Composable
fun TransactionDetail(
    state: TransactionSheetState,
    catatanDraft: String,
    onSetNominal: (String) -> Unit,
    onSetBiayaAdmin: (String) -> Unit,
    onSetKeterangan: (String) -> Unit,
    onCatatan: (String) -> Unit,
    onPilihDompet: () -> Unit,
    onPilihDompetTujuan: () -> Unit = {},
    onPilihWaktu: () -> Unit,
    onPilihPasangan: () -> Unit,
    onSimpanPerubahan: () -> Unit,
    onHapus: () -> Unit,
    onPilihKategori: () -> Unit = {},
    onToggleTalangan: () -> Unit = {},
    onOpenTalangan: () -> Unit = {},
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
            if (state.keteranganBisaDiedit) {
                BasicTextField(
                    value = state.keteranganDraft,
                    onValueChange = onSetKeterangan,
                    textStyle = type.screenTitle.copy(color = colors.textPrimary),
                    singleLine = true,
                    cursorBrush = SolidColor(colors.accentLime),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    decorationBox = { inner ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .background(colors.card, shapes.controlCompact)
                                .border(dimens.hairline, colors.border, shapes.controlCompact)
                                .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                        ) {
                            if (state.keteranganDraft.isEmpty()) {
                                Text("Nama transaksi", style = type.screenTitle, color = colors.textMuted)
                            }
                            inner()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Text(state.keterangan, style = type.screenTitle, color = colors.textPrimary)
            }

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
                if (state.sudahDiubah) Badge("Diubah")
            }
        }

        CardGroup(shape = shapes.controlCompact) {
            val walletLabel = if (state.jenis == Jenis.PINDAH_DOMPET) "Dari" else "Dompet"
            if (state.dapatDiubah) {
                EditableFieldRow(walletLabel, state.walletNama, onClick = onPilihDompet)
            } else {
                DetailRow(walletLabel, state.walletNama)
            }
            state.walletTujuanNama?.let { tujuanNama ->
                RowDivider()
                if (state.dapatDiubah && state.jenis == Jenis.PINDAH_DOMPET) {
                    EditableFieldRow("Ke", tujuanNama, onClick = onPilihDompetTujuan)
                } else {
                    DetailRow("Ke", tujuanNama)
                }
            }
            RowDivider()
            if (state.dapatDiubah) {
                EditableFieldRow("Waktu", state.waktu, onClick = onPilihWaktu)
            } else {
                DetailRow("Waktu", state.waktu)
            }
            if (state.biayaBisaDiedit) {
                RowDivider()
                BiayaFieldRow(
                    digits = state.biayaAdminDraft,
                    onDigitsChange = onSetBiayaAdmin,
                )
            }
            if (state.categoryBisaDiedit) {
                RowDivider()
                EditableFieldRow(
                    label = "Kategori",
                    value = state.categoryNama,
                    onClick = onPilihKategori,
                )
            }
            if (state.jenis == Jenis.KELUAR && !state.isKoreksi) {
                when (state.talanganState) {
                    TalanganState.SETTLED -> {
                        RowDivider()
                        DetailRow("Talangan", "Lunas")
                    }
                    TalanganState.OPEN -> if (state.talanganPersistedOpen) {
                        RowDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = dimens.rowMinHeight)
                                .rowPressable(onClick = onToggleTalangan)
                                .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
                            ) {
                                Text("Talangan", style = type.label, color = colors.textSecondary)
                                Text("Belum lunas", style = type.rowTitle, color = colors.warning)
                            }
                            Spacer(Modifier.width(dimens.gapS))
                            Box(
                                modifier = Modifier
                                    .heightIn(min = dimens.touchTarget)
                                    .pressable(
                                        shape = shapes.chip,
                                        fill = colors.accentLime,
                                        press = colors.accentLimeInk,
                                        onClick = onOpenTalangan,
                                    )
                                    .padding(horizontal = dimens.cardPadding, vertical = dimens.gapS),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "Cocokkan",
                                    style = type.pillLabel,
                                    color = colors.accentLimeInk,
                                    maxLines = 1,
                                )
                            }
                        }
                    } else if (state.talanganBisaDiedit) {
                        RowDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = dimens.rowMinHeight)
                                .rowPressable(onClick = onToggleTalangan)
                                .padding(horizontal = dimens.cardPadding, vertical = dimens.gapXs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Tandai talangan",
                                style = type.label,
                                color = colors.textSecondary,
                                modifier = Modifier.weight(1f),
                            )
                            Switch(
                                checked = true,
                                onCheckedChange = null,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = colors.accentLimeInk,
                                    checkedTrackColor = colors.accentLime,
                                    checkedBorderColor = Color.Transparent,
                                    uncheckedThumbColor = colors.textSecondary,
                                    uncheckedTrackColor = colors.surface,
                                    uncheckedBorderColor = colors.borderStrong,
                                ),
                            )
                        }
                    }
                    null -> if (state.talanganBisaDiedit) {
                        RowDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = dimens.rowMinHeight)
                                .rowPressable(onClick = onToggleTalangan)
                                .padding(horizontal = dimens.cardPadding, vertical = dimens.gapXs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Tandai talangan",
                                style = type.label,
                                color = colors.textSecondary,
                                modifier = Modifier.weight(1f),
                            )
                            Switch(
                                checked = false,
                                onCheckedChange = null,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = colors.accentLimeInk,
                                    checkedTrackColor = colors.accentLime,
                                    checkedBorderColor = Color.Transparent,
                                    uncheckedThumbColor = colors.textSecondary,
                                    uncheckedTrackColor = colors.surface,
                                    uncheckedBorderColor = colors.borderStrong,
                                ),
                            )
                        }
                    }
                }
            }
            if (state.bisaSambungkanPindah && state.kandidatPindah.isNotEmpty()) {
                RowDivider()
                EditableFieldRow(
                    label = "Gabungkan transfer",
                    value = "${state.kandidatPindah.size} kandidat",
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
                        Text("Tambahkan catatan", style = type.body, color = colors.textMuted)
                    }
                    inner()
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 80.dp)
                .onFocusChanged { catatanFocused = it.isFocused },
        )

        state.errorText?.let { err ->
            Text(
                text = err,
                style = type.caption,
                color = colors.danger,
            )
        }

        AnimatedVisibility(
            visible = state.dirty,
            enter = expandVertically() + fadeIn(tween(YourMoneyMotion.SHEET_SWAP_MS)),
            exit = shrinkVertically() + fadeOut(tween(180)),
        ) {
            PrimaryButton(
                text = if (state.menyimpan) "Menyimpan..." else "Simpan",
                shape = shapes.controlCompact,
                onClick = {
                    haptics.confirm()
                    onSimpanPerubahan()
                },
                enabled = state.bisaSimpan,
            )
        }

        DangerButton(
            text = "Hapus",
            shape = shapes.controlCompact,
            onClick = { mintaKonfirmasi = true },
        )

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
                Text("Transaksi yang dihapus tidak dapat dikembalikan.", style = type.body, color = colors.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(dimens.gapM)) {
                    DangerButton(
                        text = "Hapus",
                        shape = shapes.controlCompact,
                        onClick = onHapus,
                        modifier = Modifier.weight(1f),
                    )
                    TonalButton(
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
                    Text("Gabungkan transfer", style = type.screenTitle, color = colors.textPrimary)
                    if (candidates.isEmpty()) {
                        Text(
                            "Tidak ada transaksi yang cocok.",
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
                            BiayaFieldRow(
                                digits = biayaDigits,
                                onDigitsChange = { raw ->
                                    biayaDigits = raw.filter { it.isDigit() }.trimStart('0').take(12)
                                },
                            )
                        }
                    }
                    PrimaryButton(
                        text = "Gabungkan",
                        shape = shapes.controlCompact,
                        onClick = {
                            haptics.confirm()
                            onConfirm(selected.id, biayaDigits)
                        },
                    )
                    TonalButton(
                        text = "Pilih ulang",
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KategoriPickerSheet(
    categories: List<Category>,
    selectedId: String?,
    merchantLabel: String,
    initialSaveRule: Boolean,
    onConfirm: (categoryId: String?, saveRule: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val canSaveRule = merchantLabel.trim().length >= 2
    var saveRule by remember(initialSaveRule) { mutableStateOf(initialSaveRule) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
            Text("Kategori", style = type.screenTitle, color = colors.textPrimary)
            if (canSaveRule) {
                Spacer(Modifier.height(dimens.gapM))
                CardGroup(bordered = false, shape = shapes.controlCompact) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = dimens.rowMinHeight)
                            .rowPressable { saveRule = !saveRule }
                            .padding(horizontal = dimens.cardPadding, vertical = dimens.gapXs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Simpan aturan untuk \"$merchantLabel\"",
                            style = type.label,
                            color = colors.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(dimens.gapS))
                        Switch(
                            checked = saveRule,
                            onCheckedChange = null,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colors.accentLimeInk,
                                checkedTrackColor = colors.accentLime,
                                checkedBorderColor = Color.Transparent,
                                uncheckedThumbColor = colors.textSecondary,
                                uncheckedTrackColor = colors.surface,
                                uncheckedBorderColor = colors.borderStrong,
                            ),
                        )
                    }
                }
            }
            Spacer(Modifier.height(dimens.gapM))
            KategoriOptionRow(
                nama = "Tanpa kategori",
                selected = selectedId == null,
                onClick = { onConfirm(null, false) },
            )
            categories.forEach { category ->
                KategoriOptionRow(
                    nama = category.nama,
                    selected = category.id == selectedId,
                    onClick = { onConfirm(category.id, canSaveRule && saveRule) },
                )
            }
            Spacer(Modifier.height(dimens.gapL))
        }
    }
}

@Composable
private fun KategoriOptionRow(
    nama: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val dimens = YourMoneyTheme.dimens

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = dimens.rowMinHeight)
            .rowPressable(shape = YourMoneyTheme.shapes.controlCompact, onClick = onClick)
            .padding(horizontal = dimens.gapM, vertical = dimens.gapM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = nama,
            style = YourMoneyTheme.typography.rowTitle,
            color = if (selected) colors.accentLime else colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            YmIcon(YourMoneyIcons.Check, tint = colors.accentLime, size = 20.dp)
        }
    }
}
