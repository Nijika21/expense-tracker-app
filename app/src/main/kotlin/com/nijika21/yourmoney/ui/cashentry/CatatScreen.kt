package com.nijika21.yourmoney.ui.cashentry

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.ui.components.BottomActionBar
import com.nijika21.yourmoney.ui.components.BuangPerubahanDialog
import com.nijika21.yourmoney.ui.components.CardGroup
import com.nijika21.yourmoney.ui.components.PrimaryButton
import com.nijika21.yourmoney.ui.components.RowDivider
import com.nijika21.yourmoney.ui.components.RupiahGroupingTransformation
import com.nijika21.yourmoney.ui.components.SegmentedControl
import com.nijika21.yourmoney.ui.components.pressable
import com.nijika21.yourmoney.ui.components.rowPressable
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme
import java.time.LocalDate

/**
 * Screen 02, redesigned against `02-catat.html` / `02b-catat-nontunai.html`.
 * Top to bottom:
 *
 * 1. `Tutup` · `Catat` centered · 36dp spacer — the design's own header, not
 *    the shared `ScreenHeader`.
 * 2. Tunai / Non-Tunai — which wallet this entry is for, cash vs. everything
 *    else. A neutral `SegmentedControl`: the track is plain `card`, the chosen
 *    side a `cardElevated` pill. Non-Tunai is *not* a transfer form (flagged
 *    design decision, session plan): it's the same plain hand-logged entry as
 *    Tunai, just against a picked wallet instead of the fixed cash one — a
 *    missed notification recorded by hand, still against one wallet.
 * 3. The amount (`NominalField`): NOMINAL label, bare grouped digits, lime
 *    underline — a real text field on Android's own numeric keyboard, not
 *    the hand-drawn `AmountField`/`Keypad` pair (kept in `ui/components`,
 *    unused for now rather than deleted, in case a future session needs
 *    them again).
 * 4. The details card: Keluar/Masuk as its own private `Minitrack` (dimmer
 *    track, coral/green fill — visually distinct from the neutral Tunai/
 *    Non-Tunai track above it), then Dompet (Non-Tunai only), the collapsed
 *    Jam row, Keterangan (required), and Catatan (optional — present here
 *    too now, not only in the later edit sheet).
 * 5. Simpan, pinned.
 *
 * `PINDAH_DOMPET` has no button anywhere in this list on purpose — it's only
 * ever set by Home's unmatched-transfer nudge seeding this screen directly
 * ([CatatViewModel]'s `unmatchedId` path). When that's how the screen was
 * opened, the Tunai/Non-Tunai and Keluar/Masuk tracks are replaced by a plain
 * "Pindah dompet" label and the Dari/Ke rows take over the details card —
 * letting either track stay interactive here would let a stray tap quietly
 * turn a transfer correction into an ordinary entry mid-fill.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CatatScreen(
    state: CatatUiState,
    onNominal: (String) -> Unit,
    onBiayaAdmin: (String) -> Unit,
    onJenis: (Jenis) -> Unit,
    onKeterangan: (String) -> Unit,
    onCatatan: (String) -> Unit,
    onTanggal: (LocalDate) -> Unit,
    onWaktu: (Int?) -> Unit,
    onWallet: (String) -> Unit,
    onWalletTujuan: (String) -> Unit,
    onSimpan: () -> Unit,
    onBatal: () -> Unit,
    onBuangDraft: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens

    val pindah = state.jenis == Jenis.PINDAH_DOMPET
    // Local, not saved-state: which tab is showing. Losing this on rotation
    // just reopens on Tunai, which is the default anyway — not worth ferrying
    // through SavedStateHandle for a value that never affects what gets saved.
    var nonTunai by remember { mutableStateOf(state.walletId != null && state.walletId != WalletIds.TUNAI) }

    var pilihDompet by remember { mutableStateOf(false) }
    var pilihDompetTujuan by remember { mutableStateOf(false) }
    var pilihTanggal by remember { mutableStateOf(false) }

    // Only Catatan needs its focus hoisted — its own placeholder hides the
    // moment it's focused, same rule as the detail sheet's note field.
    var catatanFocused by remember { mutableStateOf(false) }
    // Nominal's IME "Next" jumps straight here — real text fields keep the
    // same keyboard open across the hop, unlike a tap on a separate control.
    val keteranganFocusRequester = remember { FocusRequester() }

    val keyboard = LocalSoftwareKeyboardController.current
    // The form and the IME must leave together. Pop the route while the note
    // field was focused and the keyboard slides shut a beat *later*, reflowing
    // Keypad+Simpan upward as it goes — a "$8.1 stutter" that reads as two
    // screens leaving. Hide first, on every exit: Tutup, Simpan, and the
    // system back (which can only be caught as the composable disposing).
    DisposableEffect(Unit) {
        onDispose { keyboard?.hide() }
    }

    // Leaving a half-written entry used to lose it silently. Both ways out —
    // Tutup and the system back gesture — now run through the same check.
    var mintaBuang by remember { mutableStateOf(false) }
    val keluar = {
        keyboard?.hide()
        if (state.dirty) mintaBuang = true else onBatal()
    }
    // Only intercepted while there is something to lose; a clean form keeps
    // the ordinary pop, so back never feels heavier than it should.
    BackHandler(enabled = state.dirty) {
        keyboard?.hide()
        mintaBuang = true
    }

    if (mintaBuang) {
        BuangPerubahanDialog(
            onBuang = {
                mintaBuang = false
                onBuangDraft()
                onBatal()
            },
            onKembali = { mintaBuang = false },
        )
    }

    // Two keyboards must never be on screen at once. When a note is being typed
    // the system IME owns the bottom of the screen, so the keypad steps aside.
    // It stays aside through the save-pop too — menyimpan holds it hidden for
    // the instant between "Menyimpan…" and the route leaving.
    val mengetik = WindowInsets.isImeVisible || state.menyimpan

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .imePadding(),
    ) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            // Bring-into-view scrolls the *minimum* distance needed to show a
            // focused field — with no slack after it, the last field in the
            // card lands flush against the keyboard with zero breathing room
            // (reported: Keterangan's input visibly cropped against a real
            // keyboard's taller suggestion-bar layout; the shorter emulator
            // keyboard hid this). Only added while the IME is actually up, so
            // the normal (non-typing) scroll extent is unchanged.
            contentPadding = PaddingValues(
                start = dimens.screenPadding,
                end = dimens.screenPadding,
                bottom = if (mengetik) dimens.gapXl * 3 else 0.dp,
            ),
        ) {
            item {
                Spacer(Modifier.height(dimens.gapM))
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Tutup",
                        style = type.label.copy(fontWeight = FontWeight.W600),
                        color = colors.textSecondary,
                        modifier = Modifier
                            .heightIn(min = dimens.touchTarget)
                            .pressable(shape = YourMoneyTheme.shapes.cardSmall, onClick = keluar)
                            .padding(horizontal = dimens.gapS),
                    )
                    Text(
                        "Catat",
                        style = type.label.copy(fontWeight = FontWeight.W700),
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(36.dp))
                }
            }

            item {
                Spacer(Modifier.height(dimens.gapXl))
            }

            if (pindah) {
                item {
                    Text("Pindah dompet", style = type.rowTitle, color = colors.textSecondary)
                }
                item {
                    Spacer(Modifier.height(dimens.gapM))
                }
            } else {
                item {
                    SegmentedControl(
                        options = listOf("Tunai", "Non-Tunai"),
                        selectedIndex = if (nonTunai) 1 else 0,
                        onSelect = { index ->
                            if (index == 0) {
                                nonTunai = false
                                onWallet(WalletIds.TUNAI)
                            } else {
                                nonTunai = true
                                // Non-Tunai always needs *a* wallet picked; if the form
                                // still points at Tunai (the default), jump to the
                                // first real wallet so the row isn't left on "—" —
                                // the Dompet row is still one tap away to change it.
                                if (state.walletId == null || state.walletId == WalletIds.TUNAI) {
                                    state.wallets.firstOrNull { it.id != WalletIds.TUNAI }
                                        ?.let { onWallet(it.id) }
                                }
                            }
                        },
                    )
                }
                if (nonTunai) {
                    item {
                        Spacer(Modifier.height(dimens.gapM))
                        NonTunaiHint()
                    }
                }
            }

            item {
                Spacer(Modifier.height(dimens.gapL))
            }

            item {
                NominalField(
                    digits = state.nominalText,
                    onDigitsChange = onNominal,
                    onNext = { keteranganFocusRequester.requestFocus() },
                )
            }

            item {
                Spacer(Modifier.height(dimens.gapL))
            }

            item {
                CardGroup(bordered = false) {
                    if (!pindah) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                        ) {
                            Minitrack(
                                options = listOf("Keluar", "Masuk"),
                                selectedIndex = if (state.jenis == Jenis.MASUK) 1 else 0,
                                onSelect = { onJenis(if (it == 1) Jenis.MASUK else Jenis.KELUAR) },
                            )
                        }
                        RowDivider()
                    }
                    if (pindah) {
                        TapRow(
                            // "Dari" once a destination exists to be "Ke" — otherwise the
                            // two rows read as an unlabelled pair with no way to tell
                            // which wallet is which.
                            label = "Dari",
                            value = state.wallets.firstOrNull { it.id == state.walletId }?.nama ?: "—",
                            onClick = { pilihDompet = true },
                            shape = YourMoneyTheme.shapes.cardTop,
                        )
                        RowDivider()
                        TapRow(
                            label = "Ke",
                            value = state.wallets.firstOrNull { it.id == state.walletTujuanId }
                                ?.nama ?: "Pilih dompet",
                            onClick = { pilihDompetTujuan = true },
                        )
                        RowDivider()
                    } else if (nonTunai) {
                        TapRow(
                            label = "Dompet",
                            value = state.wallets.firstOrNull { it.id == state.walletId }?.nama ?: "—",
                            onClick = { pilihDompet = true },
                        )
                        RowDivider()
                    }
                    // Tanggal and Waktu collapse into this one "Jam" row; tapping it
                    // opens the single wheel sheet (§8.2) with both, instead of the
                    // old two-dialog date-then-time chain.
                    TapRow(
                        label = "Jam",
                        value = state.jamRingkas,
                        onClick = { pilihTanggal = true },
                    )
                    RowDivider()
                    FieldRow(
                        label = "Keterangan",
                        value = state.keterangan,
                        placeholder = "kopi, parkir, …",
                        onValueChange = onKeterangan,
                        focusRequester = keteranganFocusRequester,
                    )
                    if (nonTunai || (pindah && state.walletId != WalletIds.TUNAI)) {
                        RowDivider()
                        BiayaFieldRow(
                            label = "Biaya / Pajak",
                            digits = state.biayaAdminText,
                            onDigitsChange = onBiayaAdmin,
                        )
                    }
                }
            }

            item {
                Spacer(Modifier.height(dimens.gapM))
            }

            item {
                // Its own bordered box, matching the edit sheet's Catatan
                // (`TransactionSheet.kt`) — the tiny single-line `FieldRow` it
                // used to share with Keterangan read as a second Keterangan,
                // not a note field.
                CatatanBox(
                    value = state.catatan,
                    onValueChange = onCatatan,
                    focused = catatanFocused,
                    onFocusChanged = { catatanFocused = it },
                )
            }

            item {
                Spacer(Modifier.height(dimens.gapM))
            }
        }

        BottomActionBar {
            PrimaryButton(
                text = if (state.menyimpan) "Menyimpan…" else "Simpan",
                onClick = {
                    keyboard?.hide()
                    onSimpan()
                },
                enabled = state.bisaSimpan,
                modifier = Modifier.weight(1f),
                shape = YourMoneyTheme.shapes.ctaLime,
            )
        }
    }

    if (pilihDompet) {
        WalletPicker(
            // The Non-Tunai picker never offers Tunai back — that's what the
            // top segment is for, and offering it here would just be a second,
            // redundant way to flip tabs without actually flipping the tab.
            wallets = if (pindah) state.wallets else state.wallets.filterNot { it.id == WalletIds.TUNAI },
            selectedId = state.walletId,
            onPick = {
                onWallet(it)
                pilihDompet = false
            },
            onDismiss = { pilihDompet = false },
        )
    }

    if (pilihDompetTujuan) {
        WalletPicker(
            // The source wallet is never a valid destination — a transfer to
            // itself moves nothing, and `bisaSimpan` would refuse it anyway.
            wallets = state.wallets.filterNot { it.id == state.walletId },
            selectedId = state.walletTujuanId,
            onPick = {
                onWalletTujuan(it)
                pilihDompetTujuan = false
            },
            onDismiss = { pilihDompetTujuan = false },
        )
    }

    if (pilihTanggal) {
        WaktuTanggalSheet(
            initialEpochDay = state.tanggalEpochDay,
            initialMenit = state.waktuMenit,
            onConfirm = { date, menit ->
                onTanggal(date)
                onWaktu(menit)
                // Confirming has to close the sheet too — without this the
                // pick was applied but the sheet stayed open, so Otomatis and
                // Pilih both read as dead buttons. The edit sheet's own copy
                // of this call always did close; only Catat's didn't.
                pilihTanggal = false
            },
            onDismiss = { pilihTanggal = false },
        )
    }
}

/** Dark ink pair for the Keluar/Masuk track's selected side — same shape as
 * [YourMoneyColors.accentLimeInk] (very dark, same hue as the bright fill) but
 * scoped here rather than in the shared palette, since nothing else uses them. */
