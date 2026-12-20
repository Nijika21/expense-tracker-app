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
    val reportedBalance: Long? = null,
    val biayaAdmin: Long = 0L,
    val originalAmount: Long? = null,
    val currencyCode: String? = null,
    val pocketMoveFrom: String? = null,
    val pocketMoveTo: String? = null,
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

internal const val RP_AMOUNT = """((?:Rp\.?|IDR)\s*[\d.,]*\d)"""

private val reportedBalanceRegex = Regex(
    """(?:sisa\s+saldo|saldo\s+(?:saat\s+ini|akhir|tersisa|sekarang|kamu\s+sekarang)|(?:remaining|current)\s+balance)(?:\s+sebesar)?[:\s]+(?:Rp\.?|IDR)\s*([\d.,]*\d)""",
    RegexOption.IGNORE_CASE,
)

/** Extracts an optional bank-reported balance (`"Saldo saat ini sebesar Rp39.500"`). */
internal fun extractReportedBalance(body: String): Long? {
    val match = reportedBalanceRegex.find(body) ?: return null
    return com.nijika21.yourmoney.domain.money.AmountNormalizer.parse(match.groupValues[1])
}

/** Strips `"Saldo saat ini Rp..."` clauses so secondary balance figures are never parsed as amounts. */
internal fun stripReportedBalanceClause(body: String): String =
    reportedBalanceRegex.replace(body, " ").trim()

/** Trims trailing punctuation, emojis, and whitespace from extracted merchant/counterparty names. */
internal fun trimTrailingNoise(raw: String): String {
    var end = raw.length
    while (end > 0) {
        val cp = Character.codePointBefore(raw, end)
        val count = Character.charCount(cp)
        val type = Character.getType(cp)
        val isNoise = Character.isWhitespace(cp) ||
            cp == '.'.code || cp == ','.code || cp == '!'.code || cp == '?'.code ||
            cp == 0xFE0F || cp == 0xFE0E ||
            type == Character.OTHER_SYMBOL.toInt() ||
            type == Character.MODIFIER_SYMBOL.toInt() ||
            type == Character.FORMAT.toInt()
        if (!isNoise) break
        end -= count
    }
    return raw.substring(0, end).trim()
}

/** Joins non-blank `bigText` and `text` with a newline, deduplicating identical values. */
internal fun RawNotification.body(): String? =
    listOfNotNull(
        bigText?.takeIf { it.isNotBlank() },
        text?.takeIf { it.isNotBlank() },
    ).distinct()
        .joinToString(separator = "\n")
        .takeIf { it.isNotBlank() }
