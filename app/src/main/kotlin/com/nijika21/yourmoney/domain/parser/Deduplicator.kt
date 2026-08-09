package com.nijika21.yourmoney.domain.parser

import com.nijika21.yourmoney.domain.model.DupState
import com.nijika21.yourmoney.domain.model.MatchState
import com.nijika21.yourmoney.domain.model.Transaction

/**
 * Catches the same transaction arriving twice (TDD §3.6) — and decides whether
 * that is obvious enough to act on alone.
 *
 * The identical-notification case is already handled upstream: `CaptureRepository`
 * drops a re-post on `sbnKey` plus content hash before it is ever stored. What is
 * left for here is the harder one: one real movement announced by two *different*
 * notifications. BCA does this on every ATM operation — `Berhasil - Setor tunai
 * 150,000` and `Financial Diary: Pemasukan sebesar IDR 150,000 di kategori
 * Setoran Tunai` are one deposit described twice, with different text, different
 * hashes, and no way to tell them apart except that they say the same thing at
 * almost the same moment.
 *
 * ### Two tiers, because the risk is not flat
 *
 * §3.6 says to merge anything matching within 60 s. Merging that whole window
 * unattended is not safe — the same amount, to the same place, a minute apart is
 * an ordinary thing for a person to do, and silently merging *that* deletes money
 * they really spent, with nothing on any screen to say so.
 *
 * But the risk collapses as the gap shrinks. Nobody completes two separate
 * identical transactions inside ten seconds; two rows that close together are one
 * event reported twice, essentially always. So:
 *
 * - **≤ [AUTO_MERGE_MILLIS]** — merged outright, no question asked.
 * - **up to [WINDOW_MILLIS]** — flagged [DupState.MUNGKIN] and left
 *   **counting in full** until a human answers.
 *
 * User decision, 2026-08-08; recorded as a declared deviation in `handoff.md` §5.
 */
object Deduplicator {

    /**
     * Close enough that no human could have produced two of these on purpose.
     *
     * **Measured, not guessed.** The first cut was 10 s, on the reasoning that
     * BCA's two ATM notifications arrive "within a few seconds". On the device
     * they do not: the real gaps are **10.209 s** (setor tunai, 2026-08-08
     * 12:11:09 → 12:11:19) and **11.782 s** (tarik tunai, 08:32:33 → 08:32:45),
     * so both pairs fell straight through into the question tier. 20 s clears
     * the observed spread with room for delivery jitter while staying far short
     * of two genuinely separate transactions of the same size, to the same
     * place, in the same wallet.
     */
    const val AUTO_MERGE_MILLIS: Long = 20_000

    /** §3.6's window. Past [AUTO_MERGE_MILLIS] it only ever raises a question. */
    const val WINDOW_MILLIS: Long = 60_000

    enum class Verdict {
        /** Certainly one event twice. Collapse it. */
        AUTO_MERGE,

        /** Might be two real transactions. The user decides. */
        ASK,
    }

    /**
     * The earlier row that [row] might be a repeat of, or null.
     *
     * Only the *later* row is ever flagged, so the pair resolves identically no
     * matter which order the two notifications happen to be parsed in.
     */
    fun findEarlierTwin(row: Transaction, others: List<Transaction>): Transaction? {
        if (!isOpenToFlagging(row)) return null
        return others
            .filter { other ->
                other.id != row.id &&
                    other.deletedAt == null &&
                    isEarlier(other, row) &&
                    row.waktu - other.waktu <= WINDOW_MILLIS &&
                    other.walletId == row.walletId &&
                    // Destination matters for PINDAH_DOMPET: two transfers of the
                    // same size out of one wallet to two different wallets are not
                    // the same event, and the ATM pair only collapses because both
                    // sides genuinely agree.
                    other.walletTujuanId == row.walletTujuanId &&
                    other.nominal == row.nominal &&
                    other.jenis == row.jenis &&
                    // Two rows off the same notification are not two reports of
                    // one transaction, they are a re-parse bug. Never quietly
                    // merge that away — it would hide the bug behind a feature.
                    !sameRaw(other, row)
            }
            // The closest one, so a question names the row a human will actually
            // recognise as the other half of the pair. Ties broken on id for the
            // same reason [isEarlier] exists.
            .maxWithOrNull(compareBy({ it.waktu }, { it.id }))
    }

