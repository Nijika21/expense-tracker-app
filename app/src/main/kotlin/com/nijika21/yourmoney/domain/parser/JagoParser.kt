package com.nijika21.yourmoney.domain.parser

import com.nijika21.yourmoney.domain.capture.SensitiveContentGuard
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.money.AmountNormalizer

/**
 * Parses Bank Jago (`com.jago.digitalBanking`) EN/ID transfers, QRIS payments, and e-wallet top-ups,
 * ignoring internal sub-pocket transfers and GoPay Tabungan sub-pocket spends to prevent double counting.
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

        // Ignore GoPay Tabungan sub-pocket spend and internal sub-pocket <-> sub-pocket moves.
        if (gopayTabunganSpend.containsMatchIn(clean)) return ParseOutcome.Ignored
        pocketMoveBetween.find(clean)?.let { m ->
            val src = m.groupValues[2].trim()
            val dst = m.groupValues[3].trim()
            val nominal = AmountNormalizer.parse(m.groupValues[1]) ?: return ParseOutcome.Ignored
            val srcIsMain = src.contains("Main Pocket", ignoreCase = true) || src.contains("Kantong Utama", ignoreCase = true)
            val dstIsMain = dst.contains("Main Pocket", ignoreCase = true) || dst.contains("Kantong Utama", ignoreCase = true)
            return when {
                srcIsMain && !dstIsMain -> ParseOutcome.Parsed(
                    ParsedTransaction(
                        jenis = Jenis.KELUAR,
                        nominal = nominal,
                        waktu = raw.postTime,
                        walletId = WalletIds.JAGO,
                        keterangan = cleanPocketName(dst),
                        transferCandidate = false,
                    ),
                )
                !srcIsMain && dstIsMain -> ParseOutcome.Parsed(
                    ParsedTransaction(
                        jenis = Jenis.MASUK,
                        nominal = nominal,
                        waktu = raw.postTime,
                        walletId = WalletIds.JAGO,
                        keterangan = cleanPocketName(src),
                        transferCandidate = false,
                    ),
                )
                else -> ParseOutcome.Ignored
            }
        }
        pocketMoveOutOf.find(clean)?.let { m ->
            val nominal = AmountNormalizer.parse(m.groupValues[1]) ?: return ParseOutcome.Ignored
            val src = m.groupValues[2].trim()
            val srcIsMain = src.contains("Main Pocket", ignoreCase = true) || src.contains("Kantong Utama", ignoreCase = true)
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = if (srcIsMain) Jenis.KELUAR else Jenis.MASUK,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.JAGO,
                    keterangan = cleanPocketName(src),
                    transferCandidate = false,
                ),
            )
        }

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

    private companion object {
        val multiSpace = Regex("""\s+""")
        val tanyaJagoFooter = Regex("""Need\s+help\?\s*Contact\s+Tanya\s+Jago.*$""", RegexOption.IGNORE_CASE)
        val addMoneyFooter = Regex("""Click\s+here\s+to\s+see\s+how\s+to\s+add\s+money\s+to\s+Jago\.?""", RegexOption.IGNORE_CASE)
        val doublePocket = Regex("""\bPocket\s+Pocket\b""", RegexOption.IGNORE_CASE)

        val gopayTabunganSpend = Regex("""with\s+GoPay\s+Tabungan""", RegexOption.IGNORE_CASE)
        val pocketMoveBetween = Regex(
            """(?:You(?:'ve|\s+have)?\s+moved\s+)?$RP_AMOUNT(?:\s+has\s+been\s+moved)?\s+from\s+(?:your\s+)?(.+?)\s+to\s+(?:your\s+)?(.+?)\.?$""",
            RegexOption.IGNORE_CASE,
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
