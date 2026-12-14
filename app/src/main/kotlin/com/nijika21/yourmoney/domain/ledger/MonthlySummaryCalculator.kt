package com.nijika21.yourmoney.domain.ledger

import com.nijika21.yourmoney.domain.model.Transaction
import com.nijika21.yourmoney.domain.model.WalletIds
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.roundToInt

data class DayHighlight(val date: LocalDate, val totalKeluar: Long)

data class TxHighlight(
    val keterangan: String,
    val walletId: String,
    val nominal: Long,
)

data class MonthlySummaryData(
    val yearMonth: YearMonth,
    val totalMasuk: Long,
    val totalKeluar: Long,
    val net: Long,
    val koreksi: Long,
    val jumlahTransaksi: Int,
    val rataRataPerHari: Long,
    val deltaPersenVsBulanLalu: Int?,
    val keluarNonTunai: Long,
    val keluarTunai: Long,
    val hariPalingBoros: DayHighlight?,
    val pengeluaranTerbesar: TxHighlight?,
    val totalBiayaAdmin: Long,
    val jumlahTransaksiBiaya: Int,
)

/** Computes monthly summary headline, highlights, and channel splits from live transactions. */
object MonthlySummaryCalculator {

    fun calculate(
        yearMonth: YearMonth,
        transactions: List<Transaction>,
        previousMonthKeluar: Long,
        zone: ZoneId,
        today: LocalDate,
    ): MonthlySummaryData {
        val live = transactions.filterNot { it.isDeleted }
        val totals = PeriodTotals.of(live)

        val daysElapsed = when {
            YearMonth.from(today) == yearMonth -> today.dayOfMonth.coerceAtLeast(1)
            else -> yearMonth.lengthOfMonth()
        }
        val rataRata = totals.keluar / daysElapsed

        val deltaPersen = if (previousMonthKeluar > 0L) {
            val pct = ((totals.keluar.toDouble() - previousMonthKeluar.toDouble()) / previousMonthKeluar.toDouble()) * 100.0
            pct.coerceIn(-9999.0, 9999.0).roundToInt()
        } else {
            null
        }

        var keluarNonTunai = 0L
        var keluarTunai = 0L
        var totalBiaya = 0L
        var jumlahBiaya = 0
        val spendByDay = LinkedHashMap<LocalDate, Long>()
        var biggestTx: TxHighlight? = null

        for (tx in live) {
            // Bucket strictly by transaction timestamp inside the month, consistent with Riwayat grouping.
            val txDay = LocalDate.ofInstant(Instant.ofEpochMilli(tx.waktu), zone)

            if (!tx.jenis.isKoreksi && tx.biayaAdmin > 0L) {
                totalBiaya += tx.biayaAdmin
                jumlahBiaya++
                if (tx.walletId == WalletIds.TUNAI) keluarTunai += tx.biayaAdmin
                else keluarNonTunai += tx.biayaAdmin
            }

            if (tx.jenis.countsAsKeluar) {
                val spend = tx.nominal + tx.biayaAdmin
                if (tx.walletId == WalletIds.TUNAI) keluarTunai += tx.nominal
                else keluarNonTunai += tx.nominal
                if (YearMonth.from(txDay) == yearMonth) {
                    spendByDay[txDay] = (spendByDay[txDay] ?: 0L) + spend
                }

                val currentMax = biggestTx
                if (currentMax == null || spend > currentMax.nominal) {
                    biggestTx = TxHighlight(
                        keterangan = tx.keterangan,
                        walletId = tx.walletId,
                        nominal = spend,
                    )
                }
            }
        }

        val worstDay = spendByDay.maxByOrNull { it.value }?.let { DayHighlight(it.key, it.value) }

        return MonthlySummaryData(
            yearMonth = yearMonth,
            totalMasuk = totals.masuk,
            totalKeluar = totals.keluar,
            net = totals.masuk - totals.keluar + totals.koreksi,
            koreksi = totals.koreksi,
            jumlahTransaksi = totals.jumlahTransaksi,
            rataRataPerHari = rataRata,
            deltaPersenVsBulanLalu = deltaPersen,
            keluarNonTunai = keluarNonTunai,
            keluarTunai = keluarTunai,
            hariPalingBoros = worstDay,
            pengeluaranTerbesar = biggestTx,
            totalBiayaAdmin = totalBiaya,
            jumlahTransaksiBiaya = jumlahBiaya,
        )
    }
}
