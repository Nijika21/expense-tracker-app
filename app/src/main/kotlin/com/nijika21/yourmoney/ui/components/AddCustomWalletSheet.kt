package com.nijika21.yourmoney.ui.components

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nijika21.yourmoney.domain.model.WalletJenis
import com.nijika21.yourmoney.domain.model.WalletPreset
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
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val haptics = YourMoneyTheme.haptics
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val hasCatalogTab = availablePresets.isNotEmpty() && onActivatePreset != null
    var tabIndex by remember(hasCatalogTab) { mutableIntStateOf(if (hasCatalogTab) 0 else 1) }

    var presetQuery by remember { mutableStateOf("") }
    var nama by remember { mutableStateOf("") }
    var jenis by remember { mutableStateOf(WalletJenis.EWALLET) }
    var linkedApp by remember { mutableStateOf<LaunchableApp?>(null) }
    var pickingApp by remember { mutableStateOf(false) }
    var appQuery by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val sortedPresets = remember(availablePresets, detectedPresetIds, presetQuery) {
        val q = presetQuery.trim().lowercase()
        availablePresets
            .filter { preset -> q.isEmpty() || preset.nama.lowercase().contains(q) }
            .sortedWith(
                compareByDescending<WalletPreset> { it.id in detectedPresetIds }
                    .thenBy { it.urutan },
            )
    }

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

    fun submitCustom() {
        val err = onSubmit(nama.trim(), jenis, linkedApp?.packageName)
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
                    onValueChange = { appQuery = it },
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
                                    linkedApp = null
                                    pickingApp = false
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
                            if (linkedApp == null) {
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
                                    linkedApp = app
                                    if (nama.isBlank()) nama = app.label.take(24)
                                    pickingApp = false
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
                            if (linkedApp?.packageName == app.packageName) {
                                Spacer(Modifier.width(dimens.gapS))
                                YmIcon(YourMoneyIcons.Check, tint = colors.accentLime, size = 20.dp)
                            }
                        }
                    }
                }

                TonalButton(
                    text = "Kembali",
                    shape = shapes.controlCompact,
                    onClick = { pickingApp = false },
                )
                Spacer(Modifier.height(dimens.gapM))
            }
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
                    Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                        Text("NAMA DOMPET", style = type.sectionTitle, color = colors.textSecondary)
                        BasicTextField(
                            value = nama,
                            onValueChange = {
                                nama = it.take(24)
                                errorText = null
                            },
                            textStyle = type.rowTitle.copy(color = colors.textPrimary),
                            cursorBrush = SolidColor(colors.accentLime),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { if (nama.isNotBlank()) submitCustom() },
                            ),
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
                                    if (nama.isEmpty()) {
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

                    Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                        Text("JENIS", style = type.sectionTitle, color = colors.textSecondary)
                        SlidingTrack(
                            options = listOf("E-wallet", "Bank"),
                            selectedIndex = if (jenis == WalletJenis.BANK) 1 else 0,
                            onSelect = { idx ->
                                jenis = if (idx == 1) WalletJenis.BANK else WalletJenis.EWALLET
                                errorText = null
                            },
                            trackColor = colors.minitrack,
                            trackShape = shapes.minitrack,
                            pillShape = shapes.pillInner,
                        )
                    }

                    if (launchableApps.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                            Text("NOTIFIKASI APLIKASI", style = type.sectionTitle, color = colors.textSecondary)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = dimens.touchTarget)
                                    .background(colors.card, shapes.controlCompact)
                                    .border(dimens.hairline, colors.border, shapes.controlCompact)
                                    .rowPressable(shape = shapes.controlCompact) {
                                        appQuery = ""
                                        pickingApp = true
                                    }
                                    .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = linkedApp?.label ?: "Tidak ditautkan (Manual)",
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

                    Text(
                        text = if (linkedApp != null) {
                            "Notifikasi dari ${linkedApp?.label} akan masuk ke Perlu dicek agar polanya bisa diajarkan."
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
                        enabled = nama.isNotBlank(),
                        onClick = ::submitCustom,
                    )
                }

                Spacer(Modifier.height(dimens.gapM))
            }
        }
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
