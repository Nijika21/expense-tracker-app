package com.nijika21.yourmoney.ui.reminder

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nijika21.yourmoney.platform.notification.ReminderNotifier
import com.nijika21.yourmoney.ui.components.CardGroup
import com.nijika21.yourmoney.ui.components.PrimaryButton
import com.nijika21.yourmoney.ui.components.RowDivider
import com.nijika21.yourmoney.ui.components.SecondaryButton
import com.nijika21.yourmoney.ui.components.TextAction
import com.nijika21.yourmoney.ui.components.pressable
import com.nijika21.yourmoney.ui.components.rowPressable
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme

/**
 * Screen 03 — Pengingat Malam (`docs/design-handoff/03-pengingat-malam.html`).
 * Shown when the user taps the ongoing silent notification or opens a pending day.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PengingatMalamScreen(
    state: ReminderPromptUiState,
    onCatatSekarang: () -> Unit,
    onTidakAdaPengeluaran: () -> Unit,
    onSnooze: (Int) -> Unit,
    onOpenAntrean: () -> Unit,
    onTutup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = dimens.screenPadding),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = dimens.gapS),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextAction("Tutup", onClick = onTutup)
            Spacer(Modifier.weight(1f))
            if (!state.isToday) {
                Text(
                    state.activeDateLabel,
                    style = type.caption,
                    color = colors.accentLime,
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.Start,
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(colors.accentLime, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "Y",
                    style = type.titleMoney.copy(fontWeight = FontWeight.W800),
                    color = colors.accentLimeInk,
                )
            }

            Spacer(Modifier.height(dimens.gapL))

            Text(
                if (state.isToday) {
                    "Ada pengeluaran tunai hari ini?"
                } else {
                    "Ada pengeluaran tunai pada ${state.activeDateLabel}?"
                },
                style = type.screenTitle,
                color = colors.textPrimary,
            )

            Spacer(Modifier.height(dimens.gapS))

            Text(
                "Yang online sudah tercatat sendiri. Tinggal yang tunai.",
                style = type.body,
                color = colors.textSecondary,
            )

            state.overdueBanner?.let { banner ->
                Spacer(Modifier.height(dimens.gapL))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressable(
                            shape = YourMoneyTheme.shapes.cardSmall,
                            fill = colors.hintNonTunaiBg,
                            onClick = onOpenAntrean,
                        )
                        .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        banner,
                        style = type.label,
                        color = colors.hintNonTunaiTeks,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "Lihat \u2192",
                        style = type.caption,
                        color = colors.hintNonTunaiTeks,
                    )
                }
            }

            Spacer(Modifier.height(dimens.gapXl))

            PrimaryButton(
                text = "Catat sekarang",
                onClick = onCatatSekarang,
                shape = YourMoneyTheme.shapes.ctaLime,
            )

            Spacer(Modifier.height(dimens.gapM))

            SecondaryButton(
                text = if (state.isToday) {
                    "Tidak ada pengeluaran tunai hari ini"
                } else {
                    "Tidak ada pengeluaran tunai"
                },
                onClick = onTidakAdaPengeluaran,
            )

            Spacer(Modifier.height(dimens.gapL))

            Text(
                "Ingatkan lagi nanti",
                style = type.caption,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(dimens.gapS))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(dimens.gapS),
                verticalArrangement = Arrangement.spacedBy(dimens.gapS),
            ) {
                state.snoozePresets.forEach { minutes ->
                    Text(
                        ReminderNotifier.formatSnoozeShort(minutes),
                        style = type.label,
                        color = colors.textPrimary,
                        modifier = Modifier
                            .pressable(
                                shape = YourMoneyTheme.shapes.chip,
                                fill = colors.card,
                                border = colors.borderStrong,
                                onClick = { onSnooze(minutes) },
                            )
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
            }

            Spacer(Modifier.height(dimens.gapL))
        }

        Text(
            "HP bergetar tanpa suara sampai pertanyaan ini dijawab. Notifikasinya tidak bisa digeser.",
            style = type.caption,
            color = colors.textMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = dimens.gapL),
        )
    }
}

/**
 * Screen 11 — Konfirmasi Nol (`docs/design-handoff/11-konfirmasi-nol.html`).
 */
