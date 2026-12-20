package com.nijika21.yourmoney.domain.parser

import com.nijika21.yourmoney.domain.capture.SensitiveContentGuard
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.money.CurrencyFormat
import java.util.Locale

/**
 * Parses PayPal (`com.paypal.android.p2pmobile`) payment, transfer, and refund notifications
 * across supported currencies, storing foreign amounts with an IDR estimate snapshot.
 */
class PayPalParser : NotificationParser {

    override val id: String = "paypal"
    override val version: Int = 1
    override val packages: Set<String> = setOf("com.paypal.android.p2pmobile")

    override fun parse(raw: RawNotification): ParseOutcome {
        if (raw.packageName !in packages) return ParseOutcome.NotMine
        if (SensitiveContentGuard.isSensitive(raw.title, raw.text, raw.bigText)) return ParseOutcome.Ignored
        if (SensitiveContentGuard.isFailedAttempt(raw.title, raw.text, raw.bigText)) return ParseOutcome.Ignored

        val body = raw.body() ?: return ParseOutcome.NotMine
        val title = raw.title?.trim().orEmpty()
        val cleanBody = body.replace(multiSpace, " ").trim()
        val combined = listOfNotNull(
            title.takeIf { it.isNotEmpty() },
            cleanBody,
        ).joinToString(" ")

        if (promoNoise.containsMatchIn(combined)) return ParseOutcome.Ignored

        val (currencyCode, amountText) = extractAmount(combined) ?: return ParseOutcome.NotMine
        val minor = CurrencyFormat.parseDecimalInputToMinor(amountText, currencyCode) ?: return ParseOutcome.NotMine
        if (minor <= 0L) return ParseOutcome.NotMine

        val jenis = resolveDirection(title, cleanBody) ?: return ParseOutcome.NotMine
        val counterparty = extractCounterparty(cleanBody, jenis)
            ?: extractCounterparty(combined, jenis)
            ?: "PayPal"

        val isForeign = CurrencyFormat.isForeign(currencyCode)
        val nominalIdr = if (isForeign) {
            CurrencyFormat.toIdr(minor, currencyCode, CurrencyFormat.defaultRateFor(currencyCode))
        } else {
            minor
        }

        return ParseOutcome.Parsed(
            ParsedTransaction(
                jenis = jenis,
                nominal = nominalIdr,
                waktu = raw.postTime,
                walletId = WalletIds.PAYPAL,
                keterangan = counterparty,
                transferCandidate = false,
                originalAmount = if (isForeign) minor else null,
                currencyCode = if (isForeign) currencyCode else null,
            ),
        )
    }

    private fun extractAmount(text: String): Pair<String, String>? {
        val prefix = prefixAmountRegex.find(text)
        val suffix = suffixAmountRegex.find(text)
        return when {
            prefix != null && (suffix == null || prefix.range.first <= suffix.range.first) -> {
                val code = tokenToCurrency(prefix.groupValues[1]) ?: return null
                code to prefix.groupValues[2]
            }
            suffix != null -> {
                val code = tokenToCurrency(suffix.groupValues[2]) ?: return null
                code to suffix.groupValues[1]
            }
            else -> null
        }
    }

    private fun tokenToCurrency(token: String): String? = when (token.uppercase(Locale.ROOT)) {
        "US$", "$", "USD" -> "USD"
        "EUR", "€" -> "EUR"
        "GBP", "£" -> "GBP"
        "S$", "SGD" -> "SGD"
        "RM", "MYR" -> "MYR"
        "A$", "AUD" -> "AUD"
        "JPY", "¥" -> "JPY"
        "IDR", "RP", "RP." -> "IDR"
        else -> null
    }

    private fun resolveDirection(title: String, cleanBody: String): Jenis? {
        val bodyOut = outflowCue.containsMatchIn(cleanBody)
        val bodyIn = inflowCue.containsMatchIn(cleanBody)
        val titleOut = title.isNotEmpty() && outflowCue.containsMatchIn(title)
        val titleIn = title.isNotEmpty() && inflowCue.containsMatchIn(title)
        val anyOut = bodyOut || titleOut
        val anyIn = bodyIn || titleIn
        return when {
            anyOut && !anyIn -> Jenis.KELUAR
            anyIn && !anyOut -> Jenis.MASUK
            anyOut && anyIn && titleOut && !titleIn -> Jenis.KELUAR
            anyOut && anyIn && titleIn && !titleOut -> Jenis.MASUK
            else -> null
        }
    }

