package com.nijika21.yourmoney.domain.parser

import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.RawNotification

/** Result of attempting to parse a captured notification. */
sealed interface ParseOutcome {
    data class Parsed(val tx: ParsedTransaction) : ParseOutcome
    data object Ignored : ParseOutcome
    data object NotMine : ParseOutcome
}

/** Parser output before the repository attaches IDs, provenance, and timestamps. */
data class ParsedTransaction(
    val jenis: Jenis,
    val nominal: Long,
    val waktu: Long,
    val walletId: String,
    val walletTujuanId: String? = null,
    val keterangan: String,
    val transferCandidate: Boolean = false,
) {
    init {
        require(nominal >= 0) { "nominal must be non-negative, was $nominal" }
    }
}

/** Package-scoped notification parser strategy. */
interface NotificationParser {
    val id: String
    val version: Int
    val packages: Set<String>
    fun parse(raw: RawNotification): ParseOutcome
}

internal const val RP_AMOUNT = """(Rp\s*[\d.,]*\d)"""

/** Joins non-blank `bigText` and `text` with a newline, deduplicating identical values. */
internal fun RawNotification.body(): String? =
    listOfNotNull(
        bigText?.takeIf { it.isNotBlank() },
        text?.takeIf { it.isNotBlank() },
    ).distinct()
        .joinToString(separator = "\n")
        .takeIf { it.isNotBlank() }