private val KeluarInk = Color(0xFF310D0C) // oklch(22% 0.06 25) — exact, from the mockup
private val MasukInk = Color(0xFF002712) // oklch(24% 0.06 155) — derived, same L/C ratio as KeluarInk

/** Non-Tunai's one-line reminder of what this tab is for — absent from Tunai.
 * Design 02b draws it amber-on-dark-amber with a leading dot, so a missed
 * notification reads as a helpful explainer, not as a warning. */
@Composable
private fun NonTunaiHint() {
    val colors = YourMoneyTheme.colors
    val dimens = YourMoneyTheme.dimens

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.hintNonTunaiBg, YourMoneyTheme.shapes.segmentTrack)
            .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(7.dp)
                .height(7.dp)
                .background(colors.hintNonTunaiTeks, RoundedCornerShape(50)),
        )
        Spacer(Modifier.width(dimens.gapS))
        Text(
            "Untuk transaksi yang tidak terdeteksi otomatis",
            style = YourMoneyTheme.typography.caption,
            color = colors.hintNonTunaiTeks,
        )
    }
}

/**
 * Keluar/Masuk — Catat's money-semantic track, per design 02/02b. The Tunai/
 * Non-Tunai control above stays a neutral selection ([SegmentedControl]); this
 * one sits flush on the details card's own `minitrack`-coloured surface, and
 * each side paints its money color when picked, so the track itself previews
 * what choosing it means. Private here because nothing else needs per-side
 * colored tracks.
 */