@Composable
fun KonfirmasiNolScreen(
    state: ReminderPromptUiState,
    onAdaSayaMauCatat: () -> Unit,
    onYaTandaiNol: () -> Unit,
    onKembali: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = dimens.screenPadding),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = dimens.gapS),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextAction("\u2190 Kembali", onClick = onKembali)
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                if (state.isToday) {
                    "Hari ini benar-benar nol pengeluaran tunai?"
                } else {
                    "${state.activeDateLabel} benar-benar nol pengeluaran tunai?"
                },
                style = type.screenTitle,
                color = colors.textPrimary,
            )

            Spacer(Modifier.height(dimens.gapS))

            Text(
                "Coba ingat sebentar \u2014 parkir, jajan, ongkos, kembalian yang kepakai.",
                style = type.body,
                color = colors.textSecondary,
            )

            Spacer(Modifier.height(dimens.gapL))

            CardGroup {
                SummaryLine(
                    label = if (state.isToday) "Tunai keluar hari ini" else "Tunai keluar",
                    value = state.cashKeluarActiveDay,
                )
                RowDivider()
                SummaryLine(
                    label = "Saldo Tunai tetap",
                    value = state.saldoTunai,
                )
            }

            Spacer(Modifier.height(dimens.gapXl))

            PrimaryButton(
                text = "Ada, saya mau catat",
                onClick = onAdaSayaMauCatat,
                shape = YourMoneyTheme.shapes.ctaLime,
            )

            Spacer(Modifier.height(dimens.gapM))

            SecondaryButton(
                text = "Ya, tandai nol",
                onClick = onYaTandaiNol,
            )
        }

        Text(
            "Hari yang ditandai nol tetap terlihat di riwayat, jadi bisa diperbaiki kalau ternyata salah.",
            style = type.caption,
            color = colors.textMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = dimens.gapL),
        )
    }
}

/**
 * Screen 12 — Antrean Hari Tertunggak (`docs/design-handoff/12-antrean-tertunggak.html`).
 */
@Composable
fun AntreanTertunggakScreen(
    state: ReminderPromptUiState,
    onJawabHari: (String) -> Unit,
    onMulaiDariHariIni: () -> Unit,
    onKembali: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    val dimens = YourMoneyTheme.dimens
    val shapes = YourMoneyTheme.shapes

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = dimens.screenPadding),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = dimens.gapS),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextAction("\u2190 Kembali", onClick = onKembali)
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
        ) {
            Spacer(Modifier.height(dimens.gapS))
            Text("Belum dijawab", style = type.screenTitle, color = colors.textPrimary)
            Spacer(Modifier.height(dimens.gapXs))
            Text(
                if (state.pendingCount == 0) {
                    "Semua hari sudah beres dijawab."
                } else {
                    "${state.pendingCount} hari menunggu jawaban"
                },
                style = type.rowTitle,
                color = if (state.pendingCount > 0) colors.warning else colors.success,
            )
            Spacer(Modifier.height(dimens.gapXs))
            Text(
                "Antrean ini ditagih tiap hari jam ${state.reminderTime} sampai habis. Boleh dijawab satu-satu.",
                style = type.caption,
                color = colors.textSecondary,
            )

            Spacer(Modifier.height(dimens.gapL))

            if (state.queueRows.isNotEmpty()) {
                CardGroup(shape = shapes.cardList) {
                    val last = state.queueRows.lastIndex
                    state.queueRows.forEachIndexed { index, row ->
                        if (index > 0) RowDivider()
                        val rowShape = when {
                            last == 0 -> shapes.card
                            index == 0 -> shapes.cardTop
                            index == last -> shapes.cardBottom
                            else -> RectangleShape
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 60.dp)
                                .let {
                                    if (row.pending) {
                                        it.rowPressable(shape = rowShape) { onJawabHari(row.isoDate) }
                                    } else {
                                        it
                                    }
                                }
                                .padding(horizontal = dimens.cardPadding, vertical = dimens.gapM),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    row.title,
                                    style = type.rowTitle,
                                    color = if (row.pending) colors.textPrimary else colors.textSecondary,
                                )
                                Text(
                                    row.subtitle,
                                    style = type.rowMeta,
                                    color = if (row.pending) colors.warning else colors.textMuted,
                                )
                            }
                            if (row.pending) {
                                Text(
                                    "Jawab \u2192",
                                    style = type.label.copy(fontWeight = FontWeight.W600),
                                    color = colors.accentLime,
                                )
                            } else {
                                Text(
                                    "\u2713",
                                    style = type.rowTitle,
                                    color = colors.success,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(dimens.gapL))

            if (state.pendingCount > 0) {
                PrimaryButton(
                    text = "Mulai dari hari ini",
                    onClick = onMulaiDariHariIni,
                    shape = shapes.ctaLime,
                )
            }

            Spacer(Modifier.height(dimens.gapM))
            Text(
                "Hari yang sudah lewat 7 hari ditutup otomatis dan ditandai tidak tercatat.",
                style = type.caption,
                color = colors.textMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(dimens.gapL))
        }
    }
}

@Composable
private fun SummaryLine(label: String, value: String) {
    val colors = YourMoneyTheme.colors
    val type = YourMoneyTheme.typography
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = YourMoneyTheme.dimens.cardPadding, vertical = YourMoneyTheme.dimens.gapM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = type.label, color = colors.textSecondary, modifier = Modifier.weight(1f))
        Text(value, style = type.bodyMoney, color = colors.textPrimary)
    }
}
