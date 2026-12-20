package com.nijika21.yourmoney.domain.ledger

import com.nijika21.yourmoney.domain.model.TalanganState
import com.nijika21.yourmoney.domain.model.Transaction

/** Headline period totals; transfers, corrections, and Talangan principal stay separate. */
data class PeriodTotals(
    val masuk: Long,
    val keluar: Long,
    val koreksi: Long,
    val jumlahTransaksi: Int,
) {
    companion object {
        fun of(transactions: List<Transaction>): PeriodTotals {
            var masuk = 0L
            var keluar = 0L
            var koreksi = 0L
            var counted = 0

            for (tx in transactions) {
                if (tx.isDeleted) continue
                counted++
                when {
                    tx.jenis.countsAsMasuk -> {
                        if (tx.talanganState != TalanganState.SETTLED) {
                            masuk += tx.nominal
                        }
                        if (tx.biayaAdmin > 0L) keluar += tx.biayaAdmin
                    }
                    tx.jenis.countsAsKeluar -> {
                        if (tx.talanganState == null) {
                            keluar += tx.nominal
                        }
                        if (tx.biayaAdmin > 0L) keluar += tx.biayaAdmin
                    }
                    tx.jenis.isKoreksi -> koreksi += tx.jenis.effectOnSource(tx.nominal)
                    else -> if (tx.biayaAdmin > 0L) keluar += tx.biayaAdmin
                }
            }

            return PeriodTotals(
                masuk = masuk,
                keluar = keluar,
                koreksi = koreksi,
                jumlahTransaksi = counted,
            )
        }
    }
}
