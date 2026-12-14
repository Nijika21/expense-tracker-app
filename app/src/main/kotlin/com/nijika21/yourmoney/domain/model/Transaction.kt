package com.nijika21.yourmoney.domain.model

enum class Sumber { OTOMATIS, MANUAL }

/**
 * Where a row sits in the **transfer** resolution of §3.5. Nothing else.
 *
 * Stored as text, so adding a value costs no migration.
 */
enum class MatchState {
    /** A transfer candidate, still waiting for its counterpart. */
    PENDING,

    /** Merged into a `PINDAH_DOMPET`, or is one. */
    MATCHED,

    /** The window closed with no counterpart. Stays a plain MASUK/KELUAR. */
    UNMATCHED,
}

/**
 * Where a row sits in the **duplicate** resolution of §3.6. `null` means nobody
 * has looked at it yet.
 *
 * This is a separate column from [MatchState] because the two are separate
 * questions, and cramming both into one enum made them collide in ways that
 * cost money. Flagging a row as a possible duplicate overwrote `PENDING`, so a
 * row awaiting an answer could never also be half of a transfer — and answering
 * "not a duplicate" could not restore what the flag had erased, because nothing
 * recorded that the row had been a candidate. Two independent facts need two
 * independent columns; schema 2 gives them one each.
 */
enum class DupState {
    /**
     * *Looks* like a duplicate of an earlier row and is waiting on a human.
     *
     * §3.6 says to merge these outright. It is not safe to: the rule cannot
     * tell one transaction reported twice apart from two real transactions of
     * the same amount, to the same place, a few seconds apart — and a silent
     * merge of the second kind deletes money the user actually spent. So the
     * row stays fully counted until someone says otherwise (declared deviation,
     * `handoff.md` §5).
     */
    MUNGKIN,

    /**
     * A human looked at a [MUNGKIN] and said the two rows are different
     * transactions. **Terminal** — that is the entire point.
     *
     * An earlier version cleared the flag back to `null` instead, which put the
     * row straight back into the pool the repair pass re-examines. Every filter
     * still matched, the verdict was still ASK, and the same `groupId` was
     * reused, so the identical question came back on the next app start and the
     * one after that. An answer that does not stick is not an answer.
     */
    BUKAN,

    /** Confirmed a duplicate of an earlier row. Out of every figure, still auditable. */
    DUPLIKAT,
}

/**
 * One ledger row.
 *
 * [nominal] is **always non-negative** (TDD §2.3). Direction lives in [jenis],
 * never in the sign — that removes a whole class of sign-flip bugs from the
 * totals code. Whole rupiah as [Long]; never Double, Float or BigDecimal.
 */
data class Transaction(
    val id: String,
    val jenis: Jenis,
    val nominal: Long,
    /** Optional admin fee / tax on non-cash transactions. Always 0 for pure cash. */
    val biayaAdmin: Long = 0L,
    /** Epoch millis. */
    val waktu: Long,
    val walletId: String,
    val walletTujuanId: String? = null,
    /**
     * Derived, not user-owned: merchant name from the parser, or the cash
     * label. A parser re-run is allowed to rewrite this (§6.8).
     */
    val keterangan: String,
    /**
     * The user's own free note. A parser re-run must never touch it (§6.8) —
     * this is the whole reason it is a separate column from [keterangan].
     */
    val catatan: String? = null,
    val sumber: Sumber,
    val parserId: String? = null,
    val parserVersion: Int? = null,
    val rawNotificationId: String? = null,
    val matchState: MatchState? = null,
    /** The duplicate question, independent of [matchState]. `null` = never examined. */
    val dupState: DupState? = null,
    /** Links a transfer to its admin-fee row (§3.5). */
    val groupId: String? = null,
    /**
     * Epoch **day** (not millis) the money actually moved, when that day is not
     * the day the row was logged — schema 3 (§8.3). Hand-logged past entries keep
     * `waktu` = today so they count in "hari ini", and the real day lives here:
     * Home badges it `kemarin` / `2 hari yang lalu`, and the detail sheet shows
     * it as the transaction date. Future entries store `waktu` on their own day
     * and leave this null.
     */
    val tanggalTransaksi: Long? = null,
    val createdAt: Long,
    val editedAt: Long? = null,
    /** Soft delete, everywhere (§6.4). Nothing here is ever hard-deleted. */
    val deletedAt: Long? = null,
) {
    init {
        require(nominal >= 0) { "nominal must be non-negative, was $nominal" }
        require(biayaAdmin >= 0) { "biayaAdmin must be non-negative, was $biayaAdmin" }
    }

    /**
     * Whether this row can actually move the money it claims to.
     *
     * A `PINDAH_DOMPET` takes [nominal] out of [walletId] and puts it into
     * [walletTujuanId]. With no destination the second half never happens: the
     * balance drops, and the row appears in neither Masuk nor Keluar, so nothing
     * on any screen accounts for the loss. Nothing forbade that — and the ledger
     * property tests always generate a destination, so the invariant they exist
     * to protect had a hole underneath them.
     *
     * Checked on the **write** paths rather than in `init` on purpose. A row
     * already in the database that violates this must still be readable: reads go
     * through `toDomain` inside a Room `Flow`, so throwing there would take out
     * every row in the query and the screen with it, which is a far worse failure
     * than the one being guarded against.
     */
    val movesMoneyCoherently: Boolean
        get() = if (jenis == Jenis.PINDAH_DOMPET) walletTujuanId != null else walletTujuanId == null

    val isDeleted: Boolean get() = deletedAt != null
}
