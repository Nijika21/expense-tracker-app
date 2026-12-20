package com.nijika21.yourmoney.domain.parser

import com.nijika21.yourmoney.domain.capture.SensitiveContentGuard
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.money.AmountNormalizer

/**
 * Parses Bank Jago (`com.jago.digitalBanking`) EN/ID transfers, QRIS payments, e-wallet top-ups,
 * and internal pocket moves as `PINDAH_DOMPET` (never `KELUAR`), while ignoring GoPay Tabungan spends.
 */
class JagoParser : NotificationParser {

    override val id: String = "jago"
    override val version: Int = 1
    override val packages: Set<String> = setOf("com.jago.digitalBanking")

    override fun parse(raw: RawNotification): ParseOutcome {
        if (raw.packageName !in packages) return ParseOutcome.NotMine
        if (SensitiveContentGuard.isSensitive(raw.title, raw.text, raw.bigText)) return ParseOutcome.Ignored
        if (SensitiveContentGuard.isFailedAttempt(raw.title, raw.text, raw.bigText)) return ParseOutcome.Ignored

        val body = raw.body() ?: return ParseOutcome.NotMine
        val clean = stripFooters(body)

        // Ignore GoPay Tabungan sub-pocket spend to prevent double counting.
        if (gopayTabunganSpend.containsMatchIn(clean)) return ParseOutcome.Ignored
        matchPocketMoveBetween(clean)?.let { (amountRaw, srcRaw, dstRaw) ->
            val nominal = AmountNormalizer.parse(amountRaw) ?: return ParseOutcome.Ignored
            val src = cleanPocketName(srcRaw)
            val dst = cleanPocketName(dstRaw)
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.PINDAH_DOMPET,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.JAGO,
                    walletTujuanId = WalletIds.JAGO,
                    keterangan = "$src \u2192 $dst",
                    transferCandidate = false,
                    pocketMoveFrom = src,
                    pocketMoveTo = dst,
                ),
            )
        }
        if (pocketMoveOutOf.containsMatchIn(clean)) return ParseOutcome.Ignored

        enTransferIn.find(clean)?.let { m ->
            val sender = trimTrailingNoise(m.groupValues[1]).ifEmpty { "Transfer masuk" }
            val nominal = AmountNormalizer.parse(m.groupValues[2]) ?: return ParseOutcome.NotMine
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.MASUK,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.JAGO,
                    keterangan = sender,
                    transferCandidate = true,
                ),
            )
        }

        enReceived.find(clean)?.let { m ->
            val nominal = AmountNormalizer.parse(m.groupValues[1]) ?: return ParseOutcome.NotMine
            val sender = trimTrailingNoise(m.groupValues[2]).ifEmpty { "Transfer masuk" }
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.MASUK,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.JAGO,
                    keterangan = sender,
                    transferCandidate = true,
                ),
            )
        }

        enTransferOut.find(clean)?.let { m ->
            val nominal = AmountNormalizer.parse(m.groupValues[1]) ?: return ParseOutcome.NotMine
            val recipient = trimTrailingNoise(m.groupValues[2]).ifEmpty { "Transfer keluar" }
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.KELUAR,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.JAGO,
                    keterangan = recipient,
                    transferCandidate = true,
                ),
            )
        }

        enTopUp.find(clean)?.let { m ->
            val nominal = AmountNormalizer.parse(m.groupValues[1]) ?: return ParseOutcome.NotMine
            val target = trimTrailingNoise(m.groupValues[2]).ifEmpty { "Top up" }
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.KELUAR,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.JAGO,
                    keterangan = target,
                    transferCandidate = true,
                ),
            )
        }

        enMerchantPaid.find(clean)?.let { m ->
            val nominal = AmountNormalizer.parse(m.groupValues[1]) ?: return ParseOutcome.NotMine
            val merchant = trimTrailingNoise(m.groupValues[2]).ifEmpty { "Pembayaran Jago" }
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.KELUAR,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.JAGO,
                    keterangan = merchant,
                    transferCandidate = false,
                ),
            )
        }

        idReceived.find(clean)?.let { m ->
            val sender = trimTrailingNoise(m.groupValues[1]).ifEmpty { "Transfer masuk" }
            val nominal = AmountNormalizer.parse(m.groupValues[2]) ?: return ParseOutcome.NotMine
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.MASUK,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.JAGO,
                    keterangan = sender,
                    transferCandidate = true,
                ),
            )
        }

        idSent.find(clean)?.let { m ->
            val nominal = AmountNormalizer.parse(m.groupValues[1]) ?: return ParseOutcome.NotMine
            val recipient = trimTrailingNoise(m.groupValues[2]).ifEmpty { "Transfer keluar" }
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.KELUAR,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.JAGO,
                    keterangan = recipient,
                    transferCandidate = true,
                ),
            )
        }

        val combined = listOfNotNull(raw.title, clean).joinToString(" ")
        if (promoNoise.any { it.containsMatchIn(combined) }) return ParseOutcome.Ignored

        return ParseOutcome.NotMine
    }

    private fun stripFooters(raw: String): String =
        raw.replace(tanyaJagoFooter, "")
            .replace(addMoneyFooter, "")
            .replace(multiSpace, " ")
            .trim()

    private fun cleanPocketName(raw: String): String =
        raw.replace(doublePocket, "Pocket")
            .removePrefix("your ")
            .trim()
            .let(::trimTrailingNoise)
            .ifEmpty { "Kantong Jago" }

    private fun matchPocketMoveBetween(clean: String): Triple<String, String, String>? {
        for (regex in pocketMoveBetweenPatterns) {
            val m = regex.find(clean) ?: continue
            return Triple(m.groupValues[1], m.groupValues[2].trim(), m.groupValues[3].trim())
        }
        return null
    }

    private companion object {
        val multiSpace = Regex("""\s+""")
        val tanyaJagoFooter = Regex("""Need\s+help\?\s*Contact\s+Tanya\s+Jago.*$""", RegexOption.IGNORE_CASE)
        val addMoneyFooter = Regex("""Click\s+here\s+to\s+see\s+how\s+to\s+add\s+money\s+to\s+Jago\.?""", RegexOption.IGNORE_CASE)
        val doublePocket = Regex("""\bPocket\s+Pocket\b""", RegexOption.IGNORE_CASE)

        val gopayTabunganSpend = Regex("""with\s+GoPay\s+Tabungan""", RegexOption.IGNORE_CASE)
        val pocketMoveBetweenPatterns = listOf(
            Regex(
                """(?:You(?:'ve|\s+have)?\s+moved\s+)?$RP_AMOUNT(?:\s+has\s+been\s+moved)?\s+from\s+(?:your\s+)?(.+?)\s+to\s+(?:your\s+)?(.+?)\.?$""",
                RegexOption.IGNORE_CASE,
            ),
            Regex(
                """(?:kamu\s+telah\s+)?(?:memindahkan|pindah\s+dana|dipindahkan).*?$RP_AMOUNT\s+dari\s+(.+?)\s+ke\s+(.+?)\.?$""",
                RegexOption.IGNORE_CASE,
            ),
            Regex(
                """$RP_AMOUNT\s+(?:telah\s+)?dipindahkan\s+dari\s+(.+?)\s+ke\s+(.+?)\.?$""",
                RegexOption.IGNORE_CASE,
            ),
        )
        val pocketMoveOutOf = Regex(
            """You(?:'ve|\s+have)?\s+moved\s+$RP_AMOUNT\s+out\s+of\s+(?:your\s+)?(.+?)\.?$""",
            RegexOption.IGNORE_CASE,
        )

        val enTransferIn = Regex("""^(.+?)\s+has\s+sent\s+$RP_AMOUNT\s+to\s+you""", RegexOption.IGNORE_CASE)
        val enReceived = Regex("""You(?:'ve|\s+have)?\s+received\s+$RP_AMOUNT\s+from\s+(.+)""", RegexOption.IGNORE_CASE)
        val enTransferOut = Regex("""You(?:'ve|\s+have)?\s+transferred\s+$RP_AMOUNT\s+to\s+(.+)""", RegexOption.IGNORE_CASE)
        val enTopUp = Regex("""You(?:'ve|\s+have)?\s+topped\s+up\s+$RP_AMOUNT\s+to\s+(.+)""", RegexOption.IGNORE_CASE)
        val enMerchantPaid = Regex("""You(?:'ve|\s+have)?\s+paid\s+$RP_AMOUNT\s+to\s+(.+)""", RegexOption.IGNORE_CASE)

        val idSent = Regex("""^(?:Kamu\s+telah\s+)?(?:mengirim|transfer)\s+$RP_AMOUNT\s+ke\s+(.+)""", RegexOption.IGNORE_CASE)
        val idReceived = Regex("""^(.+?)\s+telah\s+mengirim\s+$RP_AMOUNT""", RegexOption.IGNORE_CASE)

        val promoNoise = listOf(
            Regex("""\b(?:auto-budgeting|special\s+interest|top\s+spender|buy\s+gold|beware\s+of\s+scams|p\.a\.)\b""", RegexOption.IGNORE_CASE),
        )
    }
}
