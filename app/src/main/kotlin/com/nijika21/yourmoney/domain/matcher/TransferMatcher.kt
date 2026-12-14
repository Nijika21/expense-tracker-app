package com.nijika21.yourmoney.domain.matcher

import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.MatchState
import com.nijika21.yourmoney.domain.model.Transaction
import kotlin.math.abs

/** Pure matcher that collapses opposite-direction same-amount transfer pairs into one `PINDAH_DOMPET`. */
object TransferMatcher {

    const val WINDOW_MILLIS: Long = 120_000

    data class Merge(
        val pindah: Transaction,
        val absorbed: Transaction,
    )

    fun isOpenCandidate(row: Transaction): Boolean =
        row.matchState == MatchState.PENDING &&
            row.deletedAt == null &&
            (row.jenis == Jenis.MASUK || row.jenis == Jenis.KELUAR)

    /** Returns the nearest opposite-direction counterpart on a different wallet with identical nominal. */
    fun findCounterpart(row: Transaction, others: List<Transaction>): Transaction? {
        if (!isOpenCandidate(row)) return null
        return others.asSequence()
            .filter { other ->
                other.id != row.id &&
                    isOpenCandidate(other) &&
                    other.jenis != row.jenis &&
                    other.walletId != row.walletId &&
                    other.nominal == row.nominal &&
                    withinWindow(row, other)
            }
            .minByOrNull { abs(it.waktu - row.waktu) }
    }

    /** Merges a valid pair: outflow becomes `PINDAH_DOMPET`, inflow is soft-deleted as absorbed. */
    fun merge(a: Transaction, b: Transaction, groupId: String, now: Long): Merge? {
        if (findCounterpart(a, listOf(b)) == null) return null

        val outflow = if (a.jenis == Jenis.KELUAR) a else b
        val inflow = if (a.jenis == Jenis.MASUK) a else b
        val link = outflow.groupId ?: inflow.groupId ?: groupId

        val pindah = outflow.copy(
            jenis = Jenis.PINDAH_DOMPET,
            nominal = inflow.nominal,
            walletTujuanId = inflow.walletId,
            matchState = MatchState.MATCHED,
            groupId = link,
            editedAt = now,
        )

        return Merge(
            pindah = pindah,
            absorbed = inflow.copy(
                matchState = MatchState.MATCHED,
                groupId = link,
                deletedAt = now,
                editedAt = now,
            ),
        )
    }

    fun expire(row: Transaction, now: Long): Transaction =
        row.copy(matchState = MatchState.UNMATCHED, editedAt = now)

    fun isExpired(row: Transaction, now: Long): Boolean =
        isOpenCandidate(row) && now - row.waktu > WINDOW_MILLIS

    private fun withinWindow(a: Transaction, b: Transaction): Boolean =
        abs(a.waktu - b.waktu) <= WINDOW_MILLIS
}
