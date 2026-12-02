package com.nijika21.yourmoney.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme

/**
 * A card that *contains* a set of related rows, with hairlines between them.
 *
 * Rows left loose on the background read as untidy rather than airy — they never
 * group into a list, and the eye has nothing to follow down the screen. Anything
 * that belongs together goes in one of these.
 */
@Composable
fun CardGroup(
    modifier: Modifier = Modifier,
    shape: Shape = YourMoneyTheme.shapes.card,
    /**
     * Design 01's list cards are borderless 22r blocks — the hairline belongs
     * between rows, never around the card. Other screens still use the bordered
     * default until their own redesign lands (§5 of `docs/redesign-plan.md`).
     */
    bordered: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = YourMoneyTheme.colors

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.card, shape)
            .border(YourMoneyTheme.dimens.hairline, colors.border, shape)
            // Rows inside press full-bleed on all sides — horizontally too, or
            // an interactive row's wash sits as a smaller pill inset from the
            // card's true edges instead of reaching them. Each row pads its
            // own content after its own pressable, not here.
            .clip(shape),
        content = content,
    )
}

/** Hairline between rows inside a [CardGroup]. Never above the first or below the last. */
@Composable
fun RowDivider() {
    Spacer(
        Modifier
            .fillMaxWidth()
            .height(YourMoneyTheme.dimens.hairline)
            .background(YourMoneyTheme.colors.border),
    )
}

/** A padded card for content that is not a row list — the day's headline figure. */
@Composable
fun YmCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val shape = YourMoneyTheme.shapes.card

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.card, shape)
            .border(YourMoneyTheme.dimens.hairline, colors.border, shape)
            .padding(YourMoneyTheme.dimens.cardPadding),
        verticalArrangement = Arrangement.spacedBy(YourMoneyTheme.dimens.gapXs),
        content = content,
    )
}

/**
 * Section label. Small text uses `textSecondary`, not `textMuted` — muted on the
 * near-black background is genuinely hard to read at caption size, and these are
 * the strings that say what the numbers mean.
 */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = YourMoneyTheme.typography.sectionTitle,
        color = YourMoneyTheme.colors.textSecondary,
        modifier = modifier.padding(
            top = YourMoneyTheme.dimens.gapM,
            bottom = YourMoneyTheme.dimens.gapXs,
        ),
    )
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /**
     * Design 02's Simpan is an 18r pill (`ctaLime`); every other primary button
     * keeps the app-wide 16r `button` shape until its own screen redesign lands.
     */
    shape: Shape = YourMoneyTheme.shapes.button,
) {
    val colors = YourMoneyTheme.colors

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = YourMoneyTheme.dimens.touchTarget)
            // Ink, not lime: the fill is already lime, so the press has to read as
            // a darkening or it reads as nothing at all.
            .pressable(
                enabled = enabled,
                shape = shape,
                fill = if (enabled) colors.accentLime else colors.cardElevated,
                press = colors.accentLimeInk,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = YourMoneyTheme.typography.button,
            // Ink on lime. Greying the label instead of the fill would be
            // unreadable, so the fill carries the disabled state.
            color = if (enabled) colors.accentLimeInk else colors.textSecondary,
        )
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    // Unspecified defaults to the neutral outline every other caller wants;
    // a destructive trigger like "Hapus transaksi" overrides both to danger red.
    borderColor: Color = Color.Unspecified,
    textColor: Color = Color.Unspecified,
) {
    val colors = YourMoneyTheme.colors
    val shape = YourMoneyTheme.shapes.button
    val border = if (borderColor.isSpecified) borderColor else colors.borderStrong
    val text2 = if (textColor.isSpecified) textColor else colors.textPrimary

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = YourMoneyTheme.dimens.touchTarget)
            .pressable(
                shape = shape,
                fill = colors.card,
                border = border,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = YourMoneyTheme.typography.button, color = text2)
    }
}

/** Confirms something destructive. Never the lime button — that one means "save". */
@Composable
fun DangerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = YourMoneyTheme.dimens.touchTarget)
            .pressable(
                shape = YourMoneyTheme.shapes.button,
                fill = colors.danger,
                press = colors.accentLimeInk,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = YourMoneyTheme.typography.button,
            // The danger red is light, so it takes dark ink like the lime does.
            color = colors.accentLimeInk,
        )
    }
}

/**
 * The one "you have unsaved work" prompt, shared by Catat and the transaction
 * edit sheet so leaving either screen asks the same question the same way.
 *
 * Deliberately offers no "save" branch. Both callers already carry a visible
 * save button of their own, so a dialog that also saved would be a second,
 * differently-worded route to the same thing — the prompt's only job is to
 * stop an accidental exit from throwing work away.
 */
