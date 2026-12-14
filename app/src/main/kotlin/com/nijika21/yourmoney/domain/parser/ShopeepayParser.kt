package com.nijika21.yourmoney.domain.parser

import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.money.AmountNormalizer

/** Parses ShopeePay top-up notifications from standalone ShopeePay and Shopee. */
class ShopeepayParser : NotificationParser {

    override val id: String = "shopeepay"
    override val version: Int = 1
    override val packages: Set<String> = setOf("com.shopeepay.id", "com.shopee.id")

    override fun parse(raw: RawNotification): ParseOutcome {
        val body = raw.body() ?: return ParseOutcome.NotMine
        val match = topup.find(body) ?: return ParseOutcome.NotMine
        val nominal = AmountNormalizer.parse(match.groupValues[1]) ?: return ParseOutcome.NotMine

        return ParseOutcome.Parsed(
            ParsedTransaction(
                jenis = Jenis.MASUK,
                nominal = nominal,
                waktu = raw.postTime,
                walletId = WalletIds.SHOPEEPAY,
                keterangan = "Isi saldo",
                transferCandidate = true,
            ),
        )
    }

    private companion object {
        val topup = Regex(
            """Pengisian\s+saldo\s+sebesar\s+$RP_AMOUNT\s+telah\s+ditambahkan""",
            RegexOption.IGNORE_CASE,
        )
    }
}
