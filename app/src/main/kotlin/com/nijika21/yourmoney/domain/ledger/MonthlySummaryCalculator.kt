package com.nijika21.yourmoney.domain.ledger

import com.nijika21.yourmoney.domain.model.Jenis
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

data class WalletMonthSummary(
    val walletId: String,
    val masuk: Long,
    val keluar: Long,
    val jumlah: Int,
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
    val ringkasanPerWallet: List<WalletMonthSummary>,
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
            (((totals.keluar - previousMonthKeluar).toDouble() / previousMonthKeluar.toDouble()) * 100.0)
                .roundToInt()
        } else {
            null
        }

        var keluarNonTunai = 0L
        var keluarTunai = 0L
        var totalBiaya = 0L
        var jumlahBiaya = 0
        val spendByDay = LinkedHashMap<LocalDate, Long>()
        var biggestTx: TxHighlight? = null
        val walletAcc = LinkedHashMap<String, Triple<Long, Long, Int>>()

        for (tx in live) {
            val txDay = tx.tanggalTransaksi?.let(LocalDate::ofEpochDay)
                ?: LocalDate.ofInstant(Instant.ofEpochMilli(tx.waktu), zone)

            if (tx.biayaAdmin > 0L) {
                totalBiaya += tx.biayaAdmin
                jumlahBiaya++
                if (tx.walletId == WalletIds.TUNAI) keluarTunai += tx.biayaAdmin
                else keluarNonTunai += tx.biayaAdmin
            }

            if (tx.jenis.countsAsKeluar) {
                val spend = tx.nominal + tx.biayaAdmin
                if (tx.walletId == WalletIds.TUNAI) keluarTunai += tx.nominal
                else keluarNonTunai += tx.nominal
                spendByDay[txDay] = (spendByDay[txDay] ?: 0L) + spend

                val currentMax = biggestTx
                if (currentMax == null || spend > currentMax.nominal) {
                    biggestTx = TxHighlight(
                        keterangan = tx.keterangan,
                        walletId = tx.walletId,
                        nominal = spend,
                    )
                }
            }

            val prev = walletAcc[tx.walletId] ?: Triple(0L, 0L, 0)
            val addMasuk = if (tx.jenis.countsAsMasuk) tx.nominal else 0L
            val addKeluar = when {
                tx.jenis.countsAsKeluar -> tx.nominal + tx.biayaAdmin
                tx.jenis == Jenis.PINDAH_DOMPET -> tx.biayaAdmin
                else -> tx.biayaAdmin
            }
            walletAcc[tx.walletId] = Triple(prev.first + addMasuk, prev.second + addKeluar, prev.third + 1)
        }

        val worstDay = spendByDay.maxByOrNull { it.value }?.let { DayHighlight(it.key, it.value) }
        val perWallet = walletAcc.map { (id, acc) ->
            WalletMonthSummary(walletId = id, masuk = acc.first, keluar = acc.second, jumlah = acc.third)
        }.sortedByDescending { it.keluar }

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
            ringkasanPerWallet = perWallet,
        )
    }
}
