package com.nijika21.yourmoney.domain.parser

import com.nijika21.yourmoney.domain.capture.SensitiveContentGuard
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.money.AmountNormalizer

/**
 * Parses DANA (`id.dana`) incoming/outgoing transfers, merchant payments, and top-ups,
 * filtering quest/loyalty/promo noise while letting amount-less QRIS notices route to review.
 */
class DanaParser : NotificationParser {

    override val id: String = "dana"
    override val version: Int = 1
    override val packages: Set<String> = setOf("id.dana")

    override fun parse(raw: RawNotification): ParseOutcome {
        if (raw.packageName !in packages) return ParseOutcome.NotMine
        if (SensitiveContentGuard.isSensitive(raw.title, raw.text, raw.bigText)) return ParseOutcome.Ignored
        if (SensitiveContentGuard.isFailedAttempt(raw.title, raw.text, raw.bigText)) return ParseOutcome.Ignored

        val body = raw.body() ?: return ParseOutcome.NotMine
        val clean = body.replace(multiSpace, " ").trim()

        incomingTransfer.find(clean)?.let { m ->
            val nominal = AmountNormalizer.parse(m.groupValues[1]) ?: return ParseOutcome.NotMine
            val sender = trimTrailingNoise(m.groupValues[2]).ifEmpty { "Transfer masuk" }
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.MASUK,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.DANA,
                    keterangan = sender,
                    transferCandidate = true,
                ),
            )
        }

        outgoingPayment.find(clean)?.let { m ->
            val nominal = AmountNormalizer.parse(m.groupValues[1]) ?: return ParseOutcome.NotMine
            val merchant = trimTrailingNoise(m.groupValues[2]).ifEmpty { "Pembayaran DANA" }
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.KELUAR,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.DANA,
                    keterangan = merchant,
                    transferCandidate = false,
                ),
            )
        }

        outgoingTransfer.find(clean)?.let { m ->
            val nominal = AmountNormalizer.parse(m.groupValues[1]) ?: return ParseOutcome.NotMine
            val recipient = trimTrailingNoise(m.groupValues[2]).ifEmpty { "Transfer keluar" }
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.KELUAR,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.DANA,
                    keterangan = recipient,
                    transferCandidate = true,
                ),
            )
        }

        incomingTopUp.find(clean)?.let { m ->
            val nominal = AmountNormalizer.parse(m.groupValues[1]) ?: return ParseOutcome.NotMine
            val src = trimTrailingNoise(m.groupValues[2]).ifEmpty { "Isi saldo DANA" }
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.MASUK,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.DANA,
                    keterangan = src,
                    transferCandidate = true,
                ),
            )
        }

        enIncoming.find(clean)?.let { m ->
            val nominal = AmountNormalizer.parse(m.groupValues[1]) ?: return ParseOutcome.NotMine
            val sender = trimTrailingNoise(m.groupValues[2]).ifEmpty { "Transfer masuk" }
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.MASUK,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.DANA,
                    keterangan = sender,
                    transferCandidate = true,
                ),
            )
        }

        enOutgoingPayment.find(clean)?.let { m ->
            val nominal = AmountNormalizer.parse(m.groupValues[1]) ?: return ParseOutcome.NotMine
            val merchant = trimTrailingNoise(m.groupValues[2]).ifEmpty { "Pembayaran DANA" }
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.KELUAR,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.DANA,
                    keterangan = merchant,
                    transferCandidate = false,
                ),
            )
        }

        // Amount-less real transactions (QRIS coin claim / PLN token) route to review instead of promo drop.
        if (qrisNoAmount.containsMatchIn(clean) || plnTokenNoAmount.containsMatchIn(clean)) {
            return ParseOutcome.NotMine
        }

        val combined = listOfNotNull(raw.title, clean).joinToString(" ")
        if (loyaltyNoise.any { it.containsMatchIn(combined) }) {
            return ParseOutcome.Ignored
        }

        return ParseOutcome.NotMine
    }

    private companion object {
        val multiSpace = Regex("""\s+""")
        val incomingTransfer = Regex(
            """$RP_AMOUNT\s+(?:telah\s+diterima|masuk\s+ke\s+DANA(?:\s+kamu)?)\s+dari\s+(.+)""",
            RegexOption.IGNORE_CASE,
        )
        val outgoingPayment = Regex(
            """Pembayaran\s+$RP_AMOUNT\s+ke\s+(.+?)\s+berhasil""",
            RegexOption.IGNORE_CASE,
        )
        val outgoingTransfer = Regex(
            """(?:Kirim\s+uang|Transfer)\s+$RP_AMOUNT\s+ke\s+(.+?)\s+berhasil""",
            RegexOption.IGNORE_CASE,
        )
        val incomingTopUp = Regex(
            """(?:Isi\s+Saldo|Top[\s-]*up)\s+$RP_AMOUNT(?:\s+dari\s+(.+?))?\s+berhasil""",
            RegexOption.IGNORE_CASE,
        )
        val enIncoming = Regex(
            """You(?:'ve|\s+have)?\s+received\s+$RP_AMOUNT\s+from\s+(.+)""",
            RegexOption.IGNORE_CASE,
        )
        val enOutgoingPayment = Regex(
            """Payment\s+of\s+$RP_AMOUNT\s+to\s+(.+?)\s+successful""",
            RegexOption.IGNORE_CASE,
        )
        val qrisNoAmount = Regex("""Transaksi\s+QRIS[\w-]*\s+berhasil""", RegexOption.IGNORE_CASE)
        val plnTokenNoAmount = Regex("""bought\s+electricity\s+token""", RegexOption.IGNORE_CASE)
        val loyaltyNoise = listOf(
            Regex("""\b(?:quest|misi\s+selesai|a\+\s*rewards|dana\s+cicil|joy\s+games|alipay\+|fitur\s+komunitas)\b""", RegexOption.IGNORE_CASE),
            Regex("""\b(?:menangin|klaim\s+hadiah|bonus\s+beans|dana\s+kaget)\b""", RegexOption.IGNORE_CASE),
        )
    }
}
