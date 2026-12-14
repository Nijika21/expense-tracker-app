package com.nijika21.yourmoney.ui.cashentry

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.ui.components.BottomActionBar
import com.nijika21.yourmoney.ui.components.BuangPerubahanDialog
import com.nijika21.yourmoney.ui.components.CardGroup
import com.nijika21.yourmoney.ui.components.PrimaryButton
import com.nijika21.yourmoney.ui.components.RowDivider
import com.nijika21.yourmoney.ui.components.RupiahGroupingTransformation
import com.nijika21.yourmoney.ui.components.SegmentedControl
import com.nijika21.yourmoney.ui.components.SlidingTrack
import com.nijika21.yourmoney.ui.components.pressable
import com.nijika21.yourmoney.ui.components.rowPressable
import com.nijika21.yourmoney.ui.icons.YmIcon
import com.nijika21.yourmoney.ui.icons.YourMoneyIcons
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CatatScreen(
    state: CatatUiState,
    onNominal: (String) -> Unit,
    onBiayaAdmin: (String) -> Unit,
    onJenis: (Jenis) -> Unit,
    onKeterangan: (String) -> Unit,
    onCatatan: (String) -> Unit,
    onTanggal: (LocalDate) -> Unit,
    onWaktu: (Int?) -> Unit,
    onWallet: (String) -> Unit,
    onWalletTujuan: (String) -> Unit,
    onSimpan: () -> Unit,
    onBatal: () -> Unit,
    onBuangDraft: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val haptics = YourMoneyTheme.haptics

    val pindah = state.jenis == Jenis.PINDAH_DOMPET
    var nonTunai by remember(state.walletId) {
        mutableStateOf(state.walletId != null && state.walletId != WalletIds.TUNAI)
    }

    var pilihDompet by remember { mutableStateOf(false) }
    var pilihDompetTujuan by remember { mutableStateOf(false) }
    var pilihTanggal by remember { mutableStateOf(false) }
    var catatanFocused by remember { mutableStateOf(false) }
    val keteranganFocusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()

    val keyboard = LocalSoftwareKeyboardController.current
    DisposableEffect(Unit) {
        onDispose { keyboard?.hide() }
    }

    var mintaBuang by remember { mutableStateOf(false) }
    val keluar = {
        keyboard?.hide()
        if (state.dirty) mintaBuang = true else onBatal()
    }
    BackHandler(enabled = state.dirty) {
        keyboard?.hide()
        mintaBuang = true
    }

    if (mintaBuang) {
        BuangPerubahanDialog(
            onBuang = {
                mintaBuang = false
                onBuangDraft()
                onBatal()
            },
            onKembali = { mintaBuang = false },
        )
    }

    val mengetik = WindowInsets.isImeVisible || state.menyimpan

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .imePadding(),
    ) {
        // Pinned top bar — Close icon is always reachable even while typing.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .padding(horizontal = dimens.gapM),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(dimens.touchTarget)
                    .pressable(shape = shapes.controlCompact, onClick = keluar),
                contentAlignment = Alignment.Center,
            ) {
                YmIcon(YourMoneyIcons.Close, tint = colors.textSecondary)
            }
            Text(
                text = if (pindah) "Pindah dompet" else "Catat",
                style = type.rowTitle,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.size(dimens.touchTarget))
        }
        if (listState.canScrollBackward) RowDivider()

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(
                start = dimens.screenPadding,
                end = dimens.screenPadding,
                top = dimens.gapM,
                bottom = if (mengetik) dimens.gapXl * 3 else dimens.gapL,
            ),
        ) {
            if (!pindah) {
                item(key = "walletMode") {
                    SegmentedControl(
                        options = listOf("Tunai", "Non-tunai"),
                        selectedIndex = if (nonTunai) 1 else 0,
                        onSelect = { index ->
                            if (index == 0) {
                                nonTunai = false
                                onWallet(WalletIds.TUNAI)
                            } else {
                                nonTunai = true
                                if (state.walletId == null || state.walletId == WalletIds.TUNAI) {
                                    state.wallets.firstOrNull { it.id != WalletIds.TUNAI }
                                        ?.let { onWallet(it.id) }
                                }
                            }
                        },
                    )
                    Spacer(Modifier.height(dimens.gapL))
                }
            }

            item(key = "nominal") {
                NominalField(
                    digits = state.nominalText,
                    onDigitsChange = onNominal,
                    onNext = { keteranganFocusRequester.requestFocus() },
                )
                Spacer(Modifier.height(dimens.gapL))
            }

            item(key = "detailsCard") {
                CardGroup {
                    if (!pindah) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(dimens.gapM),
                        ) {
                            SlidingTrack(
                                options = listOf("Keluar", "Masuk"),
                                selectedIndex = if (state.jenis == Jenis.MASUK) 1 else 0,
                                onSelect = { onJenis(if (it == 1) Jenis.MASUK else Jenis.KELUAR) },
                                trackColor = colors.minitrack,
                                trackShape = shapes.minitrack,
                                pillShape = shapes.pillInner,
                                thumbColorFor = { if (it == 0) colors.keluar else colors.masuk },
                                selectedInkFor = { if (it == 0) colors.keluarInk else colors.masukInk },
                            )
                        }
                        RowDivider()
                    }
                    if (pindah) {
                        TapRow(
                            label = "Dari",
                            value = state.wallets.firstOrNull { it.id == state.walletId }?.nama ?: "—",
                            onClick = { pilihDompet = true },
                            shape = shapes.cardTop,
                        )
                        RowDivider()
                        TapRow(
                            label = "Ke",
                            value = state.wallets.firstOrNull { it.id == state.walletTujuanId }
                                ?.nama ?: "Pilih dompet",
                            onClick = { pilihDompetTujuan = true },
                        )
                        RowDivider()
                    }
                    AnimatedVisibility(
                        visible = !pindah && nonTunai,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        Column {
                            TapRow(
                                label = "Dompet",
                                value = state.wallets.firstOrNull { it.id == state.walletId }?.nama ?: "—",
                                onClick = { pilihDompet = true },
                            )
                            RowDivider()
                        }
                    }
                    TapRow(
                        label = "Waktu",
                        value = state.jamRingkas,
                        onClick = { pilihTanggal = true },
                    )
                    RowDivider()
                    FieldRow(
                        label = "Keterangan",
                        value = state.keterangan,
                        placeholder = "Kopi, parkir...",
                        onValueChange = onKeterangan,
                        focusRequester = keteranganFocusRequester,
                    )
                    AnimatedVisibility(
                        visible = nonTunai || (pindah && state.walletId != WalletIds.TUNAI),
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        Column {
                            RowDivider()
                            BiayaFieldRow(
                                label = "Biaya",
                                digits = state.biayaAdminText,
                                onDigitsChange = onBiayaAdmin,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(dimens.gapM))
            }

            item(key = "catatan") {
                CatatanBox(
                    value = state.catatan,
                    onValueChange = onCatatan,
                    focused = catatanFocused,
                    onFocusChanged = { catatanFocused = it },
                )
            }
        }

        BottomActionBar {
            PrimaryButton(
                text = if (state.menyimpan) "Menyimpan…" else "Simpan",
                onClick = {
                    haptics.confirm()
                    keyboard?.hide()
                    onSimpan()
                },
                enabled = state.bisaSimpan,
                modifier = Modifier.weight(1f),
            )
        }
    }

    if (pilihDompet) {
        WalletPicker(
            wallets = if (pindah) state.wallets else state.wallets.filterNot { it.id == WalletIds.TUNAI },
            selectedId = state.walletId,
            onPick = {
                onWallet(it)
                pilihDompet = false
            },
            onDismiss = { pilihDompet = false },
        )
    }

    if (pilihDompetTujuan) {
        WalletPicker(
            wallets = state.wallets.filterNot { it.id == state.walletId },
            selectedId = state.walletTujuanId,
            onPick = {
                onWalletTujuan(it)
                pilihDompetTujuan = false
            },
            onDismiss = { pilihDompetTujuan = false },
        )
    }

    if (pilihTanggal) {
        WaktuTanggalSheet(
            initialEpochDay = state.tanggalEpochDay,
            initialMenit = state.waktuMenit,
            onConfirm = { date, menit ->
                onTanggal(date)
                onWaktu(menit)
                pilihTanggal = false
            },
            onDismiss = { pilihTanggal = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WalletPicker(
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
            modifier = Modifier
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
private fun TapRow(
    label: String,
    value: String,
    onClick: () -> Unit,
    shape: Shape = RectangleShape,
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

@Composable
private fun FieldRow(
    label: String,
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    focusRequester: FocusRequester? = null,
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
        Text(label, style = type.label, color = colors.textSecondary)
        Spacer(Modifier.width(dimens.gapM))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle = type.rowTitle.copy(
                color = colors.textPrimary,
                textAlign = TextAlign.End,
            ),
            cursorBrush = SolidColor(colors.accentLime),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            decorationBox = { inner ->
                if (value.isEmpty() && !focused) {
                    Text(
                        placeholder,
                        style = type.rowTitle.copy(
                            color = colors.textMuted,
                            textAlign = TextAlign.End,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                inner()
            },
            modifier = Modifier
                .weight(1f)
                .let { if (focusRequester != null) it.focusRequester(focusRequester) else it }
                .onFocusChanged { focused = it.isFocused },
        )
    }
}

@Composable
private fun BiayaFieldRow(
    label: String,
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
        Text(label, style = type.label, color = colors.textSecondary)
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

@Composable
private fun CatatanBox(
    value: String,
    onValueChange: (String) -> Unit,
    focused: Boolean,
    onFocusChanged: (Boolean) -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        textStyle = type.body.copy(color = colors.textPrimary),
        cursorBrush = SolidColor(colors.accentLime),
        decorationBox = { inner ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(colors.card, YourMoneyTheme.shapes.control)
                    .padding(dimens.cardPadding),
            ) {
                if (value.isEmpty() && !focused) {
                    Text("Tulis catatan...", style = type.body, color = colors.textMuted)
                }
                inner()
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 80.dp)
            .onFocusChanged { onFocusChanged(it.isFocused) },
    )
}

@Composable
private fun NominalField(
    digits: String,
    onDigitsChange: (String) -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val empty = digits.isEmpty()

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                "Rp",
                style = type.bodyMoney.copy(fontWeight = FontWeight.W600),
                color = colors.textMuted,
                modifier = Modifier.padding(end = dimens.gapS),
            )
            BasicTextField(
                value = digits,
                onValueChange = onDigitsChange,
                textStyle = type.catatMoney.copy(
                    color = if (empty) colors.textMuted else colors.textPrimary,
                    textAlign = TextAlign.Start,
                ),
                singleLine = true,
                cursorBrush = SolidColor(colors.accentLime),
                visualTransformation = RupiahGroupingTransformation,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(onNext = { onNext() }),
            )
        }
        Spacer(Modifier.height(dimens.cardPadding))
        Box(
            Modifier
                .width(144.dp)
                .height(2.dp)
                .background(colors.accentLime, CircleShape),
        )
    }
}