    /**
     * A strict total order, so "earlier" is never true in both directions.
     *
     * With a plain `<=` two rows sharing a millisecond were each other's earlier
     * twin, and which one got deleted came down to whichever SQLite happened to
     * return first — so the surviving row was not reproducible. On an incoming
     * BCA transfer that is not academic: one copy names the sender
     * (`VISI**ET INTE***SI`) and the other only names the rail, and the coin
     * flip could keep the useless one.
     */
    private fun isEarlier(candidate: Transaction, row: Transaction): Boolean =
        candidate.waktu < row.waktu ||
            (candidate.waktu == row.waktu && candidate.id < row.id)

    /**
     * Automatic merging requires that both rows came from the same kind of
     * source. A hand-typed row and a parsed row that happen to agree are the one
     * case this rule genuinely cannot read: the user may have logged the very
     * transaction the parser later found (merge is right), or logged a different
     * one of the same size (merge destroys it). `sameRaw` cannot separate them
     * either — a manual row has no raw at all, so that guard is always false
     * here. Unsure means ask, which is what the second tier is for.
     */
    fun verdictFor(row: Transaction, twin: Transaction): Verdict =
        if (row.sumber == twin.sumber && row.waktu - twin.waktu <= AUTO_MERGE_MILLIS) {
            Verdict.AUTO_MERGE
        } else {
            Verdict.ASK
        }

    /**
     * Marks [row] as needing an answer. It is **not** deleted and **not**
     * excluded from any total — that is the entire point of the second tier.
     * [groupId] links it to [twin] so the question can show both rows.
     */
    fun flag(row: Transaction, twin: Transaction, groupId: String, now: Long): Transaction {
        require(twin.id != row.id) { "a row cannot be its own duplicate" }
        return row.copy(
            // [matchState] is deliberately untouched. It used to be overwritten
            // here, which quietly destroyed the row's PENDING status — so a row
            // waiting on a duplicate answer could never also be half of a
            // transfer, and answering "not a duplicate" could not restore what
            // the flag had erased. The two questions are independent, and since
            // schema 2 so are their columns.
            dupState = DupState.MUNGKIN,
            groupId = row.groupId ?: groupId,
            editedAt = now,
        )
    }

    /**
     * Collapses [row] into its twin: out of every figure, still on the record.
     *
     * Used by the automatic tier and by a human answering "yes, same one" later.
     * It deliberately does **not** take the twin — by the time a human answers,
     * the link already lives in [Transaction.groupId], and demanding the object
     * again would mean re-running the search to confirm a decision that has
     * already been made.
     */
    fun confirm(row: Transaction, groupId: String?, now: Long): Transaction =
        row.copy(
            dupState = DupState.DUPLIKAT,
            groupId = row.groupId ?: groupId,
            deletedAt = now,
            editedAt = now,
        )

    /**
     * The human said no: two real transactions that happened to look alike.
     *
     * Lands on [DupState.BUKAN] rather than back on `null`, so the answer is a
     * fact about the row instead of the absence of one. `null` means "never
     * examined", which is exactly what the repair pass goes looking for.
     *
     * `matchState` survives untouched, so a row that was a transfer candidate
     * before the question is still one after it.
     */
    fun reject(row: Transaction, now: Long): Transaction =
        row.copy(dupState = DupState.BUKAN, editedAt = now)

    /**
     * A row nobody has examined for duplication is open; one already flagged,
     * answered or collapsed is not. **Only [Transaction.dupState] decides.**
     *
     * This used to read `matchState`, and the entanglement cost real money
     * twice. Excluding PENDING excluded *every* transfer candidate from the
     * duplicate check — rows are born PENDING and the pipeline deduplicates
     * before it matches — so one incoming transfer arrived as two notifications
     * 1.4 s apart, neither was ever compared to the other, and the day's Masuk
     * read Rp200.000 against a real Rp190.000. Including MATCHED then meant a row
     * merged into a transfer counted as settled for duplicates too, which is a
     * different question entirely. Schema 2 gives the two verdicts their own
     * columns, and this predicate stops guessing which one it is looking at.
     */
    private fun isOpenToFlagging(row: Transaction): Boolean =
        row.deletedAt == null && row.dupState == null

    private fun sameRaw(a: Transaction, b: Transaction): Boolean =
        a.rawNotificationId != null && a.rawNotificationId == b.rawNotificationId
}
