package com.nijika21.yourmoney.domain.parser

import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.money.AmountNormalizer

/** Parses standalone GoPay outgoing transfers and merchant payments. */
class GopayParser : NotificationParser {

    override val id: String = "gopay"
    override val version: Int = 1
    override val packages: Set<String> = setOf("com.gojek.gopay")

    override fun parse(raw: RawNotification): ParseOutcome {
        val body = raw.body() ?: return ParseOutcome.NotMine

        transferOut.find(body)?.let { match ->
            val nominal = AmountNormalizer.parse(match.groupValues[1]) ?: return ParseOutcome.NotMine
            val recipient = match.groupValues[2].trim().ifEmpty { return ParseOutcome.NotMine }
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.KELUAR,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.GOPAY,
                    keterangan = recipient,
                    transferCandidate = true,
                ),
            )
        }

        merchantPayment.find(body)?.let { match ->
            val nominal = AmountNormalizer.parse(match.groupValues[1]) ?: return ParseOutcome.NotMine
            val merchant = match.groupValues[2].trim().ifEmpty { return ParseOutcome.NotMine }
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.KELUAR,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.GOPAY,
                    keterangan = merchant,
                    transferCandidate = false,
                ),
            )
        }

        return ParseOutcome.NotMine
    }

    private companion object {
        val transferOut = Regex(
            """$RP_AMOUNT\s+udah\s+dikirim\s+ke\s+([^.\n]+)""",
            RegexOption.IGNORE_CASE,
        )

        val merchantPayment = Regex(
            """barusan\s+bayar\s+$RP_AMOUNT\s+ke\s+([^.\n]+)""",
            RegexOption.IGNORE_CASE,
        )
    }
}
