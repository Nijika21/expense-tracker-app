package com.nijika21.yourmoney.domain.parser

import com.nijika21.yourmoney.domain.model.RawNotification

/**
 * One pass of the registry: what was decided, and who decided it.
 *
 * [parser] is null exactly when [outcome] is [ParseOutcome.NotMine], because
 * nobody claimed the wording. Everywhere else it is the parser whose id and
 * version go onto the produced row — that provenance is what makes it possible
 * to re-run a fixed parser over history and repair the ledger (§3.4).
 */
data class ParseAttempt(
    val parser: NotificationParser?,
    val outcome: ParseOutcome,
)

/**
 * Picks the parsers that claim a package and asks them in order; the first
 * [ParseOutcome.Parsed] or [ParseOutcome.Ignored] wins (TDD §3.4).
 *
 * A [ParseOutcome.NotMine] result from here means *nobody* recognised the
 * wording. That is not a failure to hide — it is the work queue §3.3 describes,
 * and the reason raws are stored before parsing in the first place.
 *
 * The parser list is a constructor parameter so a test can run one parser in
 * isolation without the others' patterns interfering.
 */
class ParserRegistry(
    private val parsers: List<NotificationParser> = defaultParsers,
) {

    fun forPackage(packageName: String): List<NotificationParser> =
        parsers.filter { packageName in it.packages }

    fun parse(raw: RawNotification): ParseAttempt {
        for (parser in forPackage(raw.packageName)) {
            val outcome = parser.parse(raw)
            if (outcome !is ParseOutcome.NotMine) return ParseAttempt(parser, outcome)
        }
        return ParseAttempt(parser = null, outcome = ParseOutcome.NotMine)
    }

    companion object {
        val defaultParsers: List<NotificationParser> = listOf(
            BcaParser(),
            GopayParser(),
            OvoParser(),
            ShopeepayParser(),
            DanaParser(),
            JagoParser(),
            LivinParser(),
            BrimoParser(),
            WondrBniParser(),
            SeaBankParser(),
            BluParser(),
            JeniusParser(),
            BsiParser(),
            LinkAjaParser(),
            PayPalParser(),
        )
    }
}
