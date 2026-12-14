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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.WalletJenis
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme

/**
 * A ledger row, with its money already formatted (§4). Nothing here computes;
 * the ViewModel decides every string so the glyph rules live in one place.
 */
@Immutable
data class TxRowUi(
    val id: String,
    val keterangan: String,
    /** `GoPay 1 · 09:12` — always fully visible. */
    val walletAndTime: String,
    /** The user's note, or null. Truncates before [walletAndTime] ever does. */
    val catatan: String?,
    val amount: String,
    val jenis: Jenis,
    /**
     * §8.3 chips. All derived in the ViewModel and null/false for the common
     * row, so a normal row renders exactly as before.
     */
    /** Hand-logged but not the Tunai wallet — the section no longer flags it. */
    val manual: Boolean = false,
    /** `editedAt` was ever stamped — the row has been corrected by hand. */
    val diedit: Boolean = false,
    /** Relative day when the row is off-day: `kemarin`, `2 hari yang lalu`, `besok`… */
    val dateBadge: String? = null,
    /** Optional non-cash admin fee / tax chip, e.g. `biaya Rp1.000`. */
    val biayaBadge: String? = null,
)

@Composable
fun jenisColor(jenis: Jenis): Color {
    val colors = YourMoneyTheme.colors
    return when (jenis) {
        Jenis.MASUK -> colors.masuk
        Jenis.KELUAR -> colors.keluar
        // Design 01 renders a pindah amount in muted gray (`oklch(58% 0.012 265)`,
        // "Topup OVO → 100.000"), never a dedicated blue — the retired `pindah`
        // token can go once no call site references it.
        Jenis.PINDAH_DOMPET -> colors.textMuted
        Jenis.KOREKSI_NAIK, Jenis.KOREKSI_TURUN -> colors.koreksi
    }
}

/**
 * Two/three lines (§8.3). The meta line wraps — [FlowRow] — so the §8.3 chips
 * (`manual`, `diedit`, an off-day date) always fit; nothing clips, and a chipped
 * row may spill to a third line, which is the point of the whole section.
 */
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
            .heightIn(min = 60.dp)
            // No shrink: this row sits between fixed hairline dividers, so a
            // scale transform pulls its content away from lines that don't
            // move with it. Wash-only feedback stays clean full-bleed.
            .rowPressable(shape = shape) { onClick(row.id) }
            .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                row.keterangan,
                style = type.rowTitle,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(dimens.gapXs),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                // Spec'd order: label • dateBadge • manual • diedit • catatan —
                // the chips that describe *what this row is* come right after
                // the wallet/time, the user's own free note comes last.
                // Unweighted, so it can never be squeezed by a long note.
                Text(row.walletAndTime, style = type.rowMeta, color = colors.textMuted)
                row.dateBadge?.let { MetaChip(it) }
                row.biayaBadge?.let { MetaChip(it) }
                if (row.manual) MetaChip("manual")
                if (row.diedit) MetaChip("diedit")
                if (row.catatan != null) {
                    Text(" · ", style = type.rowMeta, color = colors.textMuted)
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
        Spacer(Modifier.size(dimens.gapM))
        Text(row.amount, style = type.bodyMoney, color = jenisColor(row.jenis))
    }
}

/** §8.3's yellow chip — the amber pill tokens, so `manual` on a row reads in
 * the same language as the Tunai section's own pill. */
@Composable
private fun MetaChip(text: String) {
    val colors = YourMoneyTheme.colors
    Text(
        text,
        style = YourMoneyTheme.typography.pillLabel,
        color = colors.pillManualTeks,
        maxLines = 1,
        modifier = Modifier
            .background(colors.pillManualBg, YourMoneyTheme.shapes.chip)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

/** A wallet plus its predicted balance. The `≈` is the honesty (§6.3). */
@Immutable
data class WalletRowUi(
    val id: String,
    val nama: String,
    val saldo: String,
    val terhubung: Boolean,
    /**
     * How the wallet captures money, for the design 07 status sublabel: a CASH
     * wallet reads "selalu manual" regardless, a connected BANK/EWALLET reads
     * whatever kind of capture it has. Null keeps the plain "dicatat sendiri"
     * fallback for callers that only carry the terhubung flag.
     */
    val jenis: WalletJenis? = null,
    /** Whether this wallet has ever captured a real automatic notification —
     * distinct from [terhubung], which only says the wallet type is capable
     * of it. Drives the dot's gray-vs-green split; irrelevant while
     * [terhubung] is false. */
    val pernahOtomatis: Boolean = false,
    /**
     * Notifications from this wallet's apps that no parser could read, recently.
     * Non-zero means capture is working and *reading* is not — the shape a
     * platform rewording its notification text takes from in here.
     */
    val belumTerbaca: Int = 0,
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
    // Unread outranks green on purpose. A wallet mid-drift still parses the
    // wordings it already knew and misses the new one, so it would otherwise
    // sit green while quietly dropping transactions — which is the exact
    // failure worth surfacing.
    val dot = when {
        row.jenis == WalletJenis.CASH || !row.terhubung -> colors.tunaiDot
        row.belumTerbaca > 0 -> colors.warning
        row.pernahOtomatis -> colors.success
        else -> colors.dotBelumAktif
    }
    val sub = when {
        row.jenis == WalletJenis.CASH -> "selalu manual"
        !row.terhubung -> "dicatat sendiri"
        row.belumTerbaca > 0 -> "${row.belumTerbaca} notifikasi belum terbaca"
        row.pernahOtomatis && row.jenis == WalletJenis.BANK -> "masuk & keluar aktif"
        row.pernahOtomatis -> "notif transaksi aktif"
        else -> "belum ada notifikasi masuk"
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .let {
                if (onClick != null) it.rowPressable(shape = shape) { onClick(row.id) } else it
            }
            .padding(horizontal = dimens.cardPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).background(dot, CircleShape))
        Spacer(Modifier.width(dimens.gapM))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(row.nama, style = type.rowTitle, color = colors.textPrimary)
            Text(sub, style = type.rowMeta, color = colors.textSecondary)
        }
        Text(row.saldo, style = type.bodyMoney, color = colors.textPrimary)
    }
}
