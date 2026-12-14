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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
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
import com.nijika21.yourmoney.ui.components.pressable
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme
import kotlin.math.cos
import kotlin.math.sin

/**
 * Screen 01, redesigned 2026-08-09 from the account holder's own mockup
 * (`docs/design-handoff/01-home.html`).
 *
 * The hero is "Perkiraan total" — the overall wallet balance. No date/greeting
 * header sits above it; the gear icon (still Diagnostik until Pengaturan
 * exists, §6 item 9) is the only other thing sharing that row. Below the hero
 * sit Masuk and Keluar as two peer stat cards, always shown even at Rp0.
 *
 * Then two sections split by **wallet type** (§8.3, replacing the earlier
 * sumber split): Non Tunai (BCA/GoPay/OVO/ShopeePay — parsed *or* hand-logged,
 * which badge themselves `manual`) and Tunai (the Tunai wallet only). Section
 * pills stay as the design drew them. Both sections always render once any
 * transaction exists today; an empty section keeps its header/badge and shows
 * its "belum ada transaksi" line, so the layout does not jump as rows arrive
 * (§6 item 29).
 *
 * The list cards are the design's borderless 22r blocks (`shapes.cardList`,
 * `bordered = false`) — the hairline belongs between rows, never around the
 * card. Catat is opened from the raised FAB in the bottom nav (§6 item 10),
 * not a button on this screen — the design mockup's lime CTA predates the
 * nav's Catat FAB and was superseded by it (user, 2026-08-10).
 *
 * Design deltas carried over from the pre-design build, per `handoff.md` §8:
 * the gear tile is the real `GearIcon` (28dp, user-confirmed), not the mockup's
 * three-dot placeholder, and transaction rows keep their full-bleed press
 * surface rather than the design's 18px-in-set rows (that is §5 of
 * `docs/redesign-plan.md`).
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
    val shapes = YourMoneyTheme.shapes

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(horizontal = dimens.screenPadding),
    ) {
        item {
            Spacer(Modifier.height(26.dp))
            // No date/greeting header in the redesign — "Perkiraan total" is
            // the only label above the hero number, matching the mockup.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Perkiraan total",
                    style = type.heroLabel,
                    color = colors.textSecondary,
                    modifier = Modifier.weight(1f),
                )
                SettingsIconButton(onClick = onOpenDiagnostics)
            }
            Text(state.totalSaldo, style = type.displayMoney, color = colors.textPrimary)
            Spacer(Modifier.height(28.dp))
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StatCard("Masuk", state.masukHariIni, colors.masuk, Modifier.weight(1f))
                StatCard("Keluar", state.keluarHariIni, colors.keluar, Modifier.weight(1f))
            }
            // Corrections stay beside the headline pair, never inside either
            // card — that is what keeps both numbers honest (§6.3).
            state.koreksiHariIni?.let {
                Spacer(Modifier.height(dimens.gapXs))
                Text("Koreksi $it", style = type.rowMeta, color = colors.koreksi)
            }
            Spacer(Modifier.height(26.dp))
        }

        if (state.duplicateQuestions.isNotEmpty()) {
            item { SectionHeader("Mungkin transaksi ganda") }
            item {
                Spacer(Modifier.height(10.dp))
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
            item {
                Spacer(Modifier.height(10.dp))
                TxCardGroup(state.unmatched, onOpenUnmatched)
            }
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
        } else {
            item {
                SectionHeader("Non Tunai")
            }
            item {
                Spacer(Modifier.height(10.dp))
                SplitTxSection(
                    primaryRows = state.nonTunaiOtomatis,
                    secondaryRows = state.nonTunaiManual,
                    secondaryLabel = "manual",
                    secondaryPillBg = colors.pillManualBg,
                    secondaryPillTeks = colors.pillManualTeks,
                    emptyText = "Belum ada transaksi non tunai.",
                    onClick = onOpenTransaction,
                    shape = shapes.cardList,
                )
                Spacer(Modifier.height(26.dp))
            }

            item {
                SectionHeader("Tunai")
            }
            item {
                Spacer(Modifier.height(10.dp))
                SplitTxSection(
                    primaryRows = state.tunaiManual,
                    secondaryRows = state.tunaiOtomatis,
                    secondaryLabel = "otomatis",
                    secondaryPillBg = colors.pillOtomatisBg,
                    secondaryPillTeks = colors.pillOtomatisTeks,
                    emptyText = "Belum ada transaksi tunai.",
                    onClick = onOpenTransaction,
                    shape = shapes.cardList,
                )
                Spacer(Modifier.height(18.dp))
            }
        }

        item { Spacer(Modifier.height(dimens.gapL)) }
    }
}

/** Design 01's borderless Masuk/Keluar peer card: label + bare figure, no sign, no Rp. */
@Composable
private fun StatCard(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    Column(
        modifier = modifier
            .background(colors.card, YourMoneyTheme.shapes.card)
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        Text(label.uppercase(), style = type.statLabel, color = colors.textSecondary)
        Spacer(Modifier.height(9.dp))
        Text(value, style = type.statMoney, color = valueColor)
    }
}

@Composable
private fun SplitTxSection(
    primaryRows: List<TxRowUi>,
    secondaryRows: List<TxRowUi>,
    secondaryLabel: String,
    secondaryPillBg: Color,
    secondaryPillTeks: Color,
    emptyText: String,
    onClick: (String) -> Unit,
    shape: Shape = YourMoneyTheme.shapes.cardList,
) {
    if (primaryRows.isEmpty() && secondaryRows.isEmpty()) {
        CardGroup(shape = shape, bordered = false) {
            Text(
                emptyText,
                style = YourMoneyTheme.typography.body,
                color = YourMoneyTheme.colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = YourMoneyTheme.dimens.gapXl),
            )
        }
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (primaryRows.isNotEmpty()) {
            TxCardGroup(primaryRows, onClick, shape = shape, bordered = false)
        }
        if (secondaryRows.isNotEmpty()) {
            SubLabelPill(secondaryLabel, secondaryPillBg, secondaryPillTeks)
            TxCardGroup(secondaryRows, onClick, shape = shape, bordered = false)
        }
    }
}

@Composable
private fun SubLabelPill(label: String, pillBg: Color, pillTeks: Color) {
    Text(
        label,
        style = YourMoneyTheme.typography.pillLabel,
        color = pillTeks,
        modifier = Modifier
            .background(pillBg, YourMoneyTheme.shapes.chip)
            .padding(horizontal = 11.dp, vertical = 5.dp),
    )
}

/**
 * The repeated CardGroup-of-TxRow shape — same corner-rounding rule every list
 * here uses. The Non Tunai/Tunai lists are design 01's borderless 22r blocks;
 * the transient sections keep the bordered default until §5.
 */
@Composable
private fun TxCardGroup(
    rows: List<TxRowUi>,
    onClick: (String) -> Unit,
    shape: Shape = YourMoneyTheme.shapes.card,
    bordered: Boolean = true,
) {
    CardGroup(shape = shape, bordered = bordered) {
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
