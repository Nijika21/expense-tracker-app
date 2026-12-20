package com.nijika21.yourmoney.ui.riwayat

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.nijika21.yourmoney.ui.components.CardGroup
import com.nijika21.yourmoney.ui.components.CollapsingLargeTitle
import com.nijika21.yourmoney.ui.components.CollapsingScreenScaffold
import com.nijika21.yourmoney.ui.components.PrimaryButton
import com.nijika21.yourmoney.ui.components.RowDivider
import com.nijika21.yourmoney.ui.components.SectionHeader
import com.nijika21.yourmoney.ui.components.TonalButton
import com.nijika21.yourmoney.ui.components.pressable
import com.nijika21.yourmoney.ui.components.rememberCollapseSource
import com.nijika21.yourmoney.ui.icons.YmIcon
import com.nijika21.yourmoney.ui.icons.YourMoneyIcons
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme

@Composable
fun RingkasanBulananScreen(
    state: RingkasanBulananUiState,
    onStepMonth: (Int) -> Unit,
    onExportPdf: () -> Unit,
    onSharePdf: (Uri) -> Unit,
    onSamakanSaldo: () -> Unit,
    onBack: () -> Unit,
    onRefresh: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        onRefresh()
    }
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes
    val haptics = YourMoneyTheme.haptics
    val context = LocalContext.current

    val scrollState = rememberScrollState()
    val collapseSource = rememberCollapseSource(scrollState)

    CollapsingScreenScaffold(
        collapseSource = collapseSource,
        title = state.monthTitle.ifEmpty { "Ringkasan" },
        onBack = onBack,
        modifier = modifier,
    ) { topInset ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(scrollState)
                .padding(horizontal = dimens.screenPadding)
                .navigationBarsPadding(),
        ) {
            Spacer(Modifier.height(topInset))
            CollapsingLargeTitle("Ringkasan", collapseSource)
            Spacer(Modifier.height(dimens.gapM))

            // Month switcher
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .size(dimens.touchTarget)
                        .pressable(shape = shapes.controlCompact, fill = colors.card) {
                            haptics.tabTick()
                            onStepMonth(-1)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    YmIcon(YourMoneyIcons.ChevronLeft, tint = colors.textPrimary, size = 20.dp)
                }
                Text(state.monthTitle, style = type.rowTitle, color = colors.textPrimary)
                Box(
                    modifier = Modifier
                        .size(dimens.touchTarget)
                        .pressable(
                            enabled = state.canGoNext,
                            shape = shapes.controlCompact,
                            fill = if (state.canGoNext) colors.card else colors.surface,
                        ) {
                            haptics.tabTick()
                            onStepMonth(1)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    YmIcon(
                        YourMoneyIcons.ChevronRight,
                        tint = if (state.canGoNext) colors.textPrimary else colors.textMuted,
                        size = 20.dp,
                    )
                }
            }

            Spacer(Modifier.height(dimens.gapM))

            // Hero total spending card (single surface with hairline divider, no box-in-box)
            CardGroup(bordered = false) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(dimens.cardPadding),
                    verticalArrangement = Arrangement.spacedBy(dimens.gapS),
                ) {
                    Text("Total keluar", style = type.label, color = colors.textSecondary)
                    Text(state.totalKeluar, style = type.titleMoney, color = colors.textPrimary)
                    state.deltaText?.let { delta ->
                        Text(
                            text = delta,
                            style = type.label.copy(fontWeight = FontWeight.W600),
                            color = if (state.deltaHemat) colors.masuk else colors.keluar,
                        )
                    }
                }
                RowDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(dimens.cardPadding),
                    horizontalArrangement = Arrangement.spacedBy(dimens.gapM),
                ) {
                    MetricInlineColumn("Masuk", state.totalMasuk, colors.masuk, Modifier.weight(1f))
                    MetricInlineColumn("Non-tunai", state.keluarNonTunai, colors.textPrimary, Modifier.weight(1f))
                }
                RowDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Tunai", style = type.label, color = colors.textSecondary, modifier = Modifier.weight(1f))
                    Text(state.keluarTunai, style = type.bodyMoney, color = colors.textPrimary)
                }
            }

            Spacer(Modifier.height(dimens.gapM))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(dimens.gapM),
            ) {
                SummaryMetricCard("Per hari", state.rataRataPerHari, Modifier.weight(1f))
                SummaryMetricCard("Transaksi", state.jumlahTransaksi, Modifier.weight(1f))
            }

            if (state.hariPalingBorosLabel != null || state.terbesarLabel != null || state.biayaAdminLabel != null) {
                Spacer(Modifier.height(dimens.gapL))
                SectionHeader("Sorotan")
                Spacer(Modifier.height(dimens.gapS))
                CardGroup(bordered = false) {
                    var needDivider = false
                    state.hariPalingBorosLabel?.let { label ->
                        HighlightRow("Pengeluaran harian tertinggi", label, state.hariPalingBorosAmount.orEmpty())
                        needDivider = true
                    }
                    state.terbesarLabel?.let { label ->
                        if (needDivider) RowDivider()
                        HighlightRow("Pengeluaran terbesar", label, state.terbesarAmount.orEmpty())
                        needDivider = true
                    }
                    state.biayaAdminLabel?.let { label ->
                        if (needDivider) RowDivider()
                        HighlightRow("Biaya admin", label, state.biayaAdminAmount.orEmpty())
                    }
                }
            }

            if (state.categoryBreakdown.isNotEmpty()) {
                Spacer(Modifier.height(dimens.gapL))
                SectionHeader("Pengeluaran per kategori")
                Spacer(Modifier.height(dimens.gapS))
                CardGroup(bordered = false) {
                    state.categoryBreakdown.forEachIndexed { index, item ->
                        if (index > 0) RowDivider()
                        CategoryBreakdownRow(item = item)
                    }
                }
            }

            Spacer(Modifier.height(dimens.gapL))
            SectionHeader("Laporan PDF")
            Spacer(Modifier.height(dimens.gapS))

            val hasSavedPdf = state.savedPdfUri != null
            val isOutdated = hasSavedPdf && state.pdfOutdated
            val pdfIconTint = when {
                isOutdated -> colors.warning
                hasSavedPdf -> colors.masuk
                else -> colors.textSecondary
            }
            val pdfTitle = when {
                isOutdated -> "PDF perlu diperbarui"
                hasSavedPdf -> "PDF tersimpan"
                else -> "Ekspor ke PDF"
            }
            val pdfCaption = if (isOutdated) {
                "Ada perubahan transaksi sejak PDF terakhir dibuat."
            } else {
                state.pdfDisplayPath
            }
            fun sharePdf(uri: Uri) {
                haptics.confirm()
                onSharePdf(uri)
                val intent = Intent(Intent.ACTION_SEND).apply {
                    setType("application/pdf")
                    putExtra(Intent.EXTRA_STREAM, uri)
                    clipData = ClipData.newRawUri("", uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                runCatching {
                    context.startActivity(Intent.createChooser(intent, "Bagikan PDF"))
                }.onFailure {
                    Toast.makeText(context, "Tidak ada aplikasi untuk membagikan PDF.", Toast.LENGTH_SHORT).show()
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.card, shapes.card)
                    .padding(dimens.cardPadding),
                verticalArrangement = Arrangement.spacedBy(dimens.gapM),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    YmIcon(
                        YourMoneyIcons.FileText,
                        tint = pdfIconTint,
                        size = 20.dp,
                    )
                    Spacer(Modifier.width(dimens.gapM))
                    Column(Modifier.weight(1f)) {
                        Text(
                            pdfTitle,
                            style = type.rowTitle,
                            color = if (isOutdated) colors.warning else colors.textPrimary,
                        )
                        Text(pdfCaption, style = type.caption, color = colors.textSecondary)
                    }
                }
                state.pdfError?.let { err ->
                    Text(err, style = type.caption, color = colors.danger)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dimens.gapM)) {
                    val savedUri = state.savedPdfUri
                    if (savedUri == null) {
                        PrimaryButton(
                            text = if (state.generatingPdf) "Menyimpan…" else "Simpan PDF",
                            enabled = !state.generatingPdf,
                            shape = shapes.pillInner,
                            onClick = {
                                haptics.confirm()
                                onExportPdf()
                            },
                            modifier = Modifier.weight(1f),
                        )
                    } else if (isOutdated) {
                        TonalButton(
                            text = "Bagikan",
                            shape = shapes.pillInner,
                            onClick = { sharePdf(savedUri) },
                            modifier = Modifier.weight(1f),
                        )
                        PrimaryButton(
                            text = if (state.generatingPdf) "Memperbarui…" else "Perbarui PDF",
                            enabled = !state.generatingPdf,
                            shape = shapes.pillInner,
                            onClick = {
                                haptics.confirm()
                                onExportPdf()
                            },
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        TonalButton(
                            text = if (state.generatingPdf) "Memperbarui…" else "Perbarui PDF",
                            enabled = !state.generatingPdf,
                            shape = shapes.pillInner,
                            onClick = {
                                haptics.confirm()
                                onExportPdf()
                            },
                            modifier = Modifier.weight(1f),
                        )
                        PrimaryButton(
                            text = "Bagikan",
                            shape = shapes.pillInner,
                            onClick = { sharePdf(savedUri) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            Spacer(Modifier.height(dimens.gapL))
            PrimaryButton(
                text = "Samakan saldo",
                onClick = {
                    haptics.confirm()
                    onSamakanSaldo()
                },
            )
            Spacer(Modifier.height(dimens.gapXl))
        }
    }
}

@Composable
private fun MetricInlineColumn(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
    ) {
        Text(label, style = type.caption, color = colors.textSecondary)
        Text(value, style = type.bodyMoney, color = valueColor, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun SummaryMetricCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens

    Column(
        modifier = modifier
            .background(colors.card, YourMoneyTheme.shapes.card)
            .padding(dimens.cardPadding),
        verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
    ) {
        Text(label, style = type.caption, color = colors.textSecondary)
        Text(value, style = type.bodyMoney, color = colors.textPrimary)
    }
}

@Composable
private fun HighlightRow(
    title: String,
    subtitle: String,
    amount: String,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dimens.gapXs)) {
            Text(title, style = type.caption, color = colors.textSecondary)
            Text(subtitle, style = type.rowTitle, color = colors.textPrimary)
        }
        Spacer(Modifier.width(dimens.gapM))
        Text(amount, style = type.bodyMoney, color = colors.keluar)
    }
}

@Composable
private fun CategoryBreakdownRow(item: CategoryBreakdownUi) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val fraction = (item.sharePercent / 100f).coerceIn(0f, 1f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
        verticalArrangement = Arrangement.spacedBy(dimens.gapS),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
            ) {
                Text(
                    text = item.name,
                    style = type.rowTitle,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${item.countLabel} · ${item.sharePercent}%",
                    style = type.caption,
                    color = colors.textMuted,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(dimens.gapM))
            Text(
                text = item.amount,
                style = type.bodyMoney,
                color = colors.textPrimary,
                maxLines = 1,
                softWrap = false,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(dimens.gapXs)
                .clip(CircleShape)
                .background(colors.surface),
        ) {
            if (fraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(dimens.gapXs)
                        .background(colors.accentLime, CircleShape),
                )
            }
        }
    }
}
