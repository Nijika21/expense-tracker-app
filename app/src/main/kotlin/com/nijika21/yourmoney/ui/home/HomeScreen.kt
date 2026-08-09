package com.nijika21.yourmoney.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nijika21.yourmoney.ui.components.CardGroup
import com.nijika21.yourmoney.ui.components.DangerButton
import com.nijika21.yourmoney.ui.components.EmptyState
import com.nijika21.yourmoney.ui.components.RowDivider
import com.nijika21.yourmoney.ui.components.SecondaryButton
import com.nijika21.yourmoney.ui.components.SectionHeader
import com.nijika21.yourmoney.ui.components.TxRow
import com.nijika21.yourmoney.ui.components.TxRowUi
import com.nijika21.yourmoney.ui.components.YmCard
import com.nijika21.yourmoney.ui.components.pressable
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme
import kotlin.math.cos
import kotlin.math.sin

/**
 * Screen 01, redesigned 2026-08-09 from the account holder's own mockup
 * (`docs/design-handoff/01-home.png`).
 *
 * The hero is "Perkiraan total" — the overall wallet balance, the same figure
 * Dompet's Total shows (a deliberate reversal of session 7's §6 item 11 move,
 * confirmed with the account holder before building this). No date/greeting
 * header sits above it; the gear icon (still Diagnostik until Pengaturan
 * exists, §6 item 9) is the only other thing sharing that row.
 *
 * Below the hero: Masuk and Keluar as two peer cards, always shown even at
 * Rp0 — the mockup pairs them, so neither hides. Then two sections split by
 * [com.nijika21.yourmoney.domain.model.Sumber] rather than by wallet: Online
 * (`OTOMATIS`, parsed from a real notification) and Tunai (`MANUAL`,
 * hand-logged from either Catat tab) — confirmed with the account holder,
 * since the mockup's badges read as a sumber split, not a wallet-type one.
 *
 * "Catat tunai" is the raised FAB in the bottom nav (§6 item 10), not a
 * button on this screen — the mockup's full-width button is nav-adjacent and
 * out of scope for this pass.
 */
@Composable
fun HomeScreen(
    state: HomeUiState,
    onOpenDiagnostics: () -> Unit,
    onOpenTransaction: (String) -> Unit,
    onAnswerDuplicate: (String, Boolean) -> Unit,
    onOpenUnmatched: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(horizontal = dimens.screenPadding),
    ) {
        item {
            Spacer(Modifier.height(dimens.gapM))
            // No date/greeting header in the redesign — "Perkiraan total" is
            // the only label above the hero number, matching the mockup.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Perkiraan total",
                    style = type.label,
                    color = colors.textSecondary,
                    modifier = Modifier.weight(1f),
                )
                SettingsIconButton(onClick = onOpenDiagnostics)
            }
            Text(state.totalSaldo, style = type.displayMoney, color = colors.textPrimary)
            Spacer(Modifier.height(dimens.gapM))
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(dimens.gapM),
            ) {
                YmCard(modifier = Modifier.weight(1f)) {
                    Text("Masuk", style = type.label, color = colors.textSecondary)
                    Text(state.masukHariIni, style = type.bodyMoney, color = colors.masuk)
                }
                YmCard(modifier = Modifier.weight(1f)) {
                    Text("Keluar", style = type.label, color = colors.textSecondary)
                    Text(state.keluarHariIni, style = type.bodyMoney, color = colors.keluar)
                }
            }
            // Corrections stay beside the headline pair, never inside either
            // card — that is what keeps both numbers honest (§6.3).
            state.koreksiHariIni?.let {
                Spacer(Modifier.height(dimens.gapXs))
                Text("Koreksi $it", style = type.rowMeta, color = colors.koreksi)
            }
        }

        if (state.duplicateQuestions.isNotEmpty()) {
            item { SectionHeader("Mungkin transaksi ganda") }
            item {
                CardGroup {
                    state.duplicateQuestions.forEachIndexed { index, row ->
                        if (index > 0) RowDivider()
                        DuplicateRow(row = row, onAnswer = onAnswerDuplicate)
                    }
                }
            }
        }

        if (state.unmatched.isNotEmpty()) {
            item { SectionHeader("Transfer belum berpasangan") }
            item { TxCardGroup(state.unmatched, onOpenUnmatched) }
        }

        if (state.online.isNotEmpty()) {
            item { SectionHeaderWithBadge("Online", "otomatis", colors.success) }
            item { TxCardGroup(state.online, onOpenTransaction) }
        }

        if (state.tunai.isNotEmpty()) {
            item { SectionHeaderWithBadge("Tunai", "manual", colors.warning) }
            item { TxCardGroup(state.tunai, onOpenTransaction) }
        }

        if (state.hariKosong) {
            item {
                EmptyState(
                    if (state.loading) {
                        "Membuka catatan…"
                    } else {
                        "Belum ada apa-apa hari ini."
                    },
                )
            }
        }

        item { Spacer(Modifier.height(dimens.gapL)) }
    }
}

/** The repeated CardGroup-of-TxRow shape — same corner-rounding rule every list here uses. */
@Composable
private fun TxCardGroup(rows: List<TxRowUi>, onClick: (String) -> Unit) {
    CardGroup {
        val shapes = YourMoneyTheme.shapes
        val lastIndex = rows.lastIndex
        rows.forEachIndexed { index, row ->
            if (index > 0) RowDivider()
            val rowShape = when {
                lastIndex == 0 -> shapes.card
                index == 0 -> shapes.cardTop
                index == lastIndex -> shapes.cardBottom
                else -> RectangleShape
            }
            TxRow(row = row, onClick = onClick, shape = rowShape)
        }
    }
}

