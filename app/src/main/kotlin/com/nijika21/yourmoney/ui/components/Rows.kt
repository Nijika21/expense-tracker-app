package com.nijika21.yourmoney.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.WalletJenis
import com.nijika21.yourmoney.domain.money.Rupiah
import com.nijika21.yourmoney.ui.icons.YmIcon
import com.nijika21.yourmoney.ui.icons.YourMoneyIcons
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme

@Immutable
data class TxRowUi(
    val id: String,
    val keterangan: String,
    val walletAndTime: String,
    val catatan: String?,
    val amount: String,
    val jenis: Jenis,
    val manual: Boolean = false,
    val diedit: Boolean = false,
    val dateBadge: String? = null,
    val biayaBadge: String? = null,
)

/** Returns the concentric clip shape for a row at [index] inside a [CardGroup] ending at [lastIndex]. */
@Composable
fun cardRowShape(index: Int, lastIndex: Int): Shape {
    val shapes = YourMoneyTheme.shapes
    return when {
        lastIndex <= 0 -> shapes.card
        index == 0 -> shapes.cardTop
        index == lastIndex -> shapes.cardBottom
        else -> RectangleShape
    }
}

@Composable
fun jenisColor(jenis: Jenis): Color {
    val colors = YourMoneyTheme.colors
    return when (jenis) {
        Jenis.MASUK -> colors.masuk
        Jenis.KELUAR -> colors.keluar
        Jenis.PINDAH_DOMPET -> colors.textMuted
        Jenis.KOREKSI_NAIK, Jenis.KOREKSI_TURUN -> colors.koreksi
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TxRow(
    row: TxRowUi,
    onClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RectangleShape,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = dimens.rowMinHeight)
            .rowPressable(shape = shape) { onClick(row.id) }
            .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
        ) {
            Text(
                text = row.keterangan,
                style = type.rowTitle,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(dimens.gapXs),
                verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
            ) {
                val metaText = if (row.diedit) "${row.walletAndTime} · Diubah" else row.walletAndTime
                Text(metaText, style = type.rowMeta, color = colors.textMuted)
                row.dateBadge?.let { MetaChip(it) }
                row.biayaBadge?.let { MetaChip(it) }
                if (row.manual) MetaChip("Manual")
                if (row.catatan != null) {
                    Text("·", style = type.rowMeta, color = colors.textMuted)
                    Text(
                        row.catatan,
                        style = type.rowMeta,
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.width(dimens.gapM))
        Text(row.amount, style = type.bodyMoney, color = jenisColor(row.jenis))
    }
}

@Composable
private fun MetaChip(text: String) {
    val colors = YourMoneyTheme.colors
    Text(
        text = text,
        style = YourMoneyTheme.typography.pillLabel,
        color = colors.pillManualTeks,
        maxLines = 1,
        modifier = Modifier
            .background(colors.pillManualBg, YourMoneyTheme.shapes.chip)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Immutable
data class WalletRowUi(
    val id: String,
    val nama: String,
    val saldo: String,
    val saldoRaw: Long = 0L,
    val terhubung: Boolean,
    val jenis: WalletJenis? = null,
    val pernahOtomatis: Boolean = false,
    val belumTerbaca: Int = 0,
    val currencyCode: String = "IDR",
    val nativeSaldoRaw: Long = saldoRaw,
    val nativeSaldoLabel: String? = null,
    val subWalletIndent: Boolean = false,
    val subtitleOverride: String? = null,
)

@Composable
fun WalletRow(
    row: WalletRowUi,
    modifier: Modifier = Modifier,
    shape: Shape = RectangleShape,
    onClick: ((String) -> Unit)? = null,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens

    val dot = when {
        row.jenis == WalletJenis.CASH || !row.terhubung -> colors.tunaiDot
        row.belumTerbaca > 0 -> colors.warning
        row.pernahOtomatis -> colors.success
        else -> colors.dotBelumAktif
    }
    val dotColor = if (row.subWalletIndent) dot.copy(alpha = 0.65f) else dot
    val sub = row.subtitleOverride ?: when {
        row.jenis == WalletJenis.CASH || !row.terhubung -> "Manual"
        row.belumTerbaca > 0 -> "${row.belumTerbaca} belum terbaca"
        row.pernahOtomatis -> "Otomatis"
        else -> "Belum aktif"
    }
    val startPadding = if (row.subWalletIndent) dimens.cardPadding + dimens.gapL else dimens.cardPadding

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = dimens.rowMinHeight)
            .let {
                if (onClick != null) it.rowPressable(shape = shape) { onClick(row.id) } else it
            }
            .padding(
                start = startPadding,
                end = dimens.cardPadding,
                top = dimens.gapM,
                bottom = dimens.gapM,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(dimens.dotSize).background(dotColor, CircleShape))
        Spacer(Modifier.width(dimens.gapM))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
        ) {
            Text(
                text = row.nama,
                style = type.rowTitle,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(sub, style = type.rowMeta, color = colors.textSecondary, maxLines = 1)
        }
        Spacer(Modifier.width(dimens.gapS))
        val displayRaw = if (row.nativeSaldoLabel != null) row.nativeSaldoRaw else row.saldoRaw
        val amountColor = when {
            displayRaw < 0L -> colors.keluar
            displayRaw == 0L -> colors.textSecondary
            else -> colors.textPrimary
        }
        if (row.nativeSaldoLabel != null) {
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = row.nativeSaldoLabel,
                    style = type.bodyMoney,
                    color = amountColor,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = "≈ ${Rupiah.format(row.saldoRaw)}",
                    style = type.caption,
                    color = colors.textMuted,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        } else {
            val balanceText = buildAnnotatedString {
                if (row.saldoRaw < 0L) {
                    withStyle(SpanStyle(color = colors.keluar, fontWeight = FontWeight.W600)) {
                        append(Rupiah.MINUS)
                    }
                }
                withStyle(SpanStyle(color = colors.textMuted, fontWeight = FontWeight.W500)) {
                    append("Rp ")
                }
                withStyle(SpanStyle(color = amountColor, fontWeight = FontWeight.W700)) {
                    append(Rupiah.grouped(kotlin.math.abs(row.saldoRaw)))
                }
            }
            Text(
                text = balanceText,
                style = type.bodyMoney,
                maxLines = 1,
                softWrap = false,
            )
        }
        if (onClick != null) {
            Spacer(Modifier.width(dimens.gapXs))
            YmIcon(YourMoneyIcons.ChevronRight, tint = colors.textMuted, size = 16.dp)
        }
    }
}
