package com.nijika21.yourmoney.ui.cashentry

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nijika21.yourmoney.ui.components.PrimaryButton
import com.nijika21.yourmoney.ui.components.SecondaryButton
import com.nijika21.yourmoney.ui.components.pressable
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.roundToInt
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

    fun resolvedTanggal(): LocalDate {
        val aman = tanggalPicked.coerceAtMost(LocalDate.of(tahunPicked, bulanPicked, 1).lengthOfMonth())
        return LocalDate.of(tahunPicked, bulanPicked, aman)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = YourMoneyTheme.shapes.sheet,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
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
                    onSelect = { jam = it },
                    modifier = Modifier.weight(1f),
                )
                Wheel(
                    values = (0 until 60).map { "%02d".format(it) },
                    initial = menitPicked,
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
                    onSelect = { tanggalPicked = it + 1 },
                    modifier = Modifier.weight(1f),
                )
                Wheel(
                    values = BULAN_PENDEK,
                    initial = bulanPicked - 1,
                    onSelect = { bulanPicked = it + 1 },
                    modifier = Modifier.weight(1.2f),
                )
                Wheel(
                    values = years.map { it.toString() },
                    initial = years.indexOf(tahunPicked).coerceAtLeast(0),
                    onSelect = { tahunPicked = years[it] },
                    modifier = Modifier.weight(1.4f),
                )
            }

            Spacer(Modifier.height(dimens.gapL))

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
 * centre. Everything about the wheel is local: the scroll state, the snap, and
 * the centred index's derived state. [onSelect] reports the *centred* value as
 * the list floats past it, so the caller just holds plain Ints and never touches
 * scroll arithmetic.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Wheel(
    values: List<String>,
    initial: Int,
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
    // Scroll offsets are pixel ints; the wheel geometry lives in dp.
    val centerOffsetPx = with(LocalDensity.current) { WHEEL_CENTER_OFFSET.toPx() }.roundToInt()

    val centered by remember { derivedStateOf { centeredIndex(listState) } }

    LaunchedEffect(listState) {
        // Center the opening value once the sheet mounts.
        listState.scrollToItem(initial.coerceIn(0, values.lastIndex), -centerOffsetPx)
    }
    LaunchedEffect(listState) {
        snapshotFlow { centeredIndex(listState) }
            .collect { onSelect(it) }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(WHEEL_VIEWPORT_HEIGHT),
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
                Text(
                    label,
                    textAlign = TextAlign.Center,
                    style = type.bodyMoney,
                    color = if (faded) colors.textSecondary else colors.textPrimary,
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
                            onClick = {
                                scope.launch {
                                    listState.animateScrollToItem(index, -centerOffsetPx)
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

private val WHEEL_ITEM_HEIGHT = 44.dp
private val WHEEL_VIEWPORT_HEIGHT = 132.dp
private val WHEEL_CENTER_OFFSET = 44.dp

/** Fixed, not locale-resolved — id-ID is pinned everywhere else, so the month
 * names are pinned here too (§5 rule: determinism over locale drift). */
private val BULAN_PENDEK = listOf(
    "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
    "Jul", "Agu", "Sep", "Okt", "Nov", "Des",
)