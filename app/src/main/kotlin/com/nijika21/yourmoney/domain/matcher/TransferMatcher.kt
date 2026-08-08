package com.nijika21.yourmoney.domain.matcher

import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.MatchState
import com.nijika21.yourmoney.domain.model.Transaction

/**
 * Collapses the two halves of a wallet-to-wallet move into one row (TDD §3.5).
 *
 * Moving money between two of this user's own wallets produces **two**
 * notifications — one wallet says it lost the money, the other says it gained
 * it. Booked naively that is a phantom expense and a phantom income on the same
 * day, and the day's headline figure is wrong twice over. The corpus has a real
 * one: GoPay out at 23:58:32.0 and BCA in at 23:58:34.6, the same Rp8.127,
 * **2.639 seconds apart**.
 *
 * Pure functions over rows that are already written. Nothing here touches a
 * database, and nothing here buffers in memory: §3.5 is explicit that a naive
 * in-memory hold loses the pair to process death, so both halves are persisted
 * as ordinary rows first and merged afterwards. A crash mid-way leaves a
 * correct-but-unmerged ledger, which is recoverable; a crash with the first half
 * only in RAM loses it outright.
 */
object TransferMatcher {

    /**
     * How far apart the two halves may sit. The live pair is 2.6 s, so the
     * window is not tight for the sake of it — it is wide enough to survive a
     * slow push, and short enough that two unrelated transactions rarely fall
     * inside it.
     */
    const val WINDOW_MILLIS: Long = 120_000

    /**
     * The most an admin fee is allowed to be. This doubles as the amount
     * tolerance: the receiving wallet gets less than the sending wallet sent,
     * and the gap is the fee. A gap larger than this is two different
     * transactions that happen to be near each other, not one transfer.
     */
    const val MAX_ADMIN_FEE: Long = 10_000

    /**
     * The rows a merge produces. [absorbed] is the counterpart that has been
     * folded into [pindah] — it keeps its own id and its link to the raw that
     * created it, so the audit trail survives, but it stops moving money.
     */
    data class Merge(
        val pindah: Transaction,
        val absorbed: Transaction,
        val adminFee: Transaction?,
    )

    /**
     * Whether [row] is even eligible to be half of a transfer.
     *
     * A row that is already resolved, deleted, or was never a candidate in the
     * first place (a merchant payment, an ATM withdrawal that resolved itself)
     * must never be picked up here.
     */
    fun isOpenCandidate(row: Transaction): Boolean =
        row.matchState == MatchState.PENDING &&
            row.deletedAt == null &&
            (row.jenis == Jenis.MASUK || row.jenis == Jenis.KELUAR)

    /**
     * Finds the counterpart of [row] among [others], or null.
     *
     * The conditions are all necessary and each one has a failure it prevents:
     * opposite direction (otherwise two payments pair up), different wallet
     * (otherwise a row pairs with itself in spirit), inside the window, and an
     * outflow at least as large as the inflow but not larger than one fee
     * (otherwise any two same-ish amounts anywhere in the window pair up).
     */
    fun findCounterpart(row: Transaction, others: List<Transaction>): Transaction? {
        if (!isOpenCandidate(row)) return null
        return others.firstOrNull { other ->
            other.id != row.id &&
                isOpenCandidate(other) &&
                other.jenis != row.jenis &&
                other.walletId != row.walletId &&
                withinWindow(row, other) &&
                feeBetween(row, other) != null
        }
    }

    /**
     * Builds the merged rows. [now] stamps the edit; [groupId] links the whole
     * set — the transfer, the absorbed counterpart and any fee — so that the
     * pair is reconstructible later from the ledger alone.
     *
     * The `PINDAH_DOMPET` reuses the **outflow's** id rather than minting a new
     * one, so it keeps that row's `rawNotificationId`. A brand-new row would
     * have to point at one of two raws and would orphan the other; re-parsing
     * would then produce a second copy of a transfer that is already there.
     *
     * `nominal` is the **inflow** amount, per §3.5: that is what actually landed
     * in the destination wallet, and it is what keeps the pair balance-neutral
     * once the fee is booked separately.
     */
    fun merge(a: Transaction, b: Transaction, groupId: String, feeId: String, now: Long): Merge? {
        if (findCounterpart(a, listOf(b)) == null) return null

        val outflow = if (a.jenis == Jenis.KELUAR) a else b
        val inflow = if (a.jenis == Jenis.MASUK) a else b
        val fee = outflow.nominal - inflow.nominal

        val pindah = outflow.copy(
            jenis = Jenis.PINDAH_DOMPET,
            nominal = inflow.nominal,
            walletTujuanId = inflow.walletId,
            matchState = MatchState.MATCHED,
            groupId = groupId,
            editedAt = now,
        )

        return Merge(
            pindah = pindah,
            // Soft-deleted rather than left in place: the money it represents is
            // now inside `pindah`, so counting it again would double the income.
            // Deleting keeps the row, and its raw, readable forever (§6.4).
            absorbed = inflow.copy(
                matchState = MatchState.MATCHED,
                groupId = groupId,
                deletedAt = now,
                editedAt = now,
            ),
            adminFee = if (fee > 0) {
                Transaction(
                    id = feeId,
                    jenis = Jenis.KELUAR,
                    nominal = fee,
                    waktu = outflow.waktu,
                    walletId = outflow.walletId,
                    keterangan = "biaya admin",
                    sumber = outflow.sumber,
                    parserId = outflow.parserId,
                    parserVersion = outflow.parserVersion,
                    rawNotificationId = outflow.rawNotificationId,
                    matchState = MatchState.MATCHED,
                    groupId = groupId,
                    createdAt = now,
                )
            } else {
                null
            },
        )
    }

    /**
     * Closes out a candidate that never found its other half. It stays exactly
     * the MASUK or KELUAR the parser produced — the only thing that changes is
     * that it stops being looked at.
     */
    fun expire(row: Transaction, now: Long): Transaction =
        row.copy(matchState = MatchState.UNMATCHED, editedAt = now)

    fun isExpired(row: Transaction, now: Long): Boolean =
        isOpenCandidate(row) && now - row.waktu > WINDOW_MILLIS

    private fun withinWindow(a: Transaction, b: Transaction): Boolean {
        val gap = a.waktu - b.waktu
        return (if (gap < 0) -gap else gap) <= WINDOW_MILLIS
    }

    /** The fee implied by this pairing, or null when the amounts cannot be one transfer. */
    private fun feeBetween(a: Transaction, b: Transaction): Long? {
        val outflow = if (a.jenis == Jenis.KELUAR) a else b
        val inflow = if (a.jenis == Jenis.MASUK) a else b
        val fee = outflow.nominal - inflow.nominal
        return if (fee in 0..MAX_ADMIN_FEE) fee else null
    }
}
