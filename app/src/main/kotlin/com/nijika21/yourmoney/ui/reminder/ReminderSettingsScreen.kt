package com.nijika21.yourmoney.ui.reminder

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nijika21.yourmoney.platform.notification.ReminderNotifier
import com.nijika21.yourmoney.ui.cashentry.SimpleWheel
import com.nijika21.yourmoney.ui.components.CardGroup
import com.nijika21.yourmoney.ui.components.CollapsingLargeTitle
import com.nijika21.yourmoney.ui.components.CollapsingScreenScaffold
import com.nijika21.yourmoney.ui.components.PrimaryButton
import com.nijika21.yourmoney.ui.components.RowDivider
import com.nijika21.yourmoney.ui.components.SectionHeader
import com.nijika21.yourmoney.ui.components.cardRowShape
import com.nijika21.yourmoney.ui.components.pressable
import com.nijika21.yourmoney.ui.components.rememberCollapseSource
import com.nijika21.yourmoney.ui.components.rowPressable
import com.nijika21.yourmoney.ui.icons.YmIcon
import com.nijika21.yourmoney.ui.icons.YourMoneyIcons
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme

/**
 * Screen 14 — Pengaturan Pengingat.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun PengaturanPengingatScreen(
    state: ReminderSettingsUiState,
    onSetTime: (Int, Int) -> Unit,
    onSetVibrateMax: (Int) -> Unit,
    onSetRepeatInterval: (Int) -> Unit,
    onSetSnoozePreset: (Int, Int) -> Unit,
    onToggleBlacklist: (String) -> Unit,
    onTestReminder: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onOpenUsageAccessSettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onKembali: () -> Unit,
    modifier: Modifier = Modifier,
    onSetEnabled: (Boolean) -> Unit = {},
    onRefreshPermissions: () -> Unit = {},
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val haptics = YourMoneyTheme.haptics
    val settings = state.settings

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        onRefreshPermissions()
    }

    var pickTime by remember { mutableStateOf(false) }
    var pickVibrate by remember { mutableStateOf(false) }
    var pickRepeat by remember { mutableStateOf(false) }
    var editSnoozeIndex by remember { mutableStateOf<Int?>(null) }
    var pickBlacklistApp by remember { mutableStateOf(false) }

    val scrollState = rememberScrollState()
    val collapseSource = rememberCollapseSource(scrollState)

    val missingPermissions = buildList {
        if (!state.notificationsGranted) add("Izin notifikasi" to onOpenNotificationSettings)
        if (!state.exactAlarmGranted) add("Alarm tepat waktu" to onOpenExactAlarmSettings)
        if (!state.usageAccessGranted) add("Akses penggunaan" to onOpenUsageAccessSettings)
    }

    CollapsingScreenScaffold(
        collapseSource = collapseSource,
        title = "Pengingat tunai",
        onBack = onKembali,
        modifier = modifier,
    ) { topInset ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(scrollState)
                .padding(horizontal = dimens.screenPadding),
        ) {
            Spacer(Modifier.height(topInset))
            CollapsingLargeTitle("Pengingat tunai", collapseSource)
            Spacer(Modifier.height(dimens.gapL))

            CardGroup(bordered = false) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = dimens.rowMinHeight)
                        .rowPressable(shape = shapes.card) {
                            haptics.tabTick()
                            onSetEnabled(!settings.enabled)
                        }
                        .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
                    ) {
                        Text(
                            text = "Pengingat harian",
                            style = type.rowTitle,
                            color = colors.textPrimary,
                        )
                        Text(
                            text = "Ingatkan catat pengeluaran tunai setiap hari",
                            style = type.caption,
                            color = colors.textSecondary,
                        )
                    }
                    Spacer(Modifier.width(dimens.gapM))
                    Switch(
                        checked = settings.enabled,
                        onCheckedChange = null,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.accentLimeInk,
                            checkedTrackColor = colors.accentLime,
                            uncheckedThumbColor = colors.textSecondary,
                            uncheckedTrackColor = colors.surface,
                            uncheckedBorderColor = colors.borderStrong,
                        ),
                    )
                }
            }

            AnimatedVisibility(visible = !settings.enabled) {
                Column {
                    Spacer(Modifier.height(dimens.gapM))
                    Text(
                        text = "Pengingat harian dimatikan. Cocok jika kamu hanya memakai dompet non-tunai.",
                        style = type.caption,
                        color = colors.textMuted,
                    )
                }
            }

            AnimatedVisibility(visible = settings.enabled) {
                Column {
                    Spacer(Modifier.height(dimens.gapL))

                    CardGroup(bordered = false) {
                        SettingRow(
                            title = "Jam pengingat",
                            value = settings.formattedTime,
                            valueAccent = true,
                            shape = shapes.cardTop,
                            onClick = { pickTime = true },
                        )
                        RowDivider()
                        SettingRow(
                            title = "Maksimal getar",
                            value = "${settings.vibrateMaxMinutes} menit",
                            shape = RectangleShape,
                            onClick = { pickVibrate = true },
                        )
                        RowDivider()
                        SettingRow(
                            title = "Ulangi setiap",
                            value = "${settings.repeatIntervalMinutes} menit",
                            shape = shapes.cardBottom,
                            onClick = { pickRepeat = true },
                        )
                    }

                    Spacer(Modifier.height(dimens.gapL))

                    Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                        SectionHeader("Pilihan tunda")
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(dimens.gapS),
                            verticalArrangement = Arrangement.spacedBy(dimens.gapS),
                        ) {
                            settings.snoozePresetsMinutes.forEachIndexed { idx, minutes ->
                                Text(
                                    ReminderNotifier.formatSnoozeShort(minutes),
                                    style = type.label.copy(fontWeight = FontWeight.W600),
                                    color = colors.textPrimary,
                                    modifier = Modifier
                                        .pressable(
                                            shape = shapes.chip,
                                            fill = colors.card,
                                            border = colors.borderStrong,
                                            onClick = { editSnoozeIndex = idx },
                                        )
                                        .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                                )
                            }
                        }
                        Text(
                            text = "2 pilihan pertama muncul sebagai tombol di notifikasi (batas Android). Ketiganya tersedia di aplikasi.",
                            style = type.caption,
                            color = colors.textMuted,
                        )
                    }

                    Spacer(Modifier.height(dimens.gapL))

                    Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                        SectionHeader("Jeda getar saat aplikasi aktif")
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(dimens.gapS),
                            verticalArrangement = Arrangement.spacedBy(dimens.gapS),
                        ) {
                            state.blacklistItems.forEach { item ->
                                Row(
                                    modifier = Modifier
                                        .pressable(
                                            shape = shapes.chip,
                                            fill = colors.pillOtomatisBg,
                                            onClick = {
                                                haptics.tabTick()
                                                onToggleBlacklist(item.packageName)
                                            },
                                        )
                                        .padding(horizontal = dimens.gapM, vertical = dimens.gapS),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(dimens.gapXs),
                                ) {
                                    Text(
                                        item.label,
                                        style = type.caption.copy(fontWeight = FontWeight.W600),
                                        color = colors.pillOtomatisTeks,
                                    )
                                    YmIcon(
                                        icon = YourMoneyIcons.Close,
                                        tint = colors.pillOtomatisTeks,
                                        size = 16.dp,
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .pressable(
                                        shape = shapes.chip,
                                        fill = colors.accentTonalFace,
                                        border = colors.accentTonalLedge,
                                        onClick = { pickBlacklistApp = true },
                                    )
                                    .padding(horizontal = dimens.gapM, vertical = dimens.gapS),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(dimens.gapXs),
                            ) {
                                YmIcon(
                                    icon = YourMoneyIcons.Plus,
                                    tint = colors.accentLime,
                                    size = 16.dp,
                                )
                                Text(
                                    "Tambah",
                                    style = type.caption.copy(fontWeight = FontWeight.W600),
                                    color = colors.accentLime,
                                )
                            }
                        }
                    }

                    if (missingPermissions.isNotEmpty()) {
                        Spacer(Modifier.height(dimens.gapL))
                        Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                            SectionHeader("Izin")
                            CardGroup(bordered = false) {
                                val last = missingPermissions.lastIndex
                                missingPermissions.forEachIndexed { idx, (label, action) ->
                                    if (idx > 0) RowDivider()
                                    val rowShape = cardRowShape(idx, last)
                                    SettingRow(
                                        title = label,
                                        value = "Aktifkan",
                                        valueAccent = true,
                                        showAlertDot = true,
                                        shape = rowShape,
                                        onClick = action,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(dimens.gapL))

                    PrimaryButton(
                        text = "Tes pengingat",
                        onClick = {
                            haptics.confirm()
                            onTestReminder()
                        },
                    )
                }
            }

            Spacer(Modifier.height(dimens.gapXl))
        }
    }

    if (pickTime) {
        TimePickerSheet(
            initialHour = settings.hour,
            initialMinute = settings.minute,
            onConfirm = { h, m ->
                haptics.confirm()
                onSetTime(h, m)
                pickTime = false
            },
            onDismiss = { pickTime = false },
        )
    }

    if (pickVibrate) {
        OptionPickerSheet(
            title = "Maksimal getar",
            options = listOf(1, 2, 3, 5).map { it to "$it menit" },
            selected = settings.vibrateMaxMinutes,
            onPick = {
                haptics.tabTick()
                onSetVibrateMax(it)
                pickVibrate = false
            },
            onDismiss = { pickVibrate = false },
        )
    }

    if (pickRepeat) {
        OptionPickerSheet(
            title = "Ulangi setiap",
            options = listOf(5, 10, 15, 30).map { it to "$it menit" },
            selected = settings.repeatIntervalMinutes,
            onPick = {
                haptics.tabTick()
                onSetRepeatInterval(it)
                pickRepeat = false
            },
            onDismiss = { pickRepeat = false },
        )
    }

    editSnoozeIndex?.let { idx ->
        val currentValue = settings.snoozePresetsMinutes.getOrNull(idx) ?: 30
        val usedByOthers = settings.snoozePresetsMinutes.filterIndexed { i, _ -> i != idx }.toSet()
        val availableOptions = listOf(15, 30, 45, 60, 90, 120, 180)
            .filter { it == currentValue || it !in usedByOthers }
            .map { it to ReminderNotifier.formatSnoozeShort(it) }
        OptionPickerSheet(
            title = "Durasi tunda",
            options = availableOptions,
            selected = currentValue,
            onPick = {
                haptics.tabTick()
                onSetSnoozePreset(idx, it)
                editSnoozeIndex = null
            },
            onDismiss = { editSnoozeIndex = null },
        )
    }

    if (pickBlacklistApp) {
        BlacklistPickerSheet(
            apps = state.installedApps,
            onToggle = { pkg ->
                haptics.tabTick()
                onToggleBlacklist(pkg)
            },
            onDismiss = { pickBlacklistApp = false },
        )
    }
}

@Composable
private fun SettingRow(
    title: String,
    value: String,
    shape: Shape,
    valueAccent: Boolean = false,
    showAlertDot: Boolean = false,
    onClick: () -> Unit,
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
        Text(
            title,
            style = type.rowTitle,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
        if (showAlertDot) {
            Box(
                modifier = Modifier
                    .size(dimens.dotSize)
                    .background(colors.danger, CircleShape),
            )
            Spacer(Modifier.width(dimens.gapS))
        }
        Text(
            value,
            style = type.label.copy(fontWeight = FontWeight.W700),
            color = if (valueAccent) colors.accentLime else colors.textSecondary,
        )
        Spacer(Modifier.width(dimens.gapS))
        YmIcon(
            icon = YourMoneyIcons.ChevronRight,
            tint = colors.textMuted,
            size = 16.dp,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickerSheet(
    initialHour: Int,
    initialMinute: Int,
    onConfirm: (Int, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    var hour by remember { mutableIntStateOf(initialHour.coerceIn(0, 23)) }
    var minute by remember { mutableIntStateOf(initialMinute.coerceIn(0, 59)) }

    val hours = remember { (0..23).map { "%02d".format(it) } }
    val minutes = remember { (0..59).map { "%02d".format(it) } }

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
            Text("Jam pengingat", style = type.screenTitle, color = colors.textPrimary)
            Spacer(Modifier.height(dimens.gapL))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(dimens.gapM),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SimpleWheel(
                    values = hours,
                    initial = hour,
                    onSelect = { hour = it },
                    modifier = Modifier.weight(1f),
                )
                Text(
                    ":",
                    style = type.screenTitle,
                    color = colors.textSecondary,
                )
                SimpleWheel(
                    values = minutes,
                    initial = minute,
                    onSelect = { minute = it },
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(dimens.gapL))

            PrimaryButton(
                text = "Simpan",
                onClick = { onConfirm(hour, minute) },
                shape = shapes.controlCompact,
            )

            Spacer(Modifier.height(dimens.gapL))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OptionPickerSheet(
    title: String,
    options: List<Pair<Int, String>>,
    selected: Int,
    onPick: (Int) -> Unit,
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
            Text(title, style = YourMoneyTheme.typography.screenTitle, color = colors.textPrimary)
            Spacer(Modifier.height(dimens.gapM))
            options.forEach { (value, label) ->
                val active = value == selected
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = dimens.touchTarget)
                        .rowPressable(shape = shapes.controlCompact) { onPick(value) }
                        .padding(horizontal = dimens.gapM, vertical = dimens.gapM),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        label,
                        style = YourMoneyTheme.typography.rowTitle,
                        color = if (active) colors.accentLime else colors.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    if (active) {
                        YmIcon(
                            icon = YourMoneyIcons.Check,
                            tint = colors.accentLime,
                            size = 16.dp,
                        )
                    }
                }
            }
            Spacer(Modifier.height(dimens.gapL))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BlacklistPickerSheet(
    apps: List<BlacklistAppItem>,
    onToggle: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    var query by remember { mutableStateOf("") }
    val filtered = remember(apps, query) {
        val q = query.trim()
        if (q.isEmpty()) apps
        else apps.filter {
            it.label.contains(q, ignoreCase = true) || it.packageName.contains(q, ignoreCase = true)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = shapes.sheet,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = dimens.screenPadding)
                .navigationBarsPadding(),
        ) {
            Text(
                "Pilih aplikasi",
                style = type.screenTitle,
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(dimens.gapM))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = dimens.touchTarget)
                    .background(colors.card, shapes.controlCompact)
                    .padding(start = dimens.cardPadding, end = dimens.gapXs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = type.body.copy(color = colors.textPrimary),
                    cursorBrush = SolidColor(colors.accentLime),
                    decorationBox = { inner ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = dimens.gapM),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (query.isEmpty()) {
                                Text("Cari aplikasi", style = type.body, color = colors.textMuted)
                            }
                            inner()
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                if (query.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(dimens.touchTarget)
                            .semantics { contentDescription = "Hapus pencarian" }
                            .pressable(shape = shapes.chip) { query = "" },
                        contentAlignment = Alignment.Center,
                    ) {
                        YmIcon(YourMoneyIcons.Close, tint = colors.textSecondary, size = 16.dp)
                    }
                } else {
                    Spacer(Modifier.width(dimens.gapM))
                }
            }
            Spacer(Modifier.height(dimens.gapM))
            if (filtered.isEmpty()) {
                Text(
                    "Tidak ada aplikasi yang cocok.",
                    style = type.body,
                    color = colors.textMuted,
                    modifier = Modifier.padding(vertical = dimens.gapL),
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    items(filtered, key = { it.packageName }) { app ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = dimens.rowMinHeight)
                                .rowPressable(shape = shapes.controlCompact) {
                                    onToggle(app.packageName)
                                }
                                .padding(horizontal = dimens.gapM, vertical = dimens.gapM),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    app.label,
                                    style = type.rowTitle,
                                    color = if (app.selected) colors.accentLime else colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    app.packageName,
                                    style = type.caption,
                                    color = colors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (app.selected) {
                                YmIcon(
                                    icon = YourMoneyIcons.Check,
                                    tint = colors.accentLime,
                                    size = 16.dp,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(dimens.gapM))
            PrimaryButton(
                text = "Selesai",
                shape = shapes.controlCompact,
                onClick = onDismiss,
            )
            Spacer(Modifier.height(dimens.gapL))
        }
    }
}
