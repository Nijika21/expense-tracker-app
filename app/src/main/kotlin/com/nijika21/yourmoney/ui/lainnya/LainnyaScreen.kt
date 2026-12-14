package com.nijika21.yourmoney.ui.lainnya

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nijika21.yourmoney.ui.components.CardGroup
import com.nijika21.yourmoney.ui.components.RowDivider
import com.nijika21.yourmoney.ui.components.ScreenHeader
import com.nijika21.yourmoney.ui.components.SectionHeader
import com.nijika21.yourmoney.ui.components.rowPressable
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme

@Composable
fun LainnyaScreen(
    reminderTime: String,
    pendingDaysCount: Int,
    onOpenReminderSettings: () -> Unit,
    onOpenReminderQueue: () -> Unit,
    onOpenReminderPrompt: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val dimens = YourMoneyTheme.dimens

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = dimens.screenPadding),
        verticalArrangement = Arrangement.spacedBy(dimens.gapM),
    ) {
        Spacer(Modifier.height(dimens.gapM))
        ScreenHeader(title = "Lainnya")

        Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
            SectionHeader("Pengingat Harian")
            CardGroup {
                MenuRow(
                    title = "Pengaturan pengingat tunai",
                    subtitle = "Tiap hari jam $reminderTime · selalu senyap",
                    trailing = "Atur",
                    onClick = onOpenReminderSettings,
                )
                RowDivider()
                MenuRow(
                    title = "Antrean hari tertunggak",
                    subtitle = if (pendingDaysCount > 0) {
                        "$pendingDaysCount hari belum dijawab"
                    } else {
                        "Semua hari sudah beres"
                    },
                    trailing = if (pendingDaysCount > 0) "$pendingDaysCount" else "Buka",
                    accentTrailing = pendingDaysCount > 0,
                    onClick = onOpenReminderQueue,
                )
                RowDivider()
                MenuRow(
                    title = "Konfirmasi tunai hari ini",
                    subtitle = "Jawab pertanyaan pengingat sekarang",
                    trailing = "Buka",
                    onClick = onOpenReminderPrompt,
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(dimens.gapS)) {
            SectionHeader("Sistem")
            CardGroup {
                MenuRow(
                    title = "Diagnostik notifikasi",
                    subtitle = "Status listener & daftar notifikasi tertangkap",
                    trailing = "Buka",
                    onClick = onOpenDiagnostics,
                )
            }
        }

        Spacer(Modifier.height(dimens.gapL))
    }
}

@Composable
private fun MenuRow(
    title: String,
    subtitle: String,
    trailing: String,
    accentTrailing: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .rowPressable(onClick = onClick)
            .padding(horizontal = YourMoneyTheme.dimens.cardPadding, vertical = YourMoneyTheme.dimens.gapM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = type.rowTitle, color = colors.textPrimary)
            Text(subtitle, style = type.rowMeta, color = colors.textMuted)
        }
        Text(
            trailing,
            style = type.label.copy(fontWeight = FontWeight.W700),
            color = if (accentTrailing) colors.accentLime else colors.textSecondary,
            modifier = Modifier.padding(start = YourMoneyTheme.dimens.gapS),
        )
    }
}
