package com.nijika21.yourmoney.domain.parser

import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.RawNotification

/**
 * What one parser made of one captured notification (TDD §3.4).
 *
 * Three outcomes, not two. `Ignored` and `NotMine` look alike from the call site
 * and mean opposite things: `Ignored` is *"I recognise this and it is not
 * money"* — a promo, an OTP, a balance blurb — and ends the matter. `NotMine` is
 * *"I have never seen this wording"*, which has to stay visible, because that is
 * how a bank quietly rewording its copy gets noticed instead of silently
 * dropping transactions.
 */
sealed interface ParseOutcome {
    data class Parsed(val tx: ParsedTransaction) : ParseOutcome

    /** Recognised and deliberately dropped — promo, OTP, balance info. */
    data object Ignored : ParseOutcome

    /** Not this parser's wording. The next parser gets a turn. */
    data object NotMine : ParseOutcome
}

/**
 * A transaction as a parser sees it, before the ledger gets involved.
 *
 * Deliberately *not* a [com.nijika21.yourmoney.domain.model.Transaction]: it has
 * no id, no timestamps of its own and no provenance, because none of those are
 * the parser's to decide. Keeping them out means a parser cannot accidentally
 * mint a row that bypasses the repository's write path.
 */
data class ParsedTransaction(
    val jenis: Jenis,
    /** Whole rupiah, non-negative — direction lives in [jenis] (§2.3). */
    val nominal: Long,
    /** Epoch millis, taken from the notification's own post time. */
    val waktu: Long,
    val walletId: String,
    /** Set only when the parser already knows both sides, as an ATM does. */
    val walletTujuanId: String? = null,
    /** Merchant or counterparty. Parser-owned; a re-run may rewrite it (§6.8). */
    val keterangan: String,
    /**
     * Whether this row should be offered to the transfer matcher (§3.5) — an
     * outflow from a bank, or an inflow to an e-wallet. A merchant payment is
     * not a candidate no matter how the amounts line up, which is what stops the
     * matcher from inventing a transfer out of two unrelated purchases.
     */
    val transferCandidate: Boolean = false,
) {
    init {
        require(nominal >= 0) { "nominal must be non-negative, was $nominal" }
    }
}

/**
 * Strategy keyed by package name (TDD §3.4). Every parser is a small ordered set
 * of wordings actually seen on hardware plus [
 * com.nijika21.yourmoney.domain.money.AmountNormalizer]; none of them invent a
 * format, because a parser written against a guessed wording is the wasted work
 * the M1-before-M3 ordering exists to prevent.
 *
 * [version] is bumped on every behaviour change. It is stored on each produced
 * row alongside [id] and the raw's id, and that triple is what makes it possible
 * to re-run a fixed parser over history and repair the ledger.
 */
interface NotificationParser {
    /** Stable across versions — `"bca"`, not `"bca.v2"`. */
    val id: String
    val version: Int
    val packages: Set<String>
    fun parse(raw: RawNotification): ParseOutcome
}

/**
 * The text every parser searches: **both** fields, not the better one.
 *
 * `bigText` usually contains `text` and then some, which is why picking it alone
 * looked safe. `BigTextStyle` does not guarantee it, though — a source is free to
 * put the receipt in `text` and a call to action in `bigText`, and a parser
 * reading only `bigText` would then never see the transaction at all. It would
 * fail safe, into UNRECOGNIZED, but a row nobody notices sitting in a queue is
 * still a row missing from the ledger.
 *
 * Joined with a newline rather than a space so nothing can match across the seam,
 * and de-duplicated for the common case where the two are identical.
 */
internal fun RawNotification.body(): String? =
    listOfNotNull(
        bigText?.takeIf { it.isNotBlank() },
        text?.takeIf { it.isNotBlank() },
    ).distinct()
        .joinToString(separator = "\n")
        .takeIf { it.isNotBlank() }
