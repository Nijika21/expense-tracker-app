package com.nijika21.yourmoney.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nijika21.yourmoney.domain.model.WalletJenis
import com.nijika21.yourmoney.domain.model.WalletPreset
import com.nijika21.yourmoney.domain.money.CurrencyFormat
import com.nijika21.yourmoney.platform.apps.LaunchableApp
import com.nijika21.yourmoney.ui.icons.YmIcon
import com.nijika21.yourmoney.ui.icons.YourMoneyIcons
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme

/** Unified bottom sheet for activating a catalog preset or adding a custom wallet (with optional app link). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddCustomWalletSheet(
    onSubmit: (nama: String, jenis: WalletJenis, linkedPackageName: String?) -> String?,
    onDismiss: () -> Unit,
    availablePresets: List<WalletPreset> = emptyList(),
    detectedPresetIds: Set<String> = emptySet(),
    launchableApps: List<LaunchableApp> = emptyList(),
    onActivatePreset: ((String) -> Unit)? = null,
    onSubmitFx: ((nama: String, jenis: WalletJenis, linkedPackageName: String?, currencyCode: String, exchangeRateToIdr: Long) -> String?)? = null,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val haptics = YourMoneyTheme.haptics
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val hasCatalogTab = availablePresets.isNotEmpty() && onActivatePreset != null
    var tabIndex by rememberSaveable(hasCatalogTab) { mutableIntStateOf(if (hasCatalogTab) 0 else 1) }

    var presetQuery by rememberSaveable { mutableStateOf("") }
    var nama by rememberSaveable { mutableStateOf("") }
    var jenisName by rememberSaveable { mutableStateOf(WalletJenis.EWALLET.name) }
    val jenis = WalletJenis.valueOf(jenisName)
    var currencyCode by rememberSaveable { mutableStateOf("IDR") }
    var rateInput by rememberSaveable { mutableStateOf("") }
    val isForeign = CurrencyFormat.isForeign(currencyCode)
    val parsedRate = rateInput.toLongOrNull()
    val rateValid = !isForeign || (parsedRate != null && parsedRate >= 1L)
    var linkedPackageName by rememberSaveable { mutableStateOf<String?>(null) }
    val linkedApp = remember(launchableApps, linkedPackageName) {
        launchableApps.firstOrNull { it.packageName == linkedPackageName }
    }
    var pickingApp by rememberSaveable { mutableStateOf(false) }
    var appQuery by rememberSaveable { mutableStateOf("") }
    var errorText by rememberSaveable { mutableStateOf<String?>(null) }

    val sortedPresets = remember(availablePresets, detectedPresetIds, presetQuery) {
        val q = presetQuery.trim().lowercase()
        availablePresets
            .filter { preset -> q.isEmpty() || preset.nama.lowercase().contains(q) }
            .sortedWith(
                compareByDescending<WalletPreset> { it.id in detectedPresetIds }
                    .thenBy { it.urutan },
            )
    }

    fun submitCustom() {
        if (!rateValid) return
        val err = if (onSubmitFx != null) {
            val rate = if (isForeign) parsedRate ?: return else 1L
            onSubmitFx(nama.trim(), jenis, linkedPackageName, currencyCode, rate)
        } else {
            onSubmit(nama.trim(), jenis, linkedPackageName)
        }
        if (err != null) {
            errorText = err
        } else {
            haptics.confirm()
            onDismiss()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        shape = shapes.sheet,
    ) {
        if (pickingApp) {
            AppLinkPickerContent(
                appQuery = appQuery,
                onAppQueryChange = { appQuery = it },
                launchableApps = launchableApps,
                selectedPackageName = linkedPackageName,
                onSelectApp = { app ->
                    linkedPackageName = app?.packageName
                    if (app != null && nama.isBlank()) nama = app.label.take(24)
                    pickingApp = false
                },
                onBack = { pickingApp = false },
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = dimens.screenPadding)
                    .imePadding()
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(dimens.gapM),
            ) {
                Text("Tambah dompet", style = type.screenTitle, color = colors.textPrimary)

                if (hasCatalogTab) {
                    SlidingTrack(
                        options = listOf("Katalog", "Dompet lain"),
                        selectedIndex = tabIndex,
                        onSelect = {
                            tabIndex = it
                            errorText = null
                        },
                        trackColor = colors.minitrack,
                        trackShape = shapes.minitrack,
                        pillShape = shapes.pillInner,
                    )
                }

                if (hasCatalogTab && tabIndex == 0) {
                    SearchInputBox(
                        value = presetQuery,
                        onValueChange = { presetQuery = it },
                        placeholder = "Cari bank atau e-wallet",
                    )

                    if (sortedPresets.isEmpty()) {
                        Text(
                            text = "Tidak ditemukan di katalog. Tambah lewat tab Dompet lain.",
                            style = type.caption,
                            color = colors.textSecondary,
                        )
                    } else {
                        CardGroup(bordered = false) {
                            sortedPresets.forEachIndexed { idx, preset ->
                                if (idx > 0) RowDivider()
                                val detected = preset.id in detectedPresetIds
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = dimens.rowMinHeight)
                                        .rowPressable(shape = cardRowShape(idx, sortedPresets.lastIndex)) {
                                            haptics.confirm()
                                            onActivatePreset(preset.id)
                                            onDismiss()
                                        }
                                        .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
                                    ) {
                                        Text(
                                            text = preset.nama,
                                            style = type.rowTitle,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = if (detected) "Terpasang · Otomatis" else "Otomatis",
                                            style = type.rowMeta,
                                            color = if (detected) colors.masuk else colors.textMuted,
                                        )
                                    }
                                    Spacer(Modifier.width(dimens.gapM))
                                    YmIcon(YourMoneyIcons.Plus, tint = colors.accentLime, size = 20.dp)
                                }
                            }
                        }
                    }
                } else {
                    WalletNameInputField(
                        value = nama,
                        onValueChange = {
                            nama = it
                            errorText = null
                        },
                        onDone = { if (nama.isNotBlank() && rateValid) submitCustom() },
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                        Text("JENIS", style = type.sectionTitle, color = colors.textSecondary)
                        SlidingTrack(
                            options = listOf("E-wallet", "Bank"),
                            selectedIndex = if (jenis == WalletJenis.BANK) 1 else 0,
                            onSelect = { idx ->
                                jenisName = (if (idx == 1) WalletJenis.BANK else WalletJenis.EWALLET).name
                                errorText = null
                            },
                            trackColor = colors.minitrack,
                            trackShape = shapes.minitrack,
                            pillShape = shapes.pillInner,
                        )
                    }

                    if (onSubmitFx != null) {
                        WalletCurrencySection(
                            selectedCode = currencyCode,
                            rateInput = rateInput,
                            onSelectCurrency = { code ->
                                val previous = currencyCode
                                currencyCode = code
                                rateInput = if (CurrencyFormat.isForeign(code)) {
                                    if (rateInput.isBlank() || previous != code) {
                                        CurrencyFormat.defaultRateFor(code).toString()
                                    } else {
                                        rateInput
                                    }
                                } else {
                                    ""
                                }
                                errorText = null
                            },
                            onRateChange = {
                                rateInput = it
                                errorText = null
                            },
                            onDone = { if (nama.isNotBlank() && rateValid) submitCustom() },
                        )
                    }

                    if (launchableApps.isNotEmpty()) {
                        AppLinkPickerRow(
                            label = linkedApp?.label ?: linkedPackageName,
                            onClick = {
                                appQuery = ""
                                pickingApp = true
                            },
                        )
                    }

                    Text(
                        text = if (linkedPackageName != null) {
                            "Notifikasi dari ${linkedApp?.label ?: linkedPackageName} akan masuk ke Perlu dicek agar polanya bisa diajarkan."
                        } else {
                            "Transaksi di dompet ini dicatat manual."
                        },
                        style = type.caption,
                        color = colors.textSecondary,
                    )

                    errorText?.let { err ->
                        Text(err, style = type.caption, color = colors.danger)
                    }

                    PrimaryButton(
                        text = "Tambah",
                        shape = shapes.controlCompact,
                        enabled = nama.isNotBlank() && rateValid,
                        onClick = ::submitCustom,
                    )
                }

                Spacer(Modifier.height(dimens.gapM))
            }
        }
    }
}

/** Bottom sheet for editing a custom wallet's name, type, optional app link, or deleting it when unused. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditCustomWalletSheet(
    initialId: String,
    initialNama: String,
    initialJenis: WalletJenis,
    initialLinkedPackageName: String?,
    canHardDelete: Boolean,
    launchableApps: List<LaunchableApp>,
    onSave: (id: String, nama: String, jenis: WalletJenis, linkedPackageName: String?) -> String?,
    onDeletePermanently: (id: String) -> Unit,
    onDismiss: () -> Unit,
    initialCurrencyCode: String = "IDR",
    initialExchangeRateToIdr: Long = 1L,
    onSaveFx: ((id: String, nama: String, jenis: WalletJenis, linkedPackageName: String?, currencyCode: String, exchangeRateToIdr: Long) -> String?)? = null,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val haptics = YourMoneyTheme.haptics
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val normalizedInitialCurrency = CurrencyFormat.byCode(initialCurrencyCode).code
    var nama by rememberSaveable(initialId) { mutableStateOf(initialNama) }
    var jenisName by rememberSaveable(initialId) { mutableStateOf(initialJenis.name) }
    val jenis = WalletJenis.valueOf(jenisName)
    var currencyCode by rememberSaveable(initialId) { mutableStateOf(normalizedInitialCurrency) }
    var rateInput by rememberSaveable(initialId) {
        mutableStateOf(
            if (CurrencyFormat.isForeign(normalizedInitialCurrency)) {
                initialExchangeRateToIdr.coerceAtLeast(1L).toString()
            } else {
                ""
            },
        )
    }
    val isForeign = CurrencyFormat.isForeign(currencyCode)
    val parsedRate = rateInput.toLongOrNull()
    val rateValid = !isForeign || (parsedRate != null && parsedRate >= 1L)
    var linkedPackageName by rememberSaveable(initialId) { mutableStateOf(initialLinkedPackageName) }
    val linkedApp = remember(launchableApps, linkedPackageName) {
        launchableApps.firstOrNull { it.packageName == linkedPackageName }
    }
    var pickingApp by rememberSaveable(initialId) { mutableStateOf(false) }
    var appQuery by rememberSaveable(initialId) { mutableStateOf("") }
    var errorText by rememberSaveable(initialId) { mutableStateOf<String?>(null) }
    var confirmDelete by rememberSaveable(initialId) { mutableStateOf(false) }

    val hasChanges = nama.trim() != initialNama ||
        jenis != initialJenis ||
        linkedPackageName != initialLinkedPackageName ||
        currencyCode != normalizedInitialCurrency ||
        (isForeign && parsedRate != initialExchangeRateToIdr)

    fun submitSave() {
        if (!rateValid) return
        val err = if (onSaveFx != null) {
            val rate = if (isForeign) parsedRate ?: return else 1L
            onSaveFx(initialId, nama.trim(), jenis, linkedPackageName, currencyCode, rate)
        } else {
            onSave(initialId, nama.trim(), jenis, linkedPackageName)
        }
        if (err != null) {
            errorText = err
        } else {
            haptics.confirm()
            onDismiss()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        shape = shapes.sheet,
    ) {
        if (pickingApp) {
            AppLinkPickerContent(
                appQuery = appQuery,
                onAppQueryChange = { appQuery = it },
                launchableApps = launchableApps,
                selectedPackageName = linkedPackageName,
                onSelectApp = { app ->
                    linkedPackageName = app?.packageName
                    if (app != null && nama.isBlank()) nama = app.label.take(24)
                    errorText = null
                    pickingApp = false
                },
                onBack = { pickingApp = false },
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = dimens.screenPadding)
                    .imePadding()
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(dimens.gapM),
            ) {
                Text("Edit dompet", style = type.screenTitle, color = colors.textPrimary)

                WalletNameInputField(
                    value = nama,
                    onValueChange = {
                        nama = it
                        errorText = null
                    },
                    onDone = { if (nama.isNotBlank() && hasChanges && rateValid) submitSave() },
                )

                Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                    Text("JENIS", style = type.sectionTitle, color = colors.textSecondary)
                    SlidingTrack(
                        options = listOf("E-wallet", "Bank"),
                        selectedIndex = if (jenis == WalletJenis.BANK) 1 else 0,
                        onSelect = { idx ->
                            jenisName = (if (idx == 1) WalletJenis.BANK else WalletJenis.EWALLET).name
                            errorText = null
                        },
                        trackColor = colors.minitrack,
                        trackShape = shapes.minitrack,
                        pillShape = shapes.pillInner,
                    )
                }

                if (onSaveFx != null || CurrencyFormat.isForeign(initialCurrencyCode)) {
                    WalletCurrencySection(
                        selectedCode = currencyCode,
                        rateInput = rateInput,
                        onSelectCurrency = { code ->
                            val previous = currencyCode
                            currencyCode = code
                            rateInput = if (CurrencyFormat.isForeign(code)) {
                                if (code == normalizedInitialCurrency) {
                                    initialExchangeRateToIdr.coerceAtLeast(1L).toString()
                                } else if (rateInput.isBlank() || previous != code) {
                                    CurrencyFormat.defaultRateFor(code).toString()
                                } else {
                                    rateInput
                                }
                            } else {
                                ""
                            }
                            errorText = null
                        },
                        onRateChange = {
                            rateInput = it
                            errorText = null
                        },
                        onDone = { if (nama.isNotBlank() && hasChanges && rateValid) submitSave() },
                    )
                }

                if (launchableApps.isNotEmpty() || linkedPackageName != null) {
                    AppLinkPickerRow(
                        label = linkedApp?.label ?: linkedPackageName,
                        onClick = {
                            appQuery = ""
                            pickingApp = true
                        },
                    )
                }

                Text(
                    text = if (linkedPackageName != null) {
                        "Notifikasi dari ${linkedApp?.label ?: linkedPackageName} akan masuk ke Perlu dicek agar polanya bisa diajarkan."
                    } else {
                        "Transaksi di dompet ini dicatat manual."
                    },
                    style = type.caption,
                    color = colors.textSecondary,
                )

                errorText?.let { err ->
                    Text(err, style = type.caption, color = colors.danger)
                }

                PrimaryButton(
                    text = "Simpan",
                    shape = shapes.controlCompact,
                    enabled = nama.isNotBlank() && hasChanges && rateValid,
                    onClick = ::submitSave,
                )

                if (canHardDelete) {
                    DangerButton(
                        text = "Hapus permanen",
                        shape = shapes.controlCompact,
                        onClick = { confirmDelete = true },
                    )
                } else {
                    Text(
                        text = "Dompet sudah memiliki riwayat transaksi. Nonaktifkan saja jika tidak dipakai.",
                        style = type.caption,
                        color = colors.textMuted,
                    )
                }

                Spacer(Modifier.height(dimens.gapM))
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = colors.surface,
            shape = shapes.dialog,
            title = {
                Text("Hapus dompet?", style = type.screenTitle, color = colors.textPrimary)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(dimens.gapM)) {
                    Text(
                        text = "Dompet \"$initialNama\" beserta aturan notifikasinya akan dihapus permanen.",
                        style = type.body,
                        color = colors.textSecondary,
                    )
                    DangerButton(
                        text = "Ya, hapus",
                        shape = shapes.controlCompact,
                        onClick = {
                            haptics.reject()
                            confirmDelete = false
                            onDeletePermanently(initialId)
                            onDismiss()
                        },
                    )
                    TonalButton(
                        text = "Batal",
                        shape = shapes.controlCompact,
                        onClick = { confirmDelete = false },
                    )
                }
            },
            confirmButton = {},
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WalletCurrencySection(
    selectedCode: String,
    rateInput: String,
    onSelectCurrency: (String) -> Unit,
    onRateChange: (String) -> Unit,
    onDone: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val isForeign = CurrencyFormat.isForeign(selectedCode)
    val parsedRate = rateInput.toLongOrNull()

    Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
        Text("MATA UANG", style = type.sectionTitle, color = colors.textSecondary)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(dimens.gapS),
            verticalArrangement = Arrangement.spacedBy(dimens.gapS),
        ) {
            CurrencyFormat.supported.forEach { currency ->
                val selected = currency.code == selectedCode
                Box(
                    modifier = Modifier
                        .heightIn(min = dimens.touchTarget)
                        .pressable(
                            shape = shapes.chip,
                            fill = if (selected) colors.accentTonalFace else colors.card,
                            border = if (selected) colors.accentTonalLedge else colors.border,
                            onClick = { onSelectCurrency(currency.code) },
                        )
                        .padding(horizontal = dimens.cardPadding, vertical = dimens.gapS),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = currency.code,
                        style = type.pillLabel,
                        color = if (selected) colors.accentLime else colors.textSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
        if (isForeign) {
            Spacer(Modifier.height(dimens.gapXs))
            Text("KURS KE RUPIAH", style = type.sectionTitle, color = colors.textSecondary)
            BasicTextField(
                value = rateInput,
                onValueChange = { raw ->
                    val digits = raw.filter(Char::isDigit).take(10)
                    onRateChange(if (digits.length > 1) digits.trimStart('0').ifEmpty { "0" } else digits)
                },
                textStyle = type.bodyMoney.copy(color = colors.textPrimary),
                cursorBrush = SolidColor(colors.accentLime),
                singleLine = true,
                visualTransformation = RupiahGroupingTransformation,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { onDone() }),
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
                            text = "1 $selectedCode = Rp",
                            style = type.bodyMoney,
                            color = colors.textMuted,
                        )
                        Spacer(Modifier.width(dimens.gapS))
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (rateInput.isEmpty()) {
                                Text(
                                    text = CurrencyFormat.defaultRateFor(selectedCode).toString(),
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
            if (rateInput.isNotEmpty() && (parsedRate == null || parsedRate < 1L)) {
                Text("Kurs minimal Rp1.", style = type.caption, color = colors.danger)
            }
        }
    }
}

@Composable
private fun WalletNameInputField(
    value: String,
    onValueChange: (String) -> Unit,
    onDone: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes

    Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
        Text("NAMA DOMPET", style = type.sectionTitle, color = colors.textSecondary)
        BasicTextField(
            value = value,
            onValueChange = { onValueChange(it.take(24)) },
            textStyle = type.rowTitle.copy(color = colors.textPrimary),
            cursorBrush = SolidColor(colors.accentLime),
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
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
                    if (value.isEmpty()) {
                        Text(
                            "Contoh: Tabungan, Rekening Kantor",
                            style = type.body,
                            color = colors.textMuted,
                        )
                    }
                    inner()
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun AppLinkPickerRow(
    label: String?,
    onClick: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes

    Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
        Text("NOTIFIKASI APLIKASI", style = type.sectionTitle, color = colors.textSecondary)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = dimens.touchTarget)
                .pressable(
                    shape = shapes.controlCompact,
                    fill = colors.card,
                    border = colors.border,
                    scaleDown = 1f,
                    washAlpha = 0.06f,
                    onClick = onClick,
                )
                .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label ?: "Tidak ditautkan (Manual)",
                style = type.rowTitle,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(dimens.gapS))
            YmIcon(YourMoneyIcons.ChevronRight, tint = colors.textMuted, size = 16.dp)
        }
    }
}

@Composable
private fun AppLinkPickerContent(
    appQuery: String,
    onAppQueryChange: (String) -> Unit,
    launchableApps: List<LaunchableApp>,
    selectedPackageName: String?,
    onSelectApp: (LaunchableApp?) -> Unit,
    onBack: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes

    val duplicateAppLabels = remember(launchableApps) {
        launchableApps.groupingBy { it.label.lowercase() }.eachCount().filterValues { it > 1 }.keys
    }

    val filteredApps = remember(launchableApps, appQuery) {
        val q = appQuery.trim().lowercase()
        if (q.isEmpty()) {
            launchableApps
        } else {
            launchableApps.filter {
                it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimens.screenPadding)
            .imePadding()
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(dimens.gapM),
    ) {
        Text("Pilih aplikasi notifikasi", style = type.screenTitle, color = colors.textPrimary)

        SearchInputBox(
            value = appQuery,
            onValueChange = onAppQueryChange,
            placeholder = "Cari aplikasi terpasang",
        )

        val lastIdx = filteredApps.size
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
                .background(colors.card, shapes.card),
        ) {
            item(key = "none") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = dimens.rowMinHeight)
                        .rowPressable(shape = cardRowShape(0, lastIdx)) {
                            onSelectApp(null)
                        }
                        .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
                    ) {
                        Text("Tidak ditautkan", style = type.rowTitle, color = colors.textPrimary)
                        Text("Catat manual tanpa notifikasi", style = type.caption, color = colors.textMuted)
                    }
                    if (selectedPackageName == null) {
                        YmIcon(YourMoneyIcons.Check, tint = colors.accentLime, size = 20.dp)
                    }
                }
            }

            itemsIndexed(filteredApps, key = { _, app -> app.packageName }) { idx, app ->
                RowDivider()
                val showDisambiguator = app.label.lowercase() in duplicateAppLabels
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = dimens.rowMinHeight)
                        .rowPressable(shape = cardRowShape(idx + 1, lastIdx)) {
                            onSelectApp(app)
                        }
                        .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
                    ) {
                        Text(
                            text = app.label,
                            style = type.rowTitle,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (showDisambiguator) {
                            Text(
                                text = app.packageName,
                                style = type.caption,
                                color = colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (selectedPackageName == app.packageName) {
                        Spacer(Modifier.width(dimens.gapS))
                        YmIcon(YourMoneyIcons.Check, tint = colors.accentLime, size = 20.dp)
                    }
                }
            }
        }

        TonalButton(
            text = "Kembali",
            shape = shapes.controlCompact,
            onClick = onBack,
        )
        Spacer(Modifier.height(dimens.gapM))
    }
}

/** Shared search field used across wallet catalog and app pickers. */
@Composable
fun SearchInputBox(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes

    BasicTextField(
        value = value,
        onValueChange = { onValueChange(it.take(40)) },
        textStyle = type.rowTitle.copy(color = colors.textPrimary),
        cursorBrush = SolidColor(colors.accentLime),
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        decorationBox = { inner ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = dimens.touchTarget)
                    .background(colors.card, shapes.controlCompact)
                    .border(dimens.hairline, colors.border, shapes.controlCompact)
                    .padding(start = dimens.cardPadding, end = dimens.gapXs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = dimens.gapM),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty()) {
                        Text(placeholder, style = type.body, color = colors.textMuted)
                    }
                    inner()
                }
                if (value.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(dimens.touchTarget)
                            .semantics { contentDescription = "Hapus pencarian" }
                            .pressable(shape = shapes.controlCompact) { onValueChange("") },
                        contentAlignment = Alignment.Center,
                    ) {
                        YmIcon(YourMoneyIcons.Close, tint = colors.textMuted, size = 16.dp)
                    }
                }
            }
        },
        modifier = modifier.fillMaxWidth(),
    )
}