@Composable
fun BuangPerubahanDialog(
    onBuang: () -> Unit,
    onKembali: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val dimens = YourMoneyTheme.dimens

    AlertDialog(
        // A scrim tap or a back press is an accident, not a decision — both
        // return to editing rather than discarding.
        onDismissRequest = onKembali,
        containerColor = colors.surface,
        shape = YourMoneyTheme.shapes.sheet,
        title = {
            Text(
                "Buang perubahan ini?",
                style = YourMoneyTheme.typography.screenTitle,
                color = colors.textPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(dimens.gapM)) {
                DangerButton(text = "Ya, buang", onClick = onBuang)
                SecondaryButton(text = "Edit kembali", onClick = onKembali)
            }
        },
        confirmButton = {},
    )
}

/** Low-weight text action. For things that must be reachable but not prominent. */
@Composable
fun TextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = YourMoneyTheme.typography.label,
        color = YourMoneyTheme.colors.textSecondary,
        modifier = modifier
            .heightIn(min = YourMoneyTheme.dimens.touchTarget)
            // No background of its own, so the wash *is* the affordance — it needs
            // a rounded shape or it flashes as a bare rectangle behind the label.
            .pressable(shape = YourMoneyTheme.shapes.cardSmall, onClick = onClick)
            .padding(
                horizontal = YourMoneyTheme.dimens.gapS,
                vertical = YourMoneyTheme.dimens.gapM,
            ),
    )
}

/**
 * Two-or-more mutually exclusive options inside one track.
 *
 * A shared track is what makes them read as *one choice with two answers*. Free
 * standing pills with a 999dp radius collapse into circles as soon as the label
 * is short, which is exactly what "Keluar" and "Masuk" did.
 *
 * Screen 02's Tunai/Non-Tunai track, styled after design 02/02b: the track is
 * plain `card` behind a neutral `cardElevated` pill on the chosen side — a
 * selection, not an accent. Where a control needs per-option money colors
 * (Keluar/Masuk), Catat owns a private `Minitrack` of its own instead; this
 * stays accent-neutral.
 */
@Composable
fun SegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val density = LocalDensity.current
    // Each pill's own measured bounds, in the track's coordinate space — real
    // positions rather than assumed equal widths, so the thumb slides to
    // wherever a pill actually landed even if labels aren't the same length.
    val pillBounds = remember(options.size) { mutableStateListOf<Rect?>().apply { addAll(List(options.size) { null }) } }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.card, YourMoneyTheme.shapes.segmentTrack)
            .padding(5.dp),
    ) {
        // The one surface that moves — before, each pill crossfaded its own
        // background in place, which read as recolouring rather than sliding.
        pillBounds.getOrNull(selectedIndex)?.let { target ->
            val x by animateDpAsState(with(density) { target.left.toDp() }, tween(220), label = "segmentThumbX")
            val width by animateDpAsState(with(density) { target.width.toDp() }, tween(220), label = "segmentThumbWidth")
            val height by animateDpAsState(with(density) { target.height.toDp() }, tween(220), label = "segmentThumbHeight")
            Box(
                Modifier
                    .offset(x = x)
                    .size(width = width, height = height)
                    .background(colors.cardElevated, YourMoneyTheme.shapes.segmentPill),
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            options.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                // Crossfaded rather than snapped, so the eye can follow which side
                // took the selection instead of just noticing the colour is elsewhere.
                val ink by animateColorAsState(
                    targetValue = if (selected) colors.textPrimary else colors.textSecondary,
                    animationSpec = tween(durationMillis = 180),
                    label = "segmentInk",
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 40.dp)
                        .onGloballyPositioned { pillBounds[index] = it.boundsInParent() }
                        .pressable(
                            shape = YourMoneyTheme.shapes.segmentPill,
                            // The thumb already shows the selected side; a tap only
                            // needs its own light flash on top, never a fill of its
                            // own — that would double up with the thumb underneath.
                            press = if (selected) colors.textPrimary else colors.cardElevated,
                        ) { onSelect(index) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        style = YourMoneyTheme.typography.segment.copy(
                            fontWeight = if (selected) FontWeight.W700 else FontWeight.W600,
                        ),
                        color = ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * A bottom bar holding the screen's primary action, pinned above the navigation
 * bar. Primary actions live here rather than mid-screen: on a 6.7" phone the top
 * two thirds are out of thumb reach one-handed, and this app gets used standing
 * up at a counter.
 */
@Composable
fun BottomActionBar(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val dimens = YourMoneyTheme.dimens

    Column(modifier.fillMaxWidth().background(colors.background)) {
        RowDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = dimens.screenPadding, vertical = dimens.gapM),
            horizontalArrangement = Arrangement.spacedBy(dimens.gapM),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/** Screen title with an optional low-weight action on the right. */
@Composable
fun ScreenHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = type.screenTitle, color = colors.textPrimary)
            subtitle?.let {
                Text(it, style = type.rowMeta, color = colors.textSecondary)
            }
        }
        action?.invoke()
    }
}

/** Centred, quiet, and short. An empty day is normal, not an error. */
@Composable
fun EmptyState(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = YourMoneyTheme.typography.body,
        color = YourMoneyTheme.colors.textSecondary,
        textAlign = TextAlign.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = YourMoneyTheme.dimens.gapXl),
    )
}
