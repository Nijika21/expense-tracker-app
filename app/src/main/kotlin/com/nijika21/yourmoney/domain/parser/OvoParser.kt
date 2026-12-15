package com.nijika21.yourmoney.domain.parser

import com.nijika21.yourmoney.domain.capture.SensitiveContentGuard
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.money.AmountNormalizer

/** Parses OVO top-up, top-up fee, and merchant payment notifications. */
class OvoParser : NotificationParser {

    override val id: String = "ovo"
    override val version: Int = 1
    override val packages: Set<String> = setOf("ovo.id")

    override fun parse(raw: RawNotification): ParseOutcome {
        if (raw.packageName !in packages) return ParseOutcome.NotMine
        if (SensitiveContentGuard.isSensitive(raw.title, raw.text, raw.bigText)) return ParseOutcome.Ignored
        if (SensitiveContentGuard.isFailedAttempt(raw.title, raw.text, raw.bigText)) return ParseOutcome.Ignored

        val body = raw.body() ?: return ParseOutcome.NotMine

        // Check fee before topup because fee copy also mentions "top up".
        topupFee.find(body)?.let { match ->
            val nominal = AmountNormalizer.parse(match.groupValues[1]) ?: return ParseOutcome.NotMine
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.KELUAR,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.OVO,
                    keterangan = "Biaya top up",
                    transferCandidate = false,
                ),
            )
        }

        topup.find(body)?.let { match ->
            val nominal = AmountNormalizer.parse(match.groupValues[1]) ?: return ParseOutcome.NotMine
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.MASUK,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.OVO,
                    keterangan = "Top up",
                    transferCandidate = true,
                ),
            )
        }

        payment.find(body)?.let { match ->
            val nominal = AmountNormalizer.parse(match.groupValues[1]) ?: return ParseOutcome.NotMine
            val merchant = match.groupValues[2].trim().ifEmpty { return ParseOutcome.NotMine }
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.KELUAR,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.OVO,
                    keterangan = merchant,
                    transferCandidate = false,
                ),
            )
        }

        return ParseOutcome.NotMine
    }

    private companion object {
        val topup = Regex(
            """Top\s*up\s+sebesar\s+$RP_AMOUNT\b[^\n]*berhasil""",
            RegexOption.IGNORE_CASE,
        )

        val topupFee = Regex(
            """$RP_AMOUNT\s+telah\s+dipotong\s+dari\s+OVO\s+Cash""",
            RegexOption.IGNORE_CASE,
        )

        val payment = Regex(
            """pembayaran\s+sebesar\s+$RP_AMOUNT\s+di\s+(.+?)\s+telah\s+berhasil""",
            RegexOption.IGNORE_CASE,
        )
    }
}
