package com.nijika21.yourmoney.ui.cashentry

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nijika21.yourmoney.ui.components.PrimaryButton
import com.nijika21.yourmoney.ui.components.SecondaryButton
import com.nijika21.yourmoney.ui.components.pressable
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The single date-and-time sheet behind the "Jam" row (§8.2). Replaces the old
 * `DatePickerDialog` → `TimePickerDialog` chain — one integrated form instead of
 * two separate dialogs, time-first: **Jam → Menit** snap wheels on top,
 * **Tanggal/Bulan/Tahun** beneath, and one `Pilih` confirming both at once.
 *
 * Because every child is built from `YourMoneyTheme` tokens there is no longer
 * a Material `colorScheme` boundary to scope — the picker forms that used
 * `MaterialTheme` here are gone, along with the theme-scoping trick.
 *
 * The old dialogs ran in exactly one screen (Catat), so nothing else changed
 * when this replaced them; the edit sheet (§8.4) reuses this same surface for
 * its Waktu row instead of being handed a second picker of its own.
 *
 * `onConfirm(date, menit)` — `menit == null` is "Otomatis": the date the wheels
 * settled on, with the actual save instant as the time (§6 item 10). Picking a
 * time manually returns a non-null `menit`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WaktuTanggalSheet(
    initialEpochDay: Long,
    initialMenit: Int?,
    onConfirm: (LocalDate, Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = YourMoneyTheme.colors
    val dimens = YourMoneyTheme.dimens
    val type = YourMoneyTheme.typography

    val initialDate = LocalDate.ofEpochDay(initialEpochDay)
    // While "Otomatis" (menit == null) the wheels show the live wall-clock, same
    // as the collapsed Jam row does — not midnight, and not when the sheet opened.
    val fallback = LocalTime.now()
    val startMenit = initialMenit ?: (fallback.hour * 60 + fallback.minute)

    var jam by remember { mutableIntStateOf(startMenit / 60) }
    var menitPicked by remember { mutableIntStateOf(startMenit % 60) }
    var tanggalPicked by remember { mutableIntStateOf(initialDate.dayOfMonth) }
    var bulanPicked by remember { mutableIntStateOf(initialDate.monthValue) }
    var tahunPicked by remember { mutableIntStateOf(initialDate.year) }

    // 21 years of scroll: back-fill is what this screen is for (a late-recorded
    // cash expense), forward is the upcoming-transaction window §8.3 opens.
    val years = remember(initialDate) { (initialDate.year - 15..initialDate.year + 5).toList() }

    // Ticks once a minute so a group that opened matching "now" keeps matching
    // it — an untouched Waktu group reading 15:31 must become 15:32 on its own
    // a minute later, not sit frozen at whatever moment the sheet opened.
    var liveNow by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            val now = LocalDateTime.now()
            liveNow = now
            delay(60_000L - (now.second * 1_000L + now.nano / 1_000_000L))
        }
    }

    // Dirty-tracking is grouped, not per-wheel: Jam+Menit share one touched
    // state and one colour, Tanggal+Bulan+Tahun share another. Changing either
    // field in a group turns every wheel in that group green together;
    // reverting both/all the way back turns the whole group gray together.
    val openingJam = remember { jam }
    val openingMenit = remember { menitPicked }
    // Decided once, from whether the group opened already matching the clock —
    // a fresh Catat entry opens synced (so Waktu tracks live and ticks forward
    // while untouched); editing a transaction from three days ago does not
    // (so it behaves as a plain "changed from what this was" comparison, and
    // never jumps to today just because it's untouched).
    val timeTracksLive = remember { openingJam == liveNow.hour && openingMenit == liveNow.minute }
    var timeTouched by remember { mutableStateOf(false) }
    val timeChanged = if (timeTracksLive) {
        timeTouched && (jam != liveNow.hour || menitPicked != liveNow.minute)
    } else {
        jam != openingJam || menitPicked != openingMenit
    }

    val openingTanggal = remember { tanggalPicked }
    val openingBulan = remember { bulanPicked }
    val openingTahun = remember { tahunPicked }
    val dateTracksLive = remember {
        openingTanggal == liveNow.dayOfMonth && openingBulan == liveNow.monthValue && openingTahun == liveNow.year
    }
    var dateTouched by remember { mutableStateOf(false) }
    val dateChanged = if (dateTracksLive) {
        dateTouched && (tanggalPicked != liveNow.dayOfMonth || bulanPicked != liveNow.monthValue || tahunPicked != liveNow.year)
    } else {
        tanggalPicked != openingTanggal || bulanPicked != openingBulan || tahunPicked != openingTahun
    }

    fun resolvedTanggal(): LocalDate {
        val aman = tanggalPicked.coerceAtMost(LocalDate.of(tahunPicked, bulanPicked, 1).lengthOfMonth())
        return LocalDate.of(tahunPicked, bulanPicked, aman)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = YourMoneyTheme.shapes.sheet,
        // Without this the sheet opens *partially* expanded — a half-screen
        // anchor that cut Otomatis/Pilih off below the fold no matter how short
        // the wheels were made, which is what forced the "two phases, scroll to
        // find the buttons" flow. Skipping straight to expanded lets the sheet
        // size to its own content, so the whole form arrives at once.
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                // A no-op safety net, not how the buttons are meant to be
                // reached — the wheel/spacer sizing below is tuned so the
                // title, both wheel rows and the button row already fit one
                // screen outright. Kept only in case some screen shorter than
                // any device this project targets ever needs it.
                .verticalScroll(rememberScrollState())
                .padding(horizontal = dimens.screenPadding)
                .navigationBarsPadding(),
        ) {
            Text("Waktu transaksi", style = type.screenTitle, color = colors.textPrimary)
            Spacer(Modifier.height(dimens.gapS))

            WheelLabel("Waktu")
            Row(horizontalArrangement = Arrangement.spacedBy(dimens.gapM)) {
                Wheel(
                    values = (0 until 24).map { "%02d".format(it) },
                    initial = jam,
                    liveIndex = liveNow.hour,
                    tracksLive = timeTracksLive,
                    touched = timeTouched,
                    onTouched = { timeTouched = true },
                    changed = timeChanged,
                    onSelect = { jam = it },
                    modifier = Modifier.weight(1f),
                )
                Wheel(
                    values = (0 until 60).map { "%02d".format(it) },
                    initial = menitPicked,
                    liveIndex = liveNow.minute,
                    tracksLive = timeTracksLive,
                    touched = timeTouched,
                    onTouched = { timeTouched = true },
                    changed = timeChanged,
                    onSelect = { menitPicked = it },
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(dimens.gapM))

            WheelLabel("Tanggal")
            Row(horizontalArrangement = Arrangement.spacedBy(dimens.gapM)) {
                Wheel(
                    values = (1..31).map { it.toString() },
                    initial = tanggalPicked - 1,
                    liveIndex = liveNow.dayOfMonth - 1,
                    tracksLive = dateTracksLive,
                    touched = dateTouched,
                    onTouched = { dateTouched = true },
                    changed = dateChanged,
                    onSelect = { tanggalPicked = it + 1 },
                    modifier = Modifier.weight(1f),
                )
                Wheel(
                    values = BULAN_PENDEK,
                    initial = bulanPicked - 1,
                    liveIndex = liveNow.monthValue - 1,
                    tracksLive = dateTracksLive,
                    touched = dateTouched,
                    onTouched = { dateTouched = true },
                    changed = dateChanged,
                    onSelect = { bulanPicked = it + 1 },
                    modifier = Modifier.weight(1.2f),
                )
                Wheel(
                    values = years.map { it.toString() },
                    initial = years.indexOf(tahunPicked).coerceAtLeast(0),
                    liveIndex = years.indexOf(liveNow.year).coerceAtLeast(0),
                    tracksLive = dateTracksLive,
                    touched = dateTouched,
                    onTouched = { dateTouched = true },
                    changed = dateChanged,
                    onSelect = { tahunPicked = years[it] },
                    modifier = Modifier.weight(1.4f),
                )
            }

            Spacer(Modifier.height(dimens.gapM))

            Row(horizontalArrangement = Arrangement.spacedBy(dimens.gapM)) {
                // Stops asking for a clock reading entirely: the date is kept, the
                // time becomes "whenever it is actually saved" (null).
                SecondaryButton(
                    text = "Otomatis",
                    onClick = { onConfirm(resolvedTanggal(), null) },
                    modifier = Modifier.weight(1f),
                )
                PrimaryButton(
                    text = "Pilih",
                    onClick = { onConfirm(resolvedTanggal(), jam * 60 + menitPicked) },
                    modifier = Modifier.weight(1f),
                    shape = YourMoneyTheme.shapes.ctaLime,
                )
            }

            Spacer(Modifier.height(dimens.gapM))
        }
    }
}

