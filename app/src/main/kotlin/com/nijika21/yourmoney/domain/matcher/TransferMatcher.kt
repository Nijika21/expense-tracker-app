package com.nijika21.yourmoney.domain.matcher

import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.MatchState
import com.nijika21.yourmoney.domain.model.Transaction
import kotlin.math.abs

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
 *
 * ### Fees are announced, not inferred
 *
 * §3.5 expects the admin fee to be **derived** from the shortfall between what
 * the sending wallet lost and what the receiving wallet gained, and an earlier
 * cut of this file did exactly that, accepting a gap of up to Rp10.000 and
 * minting a "biaya admin" row for the difference. Every pair ever seen on the
 * device says otherwise — the amounts always agree exactly, and a fee, when
 * there is one, arrives as its **own notification**:
 *
 * - GoPay → BCA: 8.127 out, 8.127 in.
 * - BCA → OVO topup: 11.000 out, 11.000 in; the Rp1.000 fee is a separate OVO
 *   notification that [com.nijika21.yourmoney.domain.parser.OvoParser] books as
 *   an ordinary KELUAR (confirmed with the account holder, 2026-08-08).
 * - ATM cash: resolved inside `BcaParser`, never reaches this file at all.
 *
 * So the tolerance was never once exercised by real data, while it kept the
 * door open to a wrong merge: `BcaParser` deliberately offers **every**
 * Financial Diary row as a candidate, so a Rp50.000 card purchase and a
 * Rp45.000 topup a minute apart met every condition and would have become an
 * invented transfer plus an invented Rp5.000 fee — silently erasing 45.000 from
 * both of the day's headline figures.
 *
 * **Amounts must now be identical.** Should a bank ever be observed taking a
 * cut mid-transfer without announcing it, that pair simply stays UNMATCHED and
 * becomes a question — visible, which is the whole point — and the computed-fee
 * path comes back then, driven by a real fixture rather than by a spec.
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
     * The rows a merge produces. [absorbed] is the counterpart that has been
     * folded into [pindah] — it keeps its own id and its link to the raw that
     * created it, so the audit trail survives, but it stops moving money.
     */
    data class Merge(
        val pindah: Transaction,
        val absorbed: Transaction,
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
     * (otherwise a row pairs with itself in spirit), inside the window, and the
     * **same amount to the rupiah** (otherwise any two same-ish figures anywhere
     * in the window pair up — see the fee note on this file).
     *
     * The nearest in time wins. With `firstOrNull` the answer depended on the
     * order the query happened to return rows in, so two equally valid
     * counterparts made the result a coin flip.
     */
    fun findCounterpart(row: Transaction, others: List<Transaction>): Transaction? {
        if (!isOpenCandidate(row)) return null
        return others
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

    /**
     * Builds the merged rows. [now] stamps the edit; [groupId] links both halves
     * so that the pair is reconstructible later from the ledger alone.
     *
     * The `PINDAH_DOMPET` reuses the **outflow's** id rather than minting a new
     * one, so it keeps that row's `rawNotificationId`. A brand-new row would
     * have to point at one of two raws and would orphan the other; re-parsing
     * would then produce a second copy of a transfer that is already there.
     *
     * `nominal` is the **inflow** amount, per §3.5 — what actually landed in the
     * destination wallet. Since the two halves must now agree exactly, that is
     * also the outflow amount, and the merge is balance-neutral by construction.
     */
    fun merge(a: Transaction, b: Transaction, groupId: String, now: Long): Merge? {
        if (findCounterpart(a, listOf(b)) == null) return null

        val outflow = if (a.jenis == Jenis.KELUAR) a else b
        val inflow = if (a.jenis == Jenis.MASUK) a else b

        // Keep whatever group either half already belongs to. A candidate can
        // carry one before it ever gets here: when a later row is flagged as its
        // possible duplicate, the twin is stamped with the new group and stays
        // PENDING. Overwriting it left the flagged row pointing at a group id
        // that existed on no other row, so the duplicate question could no longer
        // show what it thought the duplicate was *of*.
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
            // Soft-deleted rather than left in place: the money it represents is
            // now inside `pindah`, so counting it again would double the income.
            // Deleting keeps the row, and its raw, readable forever (§6.4).
            absorbed = inflow.copy(
                matchState = MatchState.MATCHED,
                groupId = link,
                deletedAt = now,
                editedAt = now,
            ),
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

    private fun withinWindow(a: Transaction, b: Transaction): Boolean =
        abs(a.waktu - b.waktu) <= WINDOW_MILLIS
}