@Composable
private fun Minitrack(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val selectedFill = listOf(colors.keluar, colors.masuk)
    val selectedInk = listOf(KeluarInk, MasukInk)
    val density = LocalDensity.current
    // Real measured bounds per side, not assumed equal widths — same technique
    // as `SegmentedControl`'s thumb, kept as its own copy here since this
    // track's thumb also has to crossfade colour (coral to green) as it
    // slides, which the neutral `SegmentedControl` thumb never needs to.
    val pillBounds = remember(options.size) { mutableStateListOf<Rect?>().apply { addAll(List(options.size) { null }) } }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.minitrack, YourMoneyTheme.shapes.minitrack)
            .padding(4.dp),
    ) {
        pillBounds.getOrNull(selectedIndex)?.let { target ->
            val x by animateDpAsState(with(density) { target.left.toDp() }, tween(220), label = "minitrackThumbX")
            val width by animateDpAsState(with(density) { target.width.toDp() }, tween(220), label = "minitrackThumbWidth")
            val height by animateDpAsState(with(density) { target.height.toDp() }, tween(220), label = "minitrackThumbHeight")
            val fill by animateColorAsState(
                targetValue = selectedFill[selectedIndex],
                animationSpec = tween(durationMillis = 220),
                label = "minitrackThumbFill",
            )
            Box(
                Modifier
                    .offset(x = x)
                    .size(width = width, height = height)
                    .background(fill, RoundedCornerShape(11.dp)),
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                val ink by animateColorAsState(
                    targetValue = if (selected) selectedInk[index] else colors.textSecondary,
                    animationSpec = tween(durationMillis = 180),
                    label = "minitrackInk",
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 40.dp)
                        .onGloballyPositioned { pillBounds[index] = it.boundsInParent() }
                        .pressable(
                            shape = RoundedCornerShape(11.dp),
                            // The thumb underneath already carries the selected
                            // side's fill; a tap only needs its own ink flash.
                            press = if (selected) selectedInk[index] else selectedFill[index],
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WalletPicker(
    wallets: List<WalletChoice>,
    selectedId: String?,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val dimens = YourMoneyTheme.dimens

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = YourMoneyTheme.shapes.sheet,
    ) {
        Column(Modifier.padding(horizontal = dimens.screenPadding)) {
            Text(
                "Dompet",
                style = YourMoneyTheme.typography.screenTitle,
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(dimens.gapM))
            wallets.forEach { wallet ->
                val selected = wallet.id == selectedId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .rowPressable(shape = YourMoneyTheme.shapes.cardSmall) { onPick(wallet.id) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        wallet.nama,
                        style = YourMoneyTheme.typography.rowTitle,
                        color = if (selected) colors.accentLime else colors.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    if (selected) {
                        Text(
                            "dipakai",
                            style = YourMoneyTheme.typography.caption,
                            color = colors.accentLime,
                        )
                    }
                }
            }
            Spacer(Modifier.height(dimens.gapXl))
        }
    }
}

/**
 * Label left, current value right, opens something on tap. [shape] matches
 * whichever corners of the card group this row actually touches — the top
 * row (Dompet) and bottom row (Waktu) round, the rows between stay square.
 * No shrink on press either way: fixed dividers sit right against these rows.
 */
@Composable
private fun TapRow(
    label: String,
    value: String,
    onClick: () -> Unit,
    shape: Shape = RectangleShape,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .pressable(shape = shape, scaleDown = 1f, onClick = onClick)
            .padding(horizontal = YourMoneyTheme.dimens.cardPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = type.label, color = colors.textSecondary)
        Spacer(Modifier.weight(1f))
        Text(
            value,
            style = type.label.copy(fontWeight = FontWeight.W600),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * An empty value renders as faint placeholder text rather than a filled value, so
 * an unused note never looks like data (§6.8).
 */
@Composable
private fun FieldRow(
    label: String,
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    onFocusChanged: (Boolean) -> Unit = {},
    focusRequester: FocusRequester? = null,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    // Same rule as the detail sheet's note field: the hint is about an empty
    // field, not empty text, so it clears on tap rather than on first keystroke.
    var focused by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = YourMoneyTheme.dimens.cardPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = type.label, color = colors.textSecondary)
        Spacer(Modifier.weight(1f))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle = type.label.copy(
                fontWeight = FontWeight.W600,
                color = colors.textPrimary,
                textAlign = TextAlign.End,
            ),
            cursorBrush = SolidColor(colors.accentLime),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            decorationBox = { inner ->
                if (value.isEmpty() && !focused) {
                    Text(
                        placeholder,
                        style = type.label.copy(
                            fontWeight = FontWeight.W600,
                            color = colors.textMuted,
                            textAlign = TextAlign.End,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                inner()
            },
            modifier = Modifier
                .weight(2f)
                .let { if (focusRequester != null) it.focusRequester(focusRequester) else it }
                .onFocusChanged {
                    focused = it.isFocused
                    onFocusChanged(it.isFocused)
                },
        )
    }
}

@Composable
private fun BiayaFieldRow(
    label: String,
    digits: String,
    onDigitsChange: (String) -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    var focused by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = YourMoneyTheme.dimens.cardPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = type.label, color = colors.textSecondary)
        Spacer(Modifier.weight(1f))
        BasicTextField(
            value = digits,
            onValueChange = onDigitsChange,
            textStyle = type.label.copy(
                fontWeight = FontWeight.W600,
                color = if (digits.isEmpty()) colors.textMuted else colors.textPrimary,
                textAlign = TextAlign.End,
            ),
            cursorBrush = SolidColor(colors.accentLime),
            singleLine = true,
            visualTransformation = RupiahGroupingTransformation,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done,
            ),
            decorationBox = { inner ->
                if (digits.isEmpty() && !focused) {
                    Text(
                        "0 (opsional)",
                        style = type.label.copy(
                            fontWeight = FontWeight.W600,
                            color = colors.textMuted,
                            textAlign = TextAlign.End,
                        ),
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    inner()
                }
            },
            modifier = Modifier
                .weight(2f)
                .onFocusChanged { focused = it.isFocused },
        )
    }
}

/**
 * Catat's Catatan — a proper bordered multi-line box, same shape as the
 * detail sheet's own Catatan (`TransactionSheet.kt`'s `TransactionDetail`),
 * so it reads as a note field rather than a second Keterangan. Focus is
 * hoisted since the placeholder ("opsional") needs to hide the moment the
 * field is focused, not just once it holds text.
 */
@Composable
private fun CatatanBox(
    value: String,
    onValueChange: (String) -> Unit,
    focused: Boolean,
    onFocusChanged: (Boolean) -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens

    Column {
        Text("Catatan", style = type.label, color = colors.textSecondary)
        Spacer(Modifier.height(dimens.gapS))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle = type.body.copy(color = colors.textPrimary),
            cursorBrush = SolidColor(colors.accentLime),
            decorationBox = { inner ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(colors.card, YourMoneyTheme.shapes.field)
                        .border(dimens.hairline, colors.border, YourMoneyTheme.shapes.field)
                        .padding(dimens.cardPadding),
                ) {
                    if (value.isEmpty() && !focused) {
                        Text("opsional", style = type.body, color = colors.textMuted)
                    }
                    inner()
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .onFocusChanged { onFocusChanged(it.isFocused) },
        )
    }
}

/**
 * The amount, on Android's own numeric keyboard rather than the hand-drawn
 * `AmountField`/`Keypad` pair (`ui/components/AmountField.kt`, `Keypad.kt`)
 * that screen 02 used until this pass — kept as-is, just unused, in case a
 * future session wants them back. [RupiahGroupingTransformation] reuses
 * [RupiahOffsets]' own tested offset arithmetic as the field's
 * [OffsetMapping], so the native cursor and IME stay in sync across the
 * `205.000` grouping the same way [AmountField]'s hand-drawn caret did — the
 * system now owns tap-to-position and backspace-at-cursor instead of this
 * screen re-implementing them.
 */
@Composable
private fun NominalField(
    digits: String,
    onDigitsChange: (String) -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val empty = digits.isEmpty()

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "NOMINAL",
            style = type.heroLabel.copy(letterSpacing = 0.06f.sp),
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(14.dp))
        BasicTextField(
            value = digits,
            onValueChange = onDigitsChange,
            textStyle = type.catatMoney.copy(
                color = if (empty) colors.textMuted else colors.textPrimary,
                textAlign = TextAlign.Center,
            ),
            singleLine = true,
            cursorBrush = SolidColor(colors.accentLime),
            visualTransformation = RupiahGroupingTransformation,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { onNext() }),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
        Box(
            Modifier
                .width(150.dp)
                .height(2.dp)
                .background(colors.accentLime, RoundedCornerShape(2.dp)),
        )
    }
}