    private fun extractCounterparty(text: String, jenis: Jenis): String? {
        val candidate = if (jenis == Jenis.MASUK) {
            senderBeforeSentYou.find(text)?.groupValues?.get(1)
                ?: inCounterparty.find(text)?.groupValues?.get(1)
        } else {
            outCounterparty.find(text)?.groupValues?.get(1)
                ?: outFromCounterparty.find(text)?.groupValues?.get(1)
        } ?: return null

        val cleaned = trimTrailingNoise(candidate).take(40).trim()
        if (cleaned.length < 2) return null
        if (cleaned.lowercase(Locale.ROOT) in ignoredCounterparties) return null
        return cleaned
    }

    private companion object {
        val multiSpace = Regex("""\s+""")

        val promoNoise = Regex(
            """\b(?:cashback|rewards?|special\s+offer|deals?|promo|save\s+up\s+to|verify\s+your\s+email|confirm\s+your\s+email|track\s+your\s+package|terms\s+and\s+conditions|policy\s+update)\b""",
            RegexOption.IGNORE_CASE,
        )

        val prefixAmountRegex = Regex(
            """(?<![A-Za-z])(US\$|S\$|A\$|USD|EUR|GBP|SGD|MYR|AUD|JPY|IDR|RM|Rp\.?|\$|€|£|¥)\s*(\d+(?:[.,]\d+)*)""",
            RegexOption.IGNORE_CASE,
        )
        val suffixAmountRegex = Regex(
            """(\d+(?:[.,]\d+)*)\s+(USD|EUR|GBP|SGD|MYR|AUD|JPY|IDR)\b""",
            RegexOption.IGNORE_CASE,
        )

        val outflowCue = Regex(
            """\b(?:you\s+sent|you\s+paid|payment\s+(?:of\s+.*?\s+)?to|authorized\s+a\s+payment|purchase\s+(?:at|from)|charged|sent\s+a\s+payment|anda\s+mengirim|anda\s+membayar|pembayaran\s+.*?\s+ke)\b""",
            RegexOption.IGNORE_CASE,
        )
        val inflowCue = Regex(
            """\b(?:sent\s+you|you\s+received|you(?:'ve|\s+have)\s+got\s+money|refund(?:ed)?|received\s+a\s+payment|credited|anda\s+menerima|mengirimkan\s+anda|pengembalian\s+dana)\b""",
            RegexOption.IGNORE_CASE,
        )

        val senderBeforeSentYou = Regex(
            """^(.+?)\s+(?:sent\s+you|mengirimkan\s+anda)\b""",
            RegexOption.IGNORE_CASE,
        )
        val inCounterparty = Regex(
            """\b(?:from|dari)\s+([A-Za-z0-9&.'\-@][A-Za-z0-9&.'\-@ ]{0,45}?)(?=\s+(?:for|on|via|of|using|sebesar|pada|untuk|melalui|with|in|has|is|succeeded|completed|berhasil)\b|[,.!()\n]|$)""",
            RegexOption.IGNORE_CASE,
        )
        val outCounterparty = Regex(
            """\b(?:to|at|ke|kepada|di)\s+([A-Za-z0-9&.'\-@][A-Za-z0-9&.'\-@ ]{0,45}?)(?=\s+(?:for|on|via|of|using|sebesar|pada|untuk|melalui|with|in|has|is|succeeded|completed|berhasil|charged|was)\b|[,.!()\n]|$)""",
            RegexOption.IGNORE_CASE,
        )
        val outFromCounterparty = Regex(
            """\bfrom\s+([A-Za-z0-9&.'\-@][A-Za-z0-9&.'\-@ ]{0,45}?)(?=\s+(?:for|on|via|of|using|with|in|has|is|succeeded|completed|charged|was)\b|[,.!()\n]|$)""",
            RegexOption.IGNORE_CASE,
        )

        val ignoredCounterparties = setOf("you", "your", "anda", "kamu", "your account")
    }
}
