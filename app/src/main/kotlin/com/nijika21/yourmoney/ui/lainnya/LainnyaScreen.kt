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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nijika21.yourmoney.ui.components.CardGroup
import com.nijika21.yourmoney.ui.components.CollapsingLargeTitle
import com.nijika21.yourmoney.ui.components.CollapsingScreenScaffold
import com.nijika21.yourmoney.ui.components.RowDivider
import com.nijika21.yourmoney.ui.components.SectionHeader
import com.nijika21.yourmoney.ui.components.rememberCollapseSource
import com.nijika21.yourmoney.ui.components.rowPressable
import com.nijika21.yourmoney.ui.icons.YmIcon
import com.nijika21.yourmoney.ui.icons.YourMoneyIcons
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
    bottomBarClearance: Dp = 88.dp,
) {
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val scrollState = rememberScrollState()
    val collapseSource = rememberCollapseSource(scrollState)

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
                SectionHeader("Sistem")
                CardGroup(bordered = false) {
                    MenuRow(
                        icon = YourMoneyIcons.Activity,
                        title = "Diagnostik",
                        shape = shapes.card,
                        onClick = onOpenDiagnostics,
                    )
                }
            }

            Spacer(Modifier.height(bottomBarClearance))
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
            tint = colors.textSecondary,
            size = 20.dp,
        )
        Spacer(Modifier.width(dimens.gapM))
        Text(
            text = title,
            style = type.rowTitle,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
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
