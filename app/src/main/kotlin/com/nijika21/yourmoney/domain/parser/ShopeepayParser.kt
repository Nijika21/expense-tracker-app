package com.nijika21.yourmoney.domain.parser

import com.nijika21.yourmoney.domain.capture.SensitiveContentGuard
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.money.AmountNormalizer

/** Parses ShopeePay top-ups, payments, and transfers while extracting reported balances. */
class ShopeepayParser : NotificationParser {

    override val id: String = "shopeepay"
    override val version: Int = 2
    override val packages: Set<String> = setOf("com.shopeepay.id", "com.shopee.id")

    override fun parse(raw: RawNotification): ParseOutcome {
        if (raw.packageName !in packages) return ParseOutcome.NotMine
        if (SensitiveContentGuard.isSensitive(raw.title, raw.text, raw.bigText)) return ParseOutcome.Ignored
        if (SensitiveContentGuard.isFailedAttempt(raw.title, raw.text, raw.bigText)) return ParseOutcome.Ignored

        val body = raw.body() ?: return ParseOutcome.NotMine
        val balance = extractReportedBalance(body)
        val cleanBody = stripReportedBalanceClause(body)

        topup.find(cleanBody)?.let { match ->
            val nominal = AmountNormalizer.parse(match.groupValues[1]) ?: return ParseOutcome.NotMine
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.MASUK,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.SHOPEEPAY,
                    keterangan = "Isi saldo",
                    transferCandidate = true,
                    reportedBalance = balance,
                ),
            )
        }

        paymentOut.find(cleanBody)?.let { match ->
            val nominal = AmountNormalizer.parse(match.groupValues[1]) ?: return ParseOutcome.NotMine
            val merchant = trimTrailingNoise(match.groupValues[2]).ifEmpty { "Pembayaran ShopeePay" }
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.KELUAR,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.SHOPEEPAY,
                    keterangan = merchant,
                    transferCandidate = false,
                    reportedBalance = balance,
                ),
            )
        }

        transferOut.find(cleanBody)?.let { match ->
            val nominal = AmountNormalizer.parse(match.groupValues[1]) ?: return ParseOutcome.NotMine
            val recipient = trimTrailingNoise(match.groupValues[2]).ifEmpty { "Transfer keluar" }
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.KELUAR,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.SHOPEEPAY,
                    keterangan = recipient,
                    transferCandidate = true,
                    reportedBalance = balance,
                ),
            )
        }

        transferIn.find(cleanBody)?.let { match ->
            val nominal = AmountNormalizer.parse(match.groupValues[1]) ?: return ParseOutcome.NotMine
            val sender = trimTrailingNoise(match.groupValues[2]).ifEmpty { "Transfer masuk" }
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.MASUK,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.SHOPEEPAY,
                    keterangan = sender,
                    transferCandidate = true,
                    reportedBalance = balance,
                ),
            )
        }

        return ParseOutcome.NotMine
    }

    private companion object {
        val topup = Regex(
            """Pengisian\s+saldo\s+sebesar\s+$RP_AMOUNT\s+telah\s+ditambahkan""",
            RegexOption.IGNORE_CASE,
        )
        val paymentOut = Regex(
            """(?:Pembayaran|Kamu\s+telah\s+membayar)(?:\s+sebesar)?\s+$RP_AMOUNT(?:\s+(?:ke|di|untuk)\s+([^.\n]+?))?(?:\s+(?:telah\s+)?berhasil|\s+sukses|\.|$)""",
            RegexOption.IGNORE_CASE,
        )
        val transferOut = Regex(
            """Transfer(?:\s+sebesar)?\s+$RP_AMOUNT\s+ke\s+([^.\n]+?)(?:\s+(?:telah\s+)?berhasil|\.|$)""",
            RegexOption.IGNORE_CASE,
        )
        val transferIn = Regex(
            """(?:Kamu\s+menerima|Dana\s+sebesar)\s+$RP_AMOUNT(?:\s+dari\s+([^.\n]+?))?(?:\s+(?:telah\s+)?(?:masuk|diterima)|\.|$)""",
            RegexOption.IGNORE_CASE,
        )
    }
}
