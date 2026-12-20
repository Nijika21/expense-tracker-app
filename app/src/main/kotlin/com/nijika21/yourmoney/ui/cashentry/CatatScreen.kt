package com.nijika21.yourmoney.ui.cashentry

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nijika21.yourmoney.domain.model.Category
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.money.CurrencyFormat
import com.nijika21.yourmoney.ui.components.BiayaFieldRow
import com.nijika21.yourmoney.ui.components.BottomActionBar
import com.nijika21.yourmoney.ui.components.BuangPerubahanDialog
import com.nijika21.yourmoney.ui.components.CardGroup
import com.nijika21.yourmoney.ui.components.EditableFieldRow
import com.nijika21.yourmoney.ui.components.PrimaryButton
import com.nijika21.yourmoney.ui.components.RowDivider
import com.nijika21.yourmoney.ui.components.RupiahGroupingTransformation
import com.nijika21.yourmoney.ui.components.SlidingTrack
import com.nijika21.yourmoney.ui.components.WalletPickerSheet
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
    onCategory: (String?) -> Unit = {},
    onTalangan: (Boolean) -> Unit = {},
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
    var pickCategory by remember { mutableStateOf(false) }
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
                    .semantics { contentDescription = "Tutup" }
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
            if (state.wallets.size > 1) {
                item(key = "walletMode") {
                    val modeIndex = when {
                        pindah -> 2
                        nonTunai -> 1
                        else -> 0
                    }
                    SlidingTrack(
                        options = listOf("Tunai", "Non-tunai", "Pindah"),
                        selectedIndex = modeIndex,
                        onSelect = { index ->
                            when (index) {
                                0 -> {
                                    nonTunai = false
                                    if (pindah) onJenis(Jenis.KELUAR)
                                    onWallet(WalletIds.TUNAI)
                                }
                                1 -> {
                                    nonTunai = true
                                    if (pindah) onJenis(Jenis.KELUAR)
                                    if (state.walletId == null || state.walletId == WalletIds.TUNAI) {
                                        state.wallets.firstOrNull { it.id != WalletIds.TUNAI }
                                            ?.let { onWallet(it.id) }
                                    }
                                }
                                2 -> {
                                    onJenis(Jenis.PINDAH_DOMPET)
                                    val srcId = state.walletId ?: state.wallets.firstOrNull()?.id
                                    if (srcId != null && state.walletId == null) {
                                        onWallet(srcId)
                                    }
                                    if (state.walletTujuanId == null || state.walletTujuanId == srcId) {
                                        state.wallets.firstOrNull { it.id != srcId }
                                            ?.let { onWalletTujuan(it.id) }
                                    }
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
                    currencyCode = state.currencyCode,
                )
                state.idrPreviewLabel?.let { preview ->
                    Spacer(Modifier.height(dimens.gapS))
                    Text(
                        text = preview,
                        style = type.caption,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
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
                        EditableFieldRow(
                            label = "Dari",
                            value = state.wallets.firstOrNull { it.id == state.walletId }?.nama ?: "—",
                            onClick = { pilihDompet = true },
                            shape = shapes.cardTop,
                        )
                        RowDivider()
                        EditableFieldRow(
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
                            EditableFieldRow(
                                label = "Dompet",
                                value = state.wallets.firstOrNull { it.id == state.walletId }?.nama ?: "—",
                                onClick = { pilihDompet = true },
                            )
                            RowDivider()
                        }
                    }
                    EditableFieldRow(
                        label = "Waktu",
                        value = state.jamRingkas,
                        onClick = { pilihTanggal = true },
                    )
                    RowDivider()
                    FieldRow(
                        label = "Keterangan",
                        value = state.keterangan,
                        placeholder = if (pindah) "Wajib · contoh: Tarik tunai, top up" else "Wajib · contoh: Kopi, parkir",
                        onValueChange = onKeterangan,
                        focusRequester = keteranganFocusRequester,
                    )
                    AnimatedVisibility(
                        visible = state.jenis == Jenis.KELUAR,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        Column {
                            RowDivider()
                            EditableFieldRow(
                                label = "Kategori",
                                value = if (state.isAutoCategory) "${state.selectedCategoryName} · Otomatis" else state.selectedCategoryName,
                                onClick = { pickCategory = true },
                            )
                            RowDivider()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = dimens.rowMinHeight)
                                    .rowPressable { onTalangan(!state.isTalangan) }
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
                                    checked = state.isTalangan,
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
                    AnimatedVisibility(
                        visible = nonTunai || (pindah && state.walletId != WalletIds.TUNAI),
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        Column {
                            RowDivider()
                            BiayaFieldRow(
                                label = "Biaya admin",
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

        state.errorText?.let { err ->
            Text(
                text = err,
                style = type.caption,
                color = colors.danger,
                modifier = Modifier.padding(horizontal = dimens.screenPadding, vertical = dimens.gapXs),
            )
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
        WalletPickerSheet(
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
        WalletPickerSheet(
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

    if (pickCategory) {
        CategoryPickerSheet(
            categories = state.categories,
            selectedId = state.selectedCategoryId,
            onPick = { id ->
                onCategory(id)
                pickCategory = false
            },
            onDismiss = { pickCategory = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryPickerSheet(
    categories: List<Category>,
    selectedId: String?,
    onPick: (String?) -> Unit,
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = dimens.screenPadding)
                .navigationBarsPadding(),
        ) {
            Text("Kategori", style = type.screenTitle, color = colors.textPrimary)
            Spacer(Modifier.height(dimens.gapM))
            CategoryPickerRow(
                nama = "Tanpa kategori",
                selected = selectedId == null,
                onClick = { onPick(null) },
            )
            categories.forEach { category ->
                CategoryPickerRow(
                    nama = category.nama,
                    selected = category.id == selectedId,
                    onClick = { onPick(category.id) },
                )
            }
            Spacer(Modifier.height(dimens.gapL))
        }
    }
}

@Composable
private fun CategoryPickerRow(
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
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val resolvedFocusRequester = focusRequester ?: remember { FocusRequester() }
    val rowInteractionSource = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = dimens.rowMinHeight)
            .clickable(
                interactionSource = rowInteractionSource,
                indication = null,
            ) { resolvedFocusRequester.requestFocus() }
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
            keyboardActions = KeyboardActions(
                onDone = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                },
            ),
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
                .focusRequester(resolvedFocusRequester)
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
                    Text("Tambahkan catatan", style = type.body, color = colors.textMuted)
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
    currencyCode: String = "IDR",
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val currency = CurrencyFormat.byCode(currencyCode)
    val hasDecimals = currency.decimals > 0
    val focusRequester = remember { FocusRequester() }
    val interactionSource = remember { MutableInteractionSource() }
    var autoFocused by rememberSaveable { mutableStateOf(false) }
    val empty = digits.isEmpty()

    LaunchedEffect(Unit) {
        if (!autoFocused && digits.isEmpty()) {
            autoFocused = true
            focusRequester.requestFocus()
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
            ) { focusRequester.requestFocus() },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                currency.symbol,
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
                visualTransformation = if (hasDecimals) VisualTransformation.None else RupiahGroupingTransformation,
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (hasDecimals) KeyboardType.Decimal else KeyboardType.Number,
                    imeAction = ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(onNext = { onNext() }),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (empty) {
                            Text(
                                text = "0",
                                style = type.catatMoney.copy(textAlign = TextAlign.Start),
                                color = colors.textMuted,
                            )
                        }
                        inner()
                    }
                },
                modifier = Modifier.focusRequester(focusRequester),
            )
        }
        Spacer(Modifier.height(dimens.cardPadding))
        Box(
            Modifier
                .width(144.dp)
                .height(4.dp)
                .background(colors.accentLime, CircleShape),
        )
    }
}
