package com.nijika21.yourmoney.ui.lainnya

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nijika21.yourmoney.ui.components.CardGroup
import com.nijika21.yourmoney.ui.components.CollapsingLargeTitle
import com.nijika21.yourmoney.ui.components.CollapsingScreenScaffold
import com.nijika21.yourmoney.ui.components.RowDivider
import com.nijika21.yourmoney.ui.components.SectionHeader
import com.nijika21.yourmoney.ui.components.rememberCollapseSource
import com.nijika21.yourmoney.ui.components.rowPressable
import com.nijika21.yourmoney.ui.format.formatDateTime
import com.nijika21.yourmoney.ui.icons.YmIcon
import com.nijika21.yourmoney.ui.icons.YourMoneyIcons
import com.nijika21.yourmoney.ui.security.SecuritySettingsUiState
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LainnyaScreen(
    reminderTime: String,
    pendingDaysCount: Int,
    securityState: SecuritySettingsUiState,
    onOpenReminderSettings: () -> Unit,
    onOpenReminderQueue: () -> Unit,
    onOpenReminderPrompt: () -> Unit,
    onOpenSetupPin: () -> Unit,
    onOpenChangePin: () -> Unit,
    onOpenDisablePin: () -> Unit,
    onOpenEditRecovery: () -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onSelectAutoLockSeconds: (Int) -> Unit,
    onOpenMonthlySummary: () -> Unit,
    onOpenExportBackup: () -> Unit,
    onOpenRestoreBackup: () -> Unit,
    onOpenPermissionReadiness: () -> Unit,
    onOpenParserRules: () -> Unit,
    onReplayTutorial: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    budgetSummaryLabel: String = "Atur",
    recurringDueCount: Int = 0,
    openTalanganCount: Int = 0,
    autoBackupLabel: String = "Nonaktif",
    onOpenBudget: () -> Unit = {},
    onOpenRecurring: () -> Unit = {},
    onOpenCategories: () -> Unit = {},
    onOpenTalangan: () -> Unit = {},
    onOpenAutoBackup: () -> Unit = {},
    showReminderPermissionDot: Boolean = false,
    showSystemPermissionDot: Boolean = false,
    modifier: Modifier = Modifier,
    bottomBarClearance: Dp = 88.dp,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val scrollState = rememberScrollState()
    val collapseSource = rememberCollapseSource(scrollState)
    var pickAutoLock by remember { mutableStateOf(false) }

    val autoLockLabel = when (securityState.autoLockSeconds) {
        0 -> "Langsung"
        30 -> "30 detik"
        60 -> "1 menit"
        300 -> "5 menit"
        else -> "${securityState.autoLockSeconds} detik"
    }
    val backupSubtitle = if (securityState.lastBackupAtMillis > 0L) {
        formatDateTime(securityState.lastBackupAtMillis, ZoneId.systemDefault())
    } else {
        "Belum pernah"
    }

    CollapsingScreenScaffold(
        collapseSource = collapseSource,
        title = "Lainnya",
        modifier = modifier,
    ) { topInset ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(scrollState)
                .padding(horizontal = dimens.screenPadding),
        ) {
            Spacer(Modifier.height(topInset))
            CollapsingLargeTitle("Lainnya", collapseSource)
            Spacer(Modifier.height(dimens.gapL))

            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                SectionHeader("Pengingat")
                CardGroup(bordered = false) {
                    MenuRow(
                        icon = YourMoneyIcons.Bell,
                        title = "Pengingat tunai",
                        value = reminderTime,
                        showAlertDot = showReminderPermissionDot,
                        shape = shapes.cardTop,
                        onClick = onOpenReminderSettings,
                    )
                    RowDivider()
                    MenuRow(
                        icon = YourMoneyIcons.ListCheck,
                        title = "Belum dijawab",
                        badgeCount = pendingDaysCount,
                        shape = RectangleShape,
                        onClick = onOpenReminderQueue,
                    )
                    RowDivider()
                    MenuRow(
                        icon = YourMoneyIcons.Clock,
                        title = "Cek tunai hari ini",
                        shape = shapes.cardBottom,
                        onClick = onOpenReminderPrompt,
                    )
                }
            }

            Spacer(Modifier.height(dimens.gapL))

            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                SectionHeader("Perencanaan")
                CardGroup(bordered = false) {
                    MenuRow(
                        icon = YourMoneyIcons.PieChart,
                        title = "Budget bulanan",
                        value = budgetSummaryLabel,
                        shape = shapes.cardTop,
                        onClick = onOpenBudget,
                    )
                    RowDivider()
                    MenuRow(
                        icon = YourMoneyIcons.Repeat,
                        title = "Tagihan rutin",
                        badgeCount = recurringDueCount,
                        shape = RectangleShape,
                        onClick = onOpenRecurring,
                    )
                    RowDivider()
                    MenuRow(
                        icon = YourMoneyIcons.Tag,
                        title = "Kategori & aturan",
                        shape = RectangleShape,
                        onClick = onOpenCategories,
                    )
                    RowDivider()
                    MenuRow(
                        icon = YourMoneyIcons.ArrowSwap,
                        title = "Talangan",
                        badgeCount = openTalanganCount,
                        shape = shapes.cardBottom,
                        onClick = onOpenTalangan,
                    )
                }
            }

            Spacer(Modifier.height(dimens.gapL))

            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                SectionHeader("Keamanan")
                CardGroup(bordered = false) {
                    if (!securityState.hasPin) {
                        MenuRow(
                            icon = YourMoneyIcons.Lock,
                            title = "Pasang PIN",
                            value = "Belum aktif",
                            shape = shapes.card,
                            onClick = onOpenSetupPin,
                        )
                    } else {
                        MenuRow(
                            icon = YourMoneyIcons.Lock,
                            title = "Ubah PIN",
                            value = "6 digit",
                            shape = shapes.cardTop,
                            onClick = onOpenChangePin,
                        )
                        RowDivider()
                        MenuRow(
                            icon = YourMoneyIcons.Shield,
                            title = "Pertanyaan pemulihan",
                            value = if (securityState.recoveryQuestions.size == 3) "Aktif" else "Atur",
                            shape = RectangleShape,
                            onClick = onOpenEditRecovery,
                        )
                        if (securityState.biometricAvailable) {
                            RowDivider()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = dimens.rowMinHeight)
                                    .rowPressable { onToggleBiometric(!securityState.biometricEnabled) }
                                    .padding(horizontal = dimens.cardPadding, vertical = dimens.gapXs),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                YmIcon(YourMoneyIcons.Fingerprint, tint = colors.textSecondary, size = 20.dp)
                                Spacer(Modifier.width(dimens.gapM))
                                Text(
                                    "Buka dengan sidik jari",
                                    style = type.rowTitle,
                                    color = colors.textPrimary,
                                    modifier = Modifier.weight(1f),
                                )
                                Switch(
                                    checked = securityState.biometricEnabled,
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
                        RowDivider()
                        MenuRow(
                            icon = YourMoneyIcons.Clock,
                            title = "Kunci otomatis",
                            value = autoLockLabel,
                            shape = RectangleShape,
                            onClick = { pickAutoLock = true },
                        )
                        RowDivider()
                        MenuRow(
                            icon = YourMoneyIcons.Lock,
                            title = "Matikan PIN",
                            shape = shapes.cardBottom,
                            titleColor = colors.danger,
                            onClick = onOpenDisablePin,
                        )
                    }
                }
            }

            Spacer(Modifier.height(dimens.gapL))

            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                SectionHeader("Data & File")
                CardGroup(bordered = false) {
                    MenuRow(
                        icon = YourMoneyIcons.FileText,
                        title = "Ringkasan & PDF bulanan",
                        shape = shapes.cardTop,
                        onClick = onOpenMonthlySummary,
                    )
                    RowDivider()
                    MenuRow(
                        icon = YourMoneyIcons.Download,
                        title = "Backup terenkripsi",
                        value = backupSubtitle,
                        shape = RectangleShape,
                        onClick = onOpenExportBackup,
                    )
                    RowDivider()
                    MenuRow(
                        icon = YourMoneyIcons.CalendarClock,
                        title = "Backup otomatis",
                        value = autoBackupLabel,
                        shape = RectangleShape,
                        onClick = onOpenAutoBackup,
                    )
                    RowDivider()
                    MenuRow(
                        icon = YourMoneyIcons.Upload,
                        title = "Pulihkan dari backup",
                        shape = shapes.cardBottom,
                        onClick = onOpenRestoreBackup,
                    )
                }
            }

            Spacer(Modifier.height(dimens.gapL))

            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
                SectionHeader("Sistem")
                CardGroup(bordered = false) {
                    MenuRow(
                        icon = YourMoneyIcons.Battery,
                        title = "Izin & baterai",
                        showAlertDot = showSystemPermissionDot,
                        shape = shapes.cardTop,
                        onClick = onOpenPermissionReadiness,
                    )
                    RowDivider()
                    MenuRow(
                        icon = YourMoneyIcons.Sliders,
                        title = "Pola notifikasi",
                        shape = RectangleShape,
                        onClick = onOpenParserRules,
                    )
                    RowDivider()
                    MenuRow(
                        icon = YourMoneyIcons.Compass,
                        title = "Panduan aplikasi",
                        value = "Tur singkat",
                        shape = RectangleShape,
                        onClick = onReplayTutorial,
                    )
                    RowDivider()
                    MenuRow(
                        icon = YourMoneyIcons.Activity,
                        title = "Diagnostik",
                        shape = shapes.cardBottom,
                        onClick = onOpenDiagnostics,
                    )
                }
            }

            Spacer(Modifier.height(dimens.gapL))
            Text(
                text = "Your Money · Tersimpan lokal di perangkat ini",
                style = type.caption,
                color = colors.textMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(bottomBarClearance))
        }
    }

    if (pickAutoLock) {
        val options = listOf(
            0 to "Langsung saat keluar",
            30 to "30 detik",
            60 to "1 menit",
            300 to "5 menit",
        )
        ModalBottomSheet(
            onDismissRequest = { pickAutoLock = false },
            containerColor = colors.surface,
            shape = shapes.sheet,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = dimens.cardPadding)
                    .navigationBarsPadding(),
            ) {
                Text("Kunci otomatis", style = type.screenTitle, color = colors.textPrimary)
                Spacer(Modifier.height(dimens.gapM))
                options.forEach { (sec, label) ->
                    val active = securityState.autoLockSeconds == sec
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = dimens.rowMinHeight)
                            .rowPressable(shape = shapes.controlCompact) {
                                onSelectAutoLockSeconds(sec)
                                pickAutoLock = false
                            }
                            .padding(horizontal = dimens.gapM, vertical = dimens.gapM),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            label,
                            style = type.rowTitle,
                            color = if (active) colors.accentLime else colors.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        if (active) {
                            YmIcon(YourMoneyIcons.Check, tint = colors.accentLime, size = 16.dp)
                        }
                    }
                }
                Spacer(Modifier.height(dimens.gapL))
            }
        }
    }
}

@Composable
private fun MenuRow(
    icon: ImageVector,
    title: String,
    shape: Shape,
    onClick: () -> Unit,
    value: String? = null,
    badgeCount: Int = 0,
    showAlertDot: Boolean = false,
    titleColor: Color = YourMoneyTheme.colors.textPrimary,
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
        YmIcon(
            icon = icon,
            tint = if (titleColor == colors.danger) colors.danger else colors.textSecondary,
            size = 20.dp,
        )
        Spacer(Modifier.width(dimens.gapM))
        Text(
            text = title,
            style = type.rowTitle,
            color = titleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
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
        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .background(colors.pillManualBg, YourMoneyTheme.shapes.chip)
                    .padding(horizontal = dimens.gapM, vertical = dimens.gapXs),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "$badgeCount",
                    style = type.caption.copy(fontWeight = FontWeight.W700),
                    color = colors.pillManualTeks,
                )
            }
            Spacer(Modifier.width(dimens.gapS))
        } else if (value != null) {
            Text(
                text = value,
                style = type.label.copy(fontWeight = FontWeight.W600),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(dimens.gapS))
        }
        YmIcon(
            icon = YourMoneyIcons.ChevronRight,
            tint = colors.textMuted,
            size = 16.dp,
        )
    }
}
