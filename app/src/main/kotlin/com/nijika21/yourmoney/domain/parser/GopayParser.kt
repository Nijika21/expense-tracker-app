package com.nijika21.yourmoney.domain.parser

import com.nijika21.yourmoney.domain.capture.SensitiveContentGuard
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.money.AmountNormalizer

/** Parses GoPay standalone and Gojek app outgoing/incoming transfers, top-ups, and payments. */
class GopayParser : NotificationParser {

    override val id: String = "gopay"
    override val version: Int = 2
    override val packages: Set<String> = setOf("com.gojek.gopay", "com.gojek.app")

    override fun parse(raw: RawNotification): ParseOutcome {
        if (raw.packageName !in packages) return ParseOutcome.NotMine
        if (SensitiveContentGuard.isSensitive(raw.title, raw.text, raw.bigText)) return ParseOutcome.Ignored
        if (SensitiveContentGuard.isFailedAttempt(raw.title, raw.text, raw.bigText)) return ParseOutcome.Ignored

        val body = raw.body() ?: return ParseOutcome.NotMine
        val balance = extractReportedBalance(body)

        transferOut.find(body)?.let { match ->
            val nominal = AmountNormalizer.parse(match.groupValues[1]) ?: return ParseOutcome.NotMine
            val recipient = trimTrailingNoise(match.groupValues[2]).ifEmpty { return ParseOutcome.NotMine }
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.KELUAR,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.GOPAY,
                    keterangan = recipient,
                    transferCandidate = true,
                    reportedBalance = balance,
                ),
            )
        }

        merchantPayment.find(body)?.let { match ->
            val nominal = AmountNormalizer.parse(match.groupValues[1]) ?: return ParseOutcome.NotMine
            val merchant = trimTrailingNoise(match.groupValues[2]).ifEmpty { return ParseOutcome.NotMine }
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.KELUAR,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.GOPAY,
                    keterangan = merchant,
                    transferCandidate = false,
                    reportedBalance = balance,
                ),
            )
        }

        transferIn.find(body)?.let { match ->
            val nominal = AmountNormalizer.parse(match.groupValues[1]) ?: return ParseOutcome.NotMine
            val sender = trimTrailingNoise(match.groupValues[2]).ifEmpty { "Transfer masuk" }
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.MASUK,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.GOPAY,
                    keterangan = sender,
                    transferCandidate = true,
                    reportedBalance = balance,
                ),
            )
        }

        topUpIn.find(body)?.let { match ->
            val nominal = AmountNormalizer.parse(match.groupValues[1]) ?: return ParseOutcome.NotMine
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.MASUK,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.GOPAY,
                    keterangan = "Top up GoPay",
                    transferCandidate = true,
                    reportedBalance = balance,
                ),
            )
        }

        return ParseOutcome.NotMine
    }

    private companion object {
        val transferOut = Regex(
            """$RP_AMOUNT\s+(?:udah|sudah|berhasil)\s+dikirim\s+ke\s+([^.\n]+)""",
            RegexOption.IGNORE_CASE,
        )
        val merchantPayment = Regex(
            """(?:barusan\s+bayar|pembayaran(?:\s+sebesar)?)\s+$RP_AMOUNT\s+(?:ke|di)\s+([^.\n]+)""",
            RegexOption.IGNORE_CASE,
        )
        val transferIn = Regex(
            """(?:kamu\s+menerima|terima|diterima)\s+$RP_AMOUNT(?:\s+dari\s+([^.\n]+?))?(?:\s+via\s+|\.|$)""",
            RegexOption.IGNORE_CASE,
        )
        val topUpIn = Regex(
            """(?:top[\s-]*up|isi\s+saldo)\s+(?:gopay\s+)?(?:sebesar\s+)?$RP_AMOUNT\s+(?:udah\s+masuk|berhasil|sukses)""",
            RegexOption.IGNORE_CASE,
        )
    }
}
