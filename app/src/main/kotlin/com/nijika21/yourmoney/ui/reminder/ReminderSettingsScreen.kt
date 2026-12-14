package com.nijika21.yourmoney.ui.reminder

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nijika21.yourmoney.platform.notification.ReminderNotifier
import com.nijika21.yourmoney.ui.components.CardGroup
import com.nijika21.yourmoney.ui.components.PrimaryButton
import com.nijika21.yourmoney.ui.components.RowDivider
import com.nijika21.yourmoney.ui.components.SecondaryButton
import com.nijika21.yourmoney.ui.components.SectionHeader
import com.nijika21.yourmoney.ui.components.TextAction
import com.nijika21.yourmoney.ui.components.pressable
import com.nijika21.yourmoney.ui.components.rowPressable
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme

/**
 * Screen 14 — Pengaturan Pengingat (`docs/design-handoff/14-pengaturan-pengingat.html`).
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
    onOpenAntrean: () -> Unit,
    onTestReminder: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onOpenUsageAccessSettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onKembali: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val settings = state.settings

    var pickTime by remember { mutableStateOf(false) }
    var pickVibrate by remember { mutableStateOf(false) }
    var pickRepeat by remember { mutableStateOf(false) }
    var editSnoozeIndex by remember { mutableStateOf<Int?>(null) }
    var pickBlacklistApp by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = dimens.screenPadding, vertical = dimens.gapS),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextAction("\u2190", onClick = onKembali)
            Text(
                "Pengingat tunai",
                style = type.screenTitle,
                color = colors.textPrimary,
                modifier = Modifier.padding(start = dimens.gapXs),
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = dimens.screenPadding),
            verticalArrangement = Arrangement.spacedBy(dimens.gapM),
        ) {
            CardGroup {
                SettingRow(
                    title = "Ditagih setiap hari jam",
                    subtitle = "Tidak bisa dimatikan, hanya diubah jamnya",
                    value = settings.formattedTime,
                    valueAccent = true,
                    onClick = { pickTime = true },
                )
                RowDivider()
                SettingRow(
                    title = "Lama getar",
                    subtitle = "sampai dijawab, maksimal",
                    value = "${settings.vibrateMaxMinutes} menit",
                    onClick = { pickVibrate = true },
                )
                RowDivider()
                SettingRow(
                    title = "Suara",
                    subtitle = "Channel senyap permanen",
                    value = "selalu senyap",
                    onClick = null,
                )
                RowDivider()
                SettingRow(
                    title = "Ulangi tiap ${settings.repeatIntervalMinutes} menit",
                    subtitle = "sampai dijawab",
                    value = "${settings.repeatIntervalMinutes} mnt",
                    onClick = { pickRepeat = true },
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                SectionHeader("Pilihan tunda")
                Text(
                    "Tiga durasi yang muncul di notifikasi. Atur sesuai kebiasaanmu.",
                    style = type.caption,
                    color = colors.textSecondary,
                )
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
                                    shape = YourMoneyTheme.shapes.chip,
                                    fill = colors.card,
                                    border = colors.borderStrong,
                                    onClick = { editSnoozeIndex = idx },
                                )
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                }
                Text(
                    "Menunda tidak menghapus pertanyaan \u2014 ia kembali setelah waktunya habis.",
                    style = type.caption,
                    color = colors.textMuted,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                SectionHeader("Tahan getar saat di aplikasi ini")
                Text(
                    "Pertanyaannya tetap menunggu, cuma tidak mengganggu di tengah-tengah.",
                    style = type.caption,
                    color = colors.textSecondary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(dimens.gapS),
                    verticalArrangement = Arrangement.spacedBy(dimens.gapS),
                ) {
                    state.blacklistItems.forEach { item ->
                        Text(
                            "${item.label} \u2713",
                            style = type.caption,
                            color = colors.pillOtomatisTeks,
                            modifier = Modifier
                                .pressable(
                                    shape = YourMoneyTheme.shapes.chip,
                                    fill = colors.pillOtomatisBg,
                                    onClick = { onToggleBlacklist(item.packageName) },
                                )
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                    Text(
                        "+ Tambah",
                        style = type.caption.copy(fontWeight = FontWeight.W600),
                        color = colors.accentLime,
                        modifier = Modifier
                            .pressable(
                                shape = YourMoneyTheme.shapes.chip,
                                fill = colors.card,
                                border = colors.borderStrong,
                                onClick = { pickBlacklistApp = true },
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                SectionHeader("Izin sistem")
                CardGroup {
                    SettingRow(
                        title = "Notifikasi",
                        subtitle = "Wajib agar pengingat bisa tampil",
                        value = if (state.notificationsGranted) "Aktif" else "Atur",
                        valueAccent = !state.notificationsGranted,
                        onClick = onOpenNotificationSettings,
                    )
                    RowDivider()
                    SettingRow(
                        title = "Alarm tepat waktu",
                        subtitle = "Agar pengingat tidak meleset saat doze",
                        value = if (state.exactAlarmGranted) "Aktif" else "Atur",
                        valueAccent = !state.exactAlarmGranted,
                        onClick = onOpenExactAlarmSettings,
                    )
                    RowDivider()
                    SettingRow(
                        title = "Akses penggunaan aplikasi",
                        subtitle = "Untuk menahan getar saat di aplikasi blacklist",
                        value = if (state.usageAccessGranted) "Aktif" else "Atur",
                        valueAccent = !state.usageAccessGranted,
                        onClick = onOpenUsageAccessSettings,
                    )
                }
            }

            CardGroup {
                SettingRow(
                    title = "Antrean tertunggak",
                    subtitle = if (state.pendingCount > 0) {
                        "${state.pendingCount} hari menunggu"
                    } else {
                        "Tidak ada antrean"
                    },
                    value = "Buka",
                    valueAccent = state.pendingCount > 0,
                    onClick = onOpenAntrean,
                )
            }

            SecondaryButton(
                text = "Tes pengingat sekarang",
                onClick = onTestReminder,
            )

            Spacer(Modifier.height(dimens.gapL))
        }
    }

    if (pickTime) {
        TimePickerSheet(
            initialHour = settings.hour,
            initialMinute = settings.minute,
            onConfirm = { h, m ->
                onSetTime(h, m)
                pickTime = false
            },
            onDismiss = { pickTime = false },
        )
    }

    if (pickVibrate) {
        OptionPickerSheet(
            title = "Lama getar maksimal",
            options = listOf(1, 2, 3, 5).map { it to "$it menit" },
            selected = settings.vibrateMaxMinutes,
            onPick = {
                onSetVibrateMax(it)
                pickVibrate = false
            },
            onDismiss = { pickVibrate = false },
        )
    }

    if (pickRepeat) {
        OptionPickerSheet(
            title = "Ulangi pengingat tiap",
            options = listOf(5, 10, 15, 30).map { it to "$it menit" },
            selected = settings.repeatIntervalMinutes,
            onPick = {
                onSetRepeatInterval(it)
                pickRepeat = false
            },
            onDismiss = { pickRepeat = false },
        )
    }

    editSnoozeIndex?.let { idx ->
        OptionPickerSheet(
            title = "Durasi tunda #${idx + 1}",
            options = listOf(15, 30, 45, 60, 90, 120, 180).map {
                it to ReminderNotifier.formatSnoozeShort(it)
            },
            selected = settings.snoozePresetsMinutes.getOrNull(idx) ?: 30,
            onPick = {
                onSetSnoozePreset(idx, it)
                editSnoozeIndex = null
            },
            onDismiss = { editSnoozeIndex = null },
        )
    }

    if (pickBlacklistApp) {
        BlacklistPickerSheet(
            apps = state.installedApps,
            onToggle = onToggleBlacklist,
            onDismiss = { pickBlacklistApp = false },
        )
    }
}

@Composable
private fun SettingRow(
    title: String,
    subtitle: String,
    value: String,
    valueAccent: Boolean = false,
    onClick: (() -> Unit)?,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .let { if (onClick != null) it.rowPressable(onClick = onClick) else it }
            .padding(horizontal = YourMoneyTheme.dimens.cardPadding, vertical = YourMoneyTheme.dimens.gapM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = type.rowTitle, color = colors.textPrimary)
            Text(subtitle, style = type.rowMeta, color = colors.textMuted)
        }
        Text(
            value,
            style = type.label.copy(fontWeight = FontWeight.W700),
            color = if (valueAccent) colors.accentLime else colors.textSecondary,
            modifier = Modifier.padding(start = YourMoneyTheme.dimens.gapS),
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
    var hour by remember { mutableIntStateOf(initialHour) }
    var minute by remember { mutableIntStateOf(initialMinute) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = YourMoneyTheme.shapes.sheet,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = dimens.screenPadding)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(dimens.gapM),
        ) {
            Text("Jam pengingat harian", style = type.screenTitle, color = colors.textPrimary)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(dimens.gapM),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StepperBox(
                    label = "Jam",
                    value = "%02d".format(hour),
                    onMinus = { hour = (hour + 23) % 24 },
                    onPlus = { hour = (hour + 1) % 24 },
                    modifier = Modifier.weight(1f),
                )
                StepperBox(
                    label = "Menit",
                    value = "%02d".format(minute),
                    onMinus = { minute = (minute + 55) % 60 },
                    onPlus = { minute = (minute + 5) % 60 },
                    modifier = Modifier.weight(1f),
                )
            }
            PrimaryButton(
                text = "Simpan jam ${"%02d:%02d".format(hour, minute)}",
                onClick = { onConfirm(hour, minute) },
                shape = YourMoneyTheme.shapes.ctaLime,
            )
            Spacer(Modifier.height(dimens.gapL))
        }
    }
}

@Composable
private fun StepperBox(
    label: String,
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    Column(
        modifier = modifier
            .background(colors.card, YourMoneyTheme.shapes.card)
            .padding(YourMoneyTheme.dimens.cardPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(YourMoneyTheme.dimens.gapS),
    ) {
        Text(label, style = type.caption, color = colors.textSecondary)
        Text(value, style = type.titleMoney, color = colors.textPrimary)
        Row(horizontalArrangement = Arrangement.spacedBy(YourMoneyTheme.dimens.gapS)) {
            SecondaryButton("\u2212", onClick = onMinus, modifier = Modifier.weight(1f))
            SecondaryButton("+", onClick = onPlus, modifier = Modifier.weight(1f))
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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = YourMoneyTheme.shapes.sheet,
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
                        .heightIn(min = 52.dp)
                        .rowPressable(shape = YourMoneyTheme.shapes.cardSmall) { onPick(value) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        label,
                        style = YourMoneyTheme.typography.rowTitle,
                        color = if (active) colors.accentLime else colors.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    if (active) {
                        Text("\u2713", style = YourMoneyTheme.typography.rowTitle, color = colors.accentLime)
                    }
                }
            }
            Spacer(Modifier.height(dimens.gapXl))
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
    val dimens = YourMoneyTheme.dimens

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = YourMoneyTheme.shapes.sheet,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = dimens.screenPadding)
                .navigationBarsPadding(),
        ) {
            Text(
                "Pilih aplikasi blacklist",
                style = YourMoneyTheme.typography.screenTitle,
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(dimens.gapS))
            LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                items(apps, key = { it.packageName }) { app ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .rowPressable(shape = YourMoneyTheme.shapes.cardSmall) {
                                onToggle(app.packageName)
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                app.label,
                                style = YourMoneyTheme.typography.rowTitle,
                                color = if (app.selected) colors.accentLime else colors.textPrimary,
                            )
                            Text(
                                app.packageName,
                                style = YourMoneyTheme.typography.rowMeta,
                                color = colors.textMuted,
                            )
                        }
                        if (app.selected) {
                            Text(
                                "\u2713",
                                style = YourMoneyTheme.typography.rowTitle,
                                color = colors.accentLime,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(dimens.gapL))
        }
    }
}