/** [SectionHeader] with a small colored pill trailing it — Online/Tunai's "otomatis"/"manual" tag. */
@Composable
private fun SectionHeaderWithBadge(title: String, badge: String, tint: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        SectionHeader(title, modifier = Modifier.weight(1f))
        Text(
            badge,
            style = YourMoneyTheme.typography.caption,
            color = tint,
            modifier = Modifier
                .background(tint.copy(alpha = 0.16f), YourMoneyTheme.shapes.chip)
                .padding(horizontal = YourMoneyTheme.dimens.gapS, vertical = 4.dp),
        )
    }
}

/**
 * A duplicate question inline, not a dialog — several can be open at once
 * (§3.6), and stacking modal dialogs for each is worse than reading them as
 * an ordinary card list. "Sama" reads as [DangerButton] because it deletes a
 * row; "Beda" is the safe/neutral answer, never the lime "save" colour.
 */
@Composable
private fun DuplicateRow(row: DuplicateRowUi, onAnswer: (String, Boolean) -> Unit) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
        verticalArrangement = Arrangement.spacedBy(dimens.gapXs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                row.keterangan,
                style = type.rowTitle,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            Text(row.amount, style = type.bodyMoney, color = colors.textPrimary)
        }
        Text(row.meta, style = type.rowMeta, color = colors.textMuted)
        Spacer(Modifier.height(dimens.gapXs))
        Row(horizontalArrangement = Arrangement.spacedBy(dimens.gapS)) {
            DangerButton(
                "Sama, hapus satu",
                onClick = { onAnswer(row.id, true) },
                modifier = Modifier.weight(1f),
            )
            SecondaryButton(
                "Beda, simpan dua",
                onClick = { onAnswer(row.id, false) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * Touch target for the gear, matching every other row/button's minimum
 * (`dimens.touchTarget`) rather than shrinking to the glyph's own size.
 */
@Composable
private fun SettingsIconButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(YourMoneyTheme.dimens.touchTarget)
            .pressable(shape = YourMoneyTheme.shapes.cardSmall, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        GearIcon(tint = YourMoneyTheme.colors.textSecondary, dim = 28.dp)
    }
}

/**
 * The standard settings-gear silhouette. Round tooth circles fused into
 * scallops read as a flower, not a gear; 8 flat-topped teeth this close
 * together read as a saw blade. Landed on 6 teeth, a thin stroke, and low
 * protrusion past the body edge — a medium body circle with the teeth kept
 * closer to the ring rather than sticking out — chosen against an on-device
 * comparison of teeth count, stroke weight and body size (see `handoff.md`
 * §6 item 9 for the values). Same union/difference/stroke pipeline
 * throughout: body circle ∪ 6 trapezoid teeth (flat top, two softly-clipped
 * outer corners), minus the center hole, stroked rather than filled.
 */
@Composable
private fun GearIcon(tint: Color, modifier: Modifier = Modifier, dim: Dp = 22.dp) {
    Canvas(modifier.size(dim)) {
        val s = this.size.minDimension
        val center = Offset(s * 0.5f, s * 0.5f)
        val bodyRadius = s * 0.27f
        val holeRadius = s * 0.12f
        val teeth = 6

        val halfWidth = s * 0.11f
        // Overlaps well inside bodyRadius, so the tooth fuses cleanly into
        // the ring instead of pinching at the joint.
        val inner = s * 0.16f
        // Low protrusion past the body edge — teeth sit closer to the ring
        // rather than sticking out, per the "bury them a bit more" call.
        val outer = s * 0.315f
        val cornerCut = s * 0.04f

        var silhouette = Path().apply { addOval(Rect(center = center, radius = bodyRadius)) }

        repeat(teeth) { i ->
            val angle = (i * (2.0 * Math.PI / teeth)).toFloat()
            val cosA = cos(angle)
            val sinA = sin(angle)
            // Tooth built pointing "north" in local space, then each vertex
            // is rotated by hand into place — simpler and more predictable
            // here than composing a transform matrix for a boolean-op path.
            fun place(lx: Float, ly: Float) =
                Offset(center.x + lx * cosA - ly * sinA, center.y + lx * sinA + ly * cosA)

            val innerLeft = place(-halfWidth, -inner)
            val outerLeftStraight = place(-halfWidth, -(outer - cornerCut))
            val outerLeftCorner = place(-halfWidth, -outer)
            val topLeft = place(-halfWidth + cornerCut, -outer)
            val topRight = place(halfWidth - cornerCut, -outer)
            val outerRightCorner = place(halfWidth, -outer)
            val outerRightStraight = place(halfWidth, -(outer - cornerCut))
            val innerRight = place(halfWidth, -inner)

            val tooth = Path().apply {
                moveTo(innerLeft.x, innerLeft.y)
                lineTo(outerLeftStraight.x, outerLeftStraight.y)
                quadraticTo(outerLeftCorner.x, outerLeftCorner.y, topLeft.x, topLeft.y)
                lineTo(topRight.x, topRight.y)
                quadraticTo(outerRightCorner.x, outerRightCorner.y, outerRightStraight.x, outerRightStraight.y)
                lineTo(innerRight.x, innerRight.y)
                close()
            }
            val merged = Path()
            merged.op(silhouette, tooth, PathOperation.Union)
            silhouette = merged
        }

        val hole = Path().apply { addOval(Rect(center = center, radius = holeRadius)) }
        val gear = Path()
        gear.op(silhouette, hole, PathOperation.Difference)

        drawPath(
            gear,
            tint,
            style = Stroke(width = s * 0.045f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}