@Composable
private fun WheelLabel(text: String) {
    Text(
        text,
        style = YourMoneyTheme.typography.label,
        color = YourMoneyTheme.colors.textSecondary,
    )
}

/**
 * One snap wheel — a vertical `LazyColumn` whose fling settles on the viewport's
 * centre. The scroll state, the snap, and the centred index's derived state are
 * local; whether it tracks the clock, whether it's been touched, and whether it
 * reads as "changed" are **not** — those are decided per *group* (Waktu, or
 * Tanggal) by the caller, since changing one field in a group has to colour
 * every wheel in that group together, not just itself. [onSelect] reports the
 * *centred* value as the list floats past it, so the caller just holds plain
 * Ints and never touches scroll arithmetic.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Wheel(
    values: List<String>,
    initial: Int,
    /** The corresponding live-clock field, ticking. */
    liveIndex: Int,
    /** Whether this wheel's *group* opened already matching the clock — a
     * group that opens already reading something else (editing a backdated
     * transaction) must never jump to "now" just because it's untouched. */
    tracksLive: Boolean,
    /** Whether this wheel's group has been touched yet — shared across every
     * wheel in the group, set via [onTouched]. */
    touched: Boolean,
    onTouched: () -> Unit,
    /** Whether this wheel's group currently reads as different from its
     * reference (the live clock if [tracksLive], the opening value otherwise)
     * — computed once by the caller from *every* field in the group, so one
     * changed field colours the whole group, not just itself. */
    changed: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val fling = rememberSnapFlingBehavior(
        lazyListState = listState,
        snapPosition = SnapPosition.Center,
    )
    val centered by remember { derivedStateOf { centeredIndex(listState) } }
    // This wheel's own value when the sheet opened — captured once, ignoring
    // later recompositions where the caller's own `initial` just mirrors
    // whatever this wheel most recently selected. Only used to seed the mount
    // scroll and to guard the live-tick effect below from firing redundantly.
    val openingValue = remember { initial }

    // Every scroll here targets the item plainly, with **no** extra offset: the
    // `contentPadding` below is already exactly one item tall at each end, which
    // is what centres a targeted item in the viewport. Passing `-centerOffsetPx`
    // on top of that (as this did) shifted by a second item height and landed
    // one item short every time — the real cause of the reported "date picker
    // is stuck on 2025 and won't save what I choose": asking for 2026 centred
    // 2025, asking for 18:27 centred 17:26, on every wheel at once.
    //
    // One effect, not two racing on the same LazyListState: the second used to
    // start collecting centeredIndex immediately, with no guarantee the first's
    // corrective scrollToItem had already landed. If its first emission fired
    // before the scroll settled, onSelect got called with the wheel's default
    // unscrolled position, silently overwriting the caller's state before the
    // user touched anything. Sequencing into one effect guarantees the scroll
    // finishes before anything is collected.
    LaunchedEffect(listState) {
        listState.scrollToItem(initial.coerceIn(0, values.lastIndex))
        snapshotFlow { centeredIndex(listState) }
            .collect { onSelect(it) }
    }

    // The clock ticking forward, for a wheel whose group still tracks it.
    // `liveIndex != openingValue` is what keeps this from firing redundantly at
    // mount — for a tracking wheel `liveIndex` already equals `openingValue`
    // there by definition, so this only ever fires once the clock has moved.
    LaunchedEffect(liveIndex, touched) {
        if (tracksLive && !touched && liveIndex != openingValue) {
            listState.animateScrollToItem(liveIndex.coerceIn(0, values.lastIndex))
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(WHEEL_VIEWPORT_HEIGHT)
            // Marks a real touch without consuming it, so the existing
            // drag/tap-to-select handling below is completely unaffected.
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    onTouched()
                }
            },
    ) {
        // The pill that follows the wheel's centre — a rising slot rather than a
        // fixed bracket, so the chosen value reads as sitting *in* something.
        Box(
            Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .height(WHEEL_ITEM_HEIGHT)
                .background(colors.cardElevated, YourMoneyTheme.shapes.chip),
        )
        LazyColumn(
            state = listState,
            flingBehavior = fling,
            // Equals the pill-to-viewport gap both ways, so any item can centre.
            contentPadding = PaddingValues(vertical = WHEEL_CENTER_OFFSET),
            modifier = Modifier.fillMaxSize(),
        ) {
            itemsIndexed(values) { index, label ->
                val faded = index != centered
                val itemChanged = !faded && changed
                Text(
                    label,
                    textAlign = TextAlign.Center,
                    style = type.bodyMoney,
                    color = if (itemChanged) colors.accentLime else colors.textSecondary,
                    maxLines = 1,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(WHEEL_ITEM_HEIGHT)
                        .wrapContentHeight(Alignment.CenterVertically)
                        .pressable(
                            shape = YourMoneyTheme.shapes.chip,
                            // The wheel moves as a body; an item that shrank on
                            // press would make the row jitter.
                            scaleDown = 1f,
                            // Wheel cells are scroll items being selected, not
                            // buttons being pressed — no lime wash on tap.
                            press = Color.Transparent,
                            onClick = {
                                onTouched()
                                scope.launch {
                                    listState.animateScrollToItem(index)
                                }
                            },
                        ),
                )
            }
        }
    }
}

/** The index of the item whose centre is nearest the viewport's. */
private fun centeredIndex(listState: LazyListState): Int {
    val info = listState.layoutInfo
    val items = info.visibleItemsInfo
    if (items.isEmpty()) return listState.firstVisibleItemIndex
    val centre = info.viewportStartOffset + (info.viewportEndOffset - info.viewportStartOffset) / 2
    return items.minWithOrNull(
        compareBy { abs((it.offset + it.size / 2) - centre) },
    )?.index ?: listState.firstVisibleItemIndex
}

// Shrunk from 44/132/44 so the title, both wheel rows and the button row fit
// one screen outright — the sheet must never require scrolling to reach
// Otomatis/Pilih.
private val WHEEL_ITEM_HEIGHT = 38.dp
private val WHEEL_VIEWPORT_HEIGHT = 114.dp
private val WHEEL_CENTER_OFFSET = 38.dp

/** Fixed, not locale-resolved — id-ID is pinned everywhere else, so the month
 * names are pinned here too (§5 rule: determinism over locale drift). */
private val BULAN_PENDEK = listOf(
    "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
    "Jul", "Agu", "Sep", "Okt", "Nov", "Des",
)