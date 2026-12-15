package com.nijika21.yourmoney.domain.parser

import com.nijika21.yourmoney.domain.capture.SensitiveContentGuard
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.money.AmountNormalizer

/** Parses BCA mobile and myBCA notifications (ATM cash ops, EN/ID Financial Diary, BI-Fast). */
class BcaParser : NotificationParser {

    override val id: String = "bca"
    override val version: Int = 2
    override val packages: Set<String> = setOf("com.bca", "com.bca.mybca.omni.android")

    override fun parse(raw: RawNotification): ParseOutcome {
        if (raw.packageName !in packages) return ParseOutcome.NotMine
        if (SensitiveContentGuard.isSensitive(raw.title, raw.text, raw.bigText)) return ParseOutcome.Ignored
        if (SensitiveContentGuard.isFailedAttempt(raw.title, raw.text, raw.bigText)) return ParseOutcome.Ignored

        val body = raw.body() ?: return ParseOutcome.NotMine
        val clean = body.replace(multiSpace, " ").trim()

        cashOperation(clean, raw)?.let { return it }
        financialDiary(clean, raw)?.let { return it }
        myBcaEnglish(clean, raw)?.let { return it }
        myBcaIndonesian(clean, raw)?.let { return it }
        biFast(clean, raw)?.let { return it }

        return ParseOutcome.NotMine
    }

    private fun biFast(body: String, raw: RawNotification): ParseOutcome? {
        val match = biFast.find(body) ?: return null
        val nominal = AmountNormalizer.parse(match.groupValues[1]) ?: return null
        return ParseOutcome.Parsed(
            ParsedTransaction(
                jenis = Jenis.MASUK,
                nominal = nominal,
                waktu = raw.postTime,
                walletId = WalletIds.BCA,
                keterangan = "Transfer masuk",
                transferCandidate = true,
            ),
        )
    }

    private fun cashOperation(body: String, raw: RawNotification): ParseOutcome? {
        for ((pattern, movement) in cashOperations) {
            val match = pattern.find(body) ?: continue
            val nominal = AmountNormalizer.parse(match.groupValues[1]) ?: return null
            return movement.toOutcome(nominal, raw)
        }
        return null
    }

    private fun financialDiary(body: String, raw: RawNotification): ParseOutcome? {
        val head = diaryHead.find(body) ?: return null
        val masuk = head.groupValues[1].equals("Pemasukan", ignoreCase = true)
        val nominal = AmountNormalizer.parse(head.groupValues[2]) ?: return null

        val afterHead = body.substring(head.range.last + 1)
        val kategoriMatch = diaryKategori.find(afterHead)
        val kategori = kategoriMatch?.groupValues?.get(1)?.trim()

        if (kategori != null && kategori.contains("tunai", ignoreCase = true)) {
            val movement = if (masuk) setorTunai else tarikTunai
            return movement.toOutcome(nominal, raw)
        }

        val counterpartySlice = if (kategoriMatch != null) {
            afterHead.substring(0, kategoriMatch.range.first)
        } else {
            afterHead.substringBefore('\n').substringBefore('.')
        }
        val counterparty = diaryCounterparty.find(counterpartySlice)?.groupValues?.get(1)?.trim()
            ?.takeIf { it.isNotEmpty() }
        val label = counterparty ?: kategori?.takeIf { it.isNotEmpty() } ?: return null

        return ParseOutcome.Parsed(
            ParsedTransaction(
                jenis = if (masuk) Jenis.MASUK else Jenis.KELUAR,
                nominal = nominal,
                waktu = raw.postTime,
                walletId = WalletIds.BCA,
                keterangan = label,
                transferCandidate = true,
            ),
        )
    }

    private fun myBcaEnglish(body: String, raw: RawNotification): ParseOutcome? {
        enReceivedWithSender.find(body)?.let { m ->
            val nominal = AmountNormalizer.parse(m.groupValues[1]) ?: return null
            val sender = trimTrailingNoise(m.groupValues[2])
            val category = trimTrailingNoise(m.groupValues[3])
            if (isCashCategory(category)) return setorTunai.toOutcome(nominal, raw)
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.MASUK,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.BCA,
                    keterangan = sender.ifEmpty { category.ifEmpty { "Transfer masuk" } },
                    transferCandidate = true,
                ),
            )
        }
        enReceivedNoSender.find(body)?.let { m ->
            val nominal = AmountNormalizer.parse(m.groupValues[1]) ?: return null
            val category = trimTrailingNoise(m.groupValues[2])
            if (isCashCategory(category)) return setorTunai.toOutcome(nominal, raw)
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.MASUK,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.BCA,
                    keterangan = category.ifEmpty { "Transfer masuk" },
                    transferCandidate = true,
                ),
            )
        }
        enSpent.find(body)?.let { m ->
            val nominal = AmountNormalizer.parse(m.groupValues[1]) ?: return null
            val target = trimTrailingNoise(m.groupValues[2])
            if (isCashCategory(target)) return tarikTunai.toOutcome(nominal, raw)
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.KELUAR,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.BCA,
                    keterangan = target.ifEmpty { "Pengeluaran BCA" },
                    transferCandidate = target.contains("transfer", ignoreCase = true),
                ),
            )
        }
        return null
    }

    private fun myBcaIndonesian(body: String, raw: RawNotification): ParseOutcome? {
        idReceived.find(body)?.let { m ->
            val nominal = AmountNormalizer.parse(m.groupValues[1]) ?: return null
            val sender = trimTrailingNoise(m.groupValues[2])
            val category = trimTrailingNoise(m.groupValues[3])
            if (isCashCategory(category)) return setorTunai.toOutcome(nominal, raw)
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.MASUK,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.BCA,
                    keterangan = sender.ifEmpty { category.ifEmpty { "Transfer masuk" } },
                    transferCandidate = true,
                ),
            )
        }
        idSpent.find(body)?.let { m ->
            val nominal = AmountNormalizer.parse(m.groupValues[1]) ?: return null
            val target = trimTrailingNoise(m.groupValues[2])
            if (isCashCategory(target)) return tarikTunai.toOutcome(nominal, raw)
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.KELUAR,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.BCA,
                    keterangan = target.ifEmpty { "Pengeluaran BCA" },
                    transferCandidate = target.contains("transfer", ignoreCase = true),
                ),
            )
        }
        catatanFinansialShort.find(body)?.let { m ->
            val masuk = m.groupValues[1].equals("Pemasukan", ignoreCase = true)
            val nominal = AmountNormalizer.parse(m.groupValues[2]) ?: return null
            val counterparty = trimTrailingNoise(m.groupValues[3])
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = if (masuk) Jenis.MASUK else Jenis.KELUAR,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.BCA,
                    keterangan = counterparty.ifEmpty { if (masuk) "Pemasukan BCA" else "Pengeluaran BCA" },
                    transferCandidate = true,
                ),
            )
        }
        return null
    }

    private fun isCashCategory(text: String): Boolean {
        val lower = text.lowercase()
        return lower.contains("tunai") || lower.contains("cash") || lower.contains("atm")
    }

    private data class CashMovement(val from: String, val to: String, val keterangan: String) {
        fun toOutcome(nominal: Long, raw: RawNotification) = ParseOutcome.Parsed(
            ParsedTransaction(
                jenis = Jenis.PINDAH_DOMPET,
                nominal = nominal,
                waktu = raw.postTime,
                walletId = from,
                walletTujuanId = to,
                keterangan = keterangan,
                transferCandidate = false,
            ),
        )
    }

    private companion object {
        val multiSpace = Regex("""\s+""")
        val setorTunai = CashMovement(WalletIds.TUNAI, WalletIds.BCA, "Setor tunai")
        val tarikTunai = CashMovement(WalletIds.BCA, WalletIds.TUNAI, "Tarik tunai")

        val cashOperations: List<Pair<Regex, CashMovement>> = listOf(
            Regex("""Berhasil\s*[-–—]?\s*Tarik\s+Tunai\s+(?:(?:Rp|IDR)\s*)?([\d.,]*\d)""", RegexOption.IGNORE_CASE) to
                tarikTunai,
            Regex("""Berhasil\s*[-–—]?\s*Setor\s+Tunai\s+(?:(?:Rp|IDR)\s*)?([\d.,]*\d)""", RegexOption.IGNORE_CASE) to
                setorTunai,
        )

        val diaryHead = Regex(
            """Financial\s+Diary:\s*(Pemasukan|Pengeluaran)\s+sebesar\s+(?:IDR|Rp\.?)\s*([\d.,]*\d)""",
            RegexOption.IGNORE_CASE,
        )
        val diaryKategori = Regex("""di\s+kategori\s+([^.\n]+)""", RegexOption.IGNORE_CASE)
        val diaryCounterparty = Regex("""\s(?:dari|ke)\s+(.+)""", RegexOption.IGNORE_CASE)

        val enReceivedWithSender = Regex(
            """You\s+received\s+(?:IDR|Rp\.?)\s*([\d.,]*\d)\s+from\s+(.+?)\s+at\s+(.+?)(?:\s+category)?\.?$""",
            RegexOption.IGNORE_CASE,
        )
        val enReceivedNoSender = Regex(
            """You\s+received\s+(?:IDR|Rp\.?)\s*([\d.,]*\d)\s+at\s+(.+?)(?:\s+category)?\.?$""",
            RegexOption.IGNORE_CASE,
        )
        val enSpent = Regex(
            """You\s+spent\s+(?:IDR|Rp\.?)\s*([\d.,]*\d)\s+at\s+(.+?)(?:\s+category)?\.?$""",
            RegexOption.IGNORE_CASE,
        )

        val idReceived = Regex(
            """(?:Anda|Kamu)\s+(?:telah\s+)?menerima\s+(?:Rp\.?|IDR)\s*([\d.,]*\d)(?:\s+dari\s+(.+?))?\s+(?:pada|di)\s+(?:kategori\s+)?(.+?)\.?$""",
            RegexOption.IGNORE_CASE,
        )
        val idSpent = Regex(
            """(?:Anda|Kamu)\s+(?:telah\s+)?(?:mengeluarkan|membelanjakan|bertransaksi)\s+(?:Rp\.?|IDR)\s*([\d.,]*\d)\s+(?:pada|di|untuk)\s+(?:kategori\s+)?(.+?)\.?$""",
            RegexOption.IGNORE_CASE,
        )
        val catatanFinansialShort = Regex(
            """^(Pemasukan|Pengeluaran)\s+(?:Rp\.?|IDR)\s*([\d.,]*\d)(?:\s+(?:dari|ke|di)\s+(.+?))?(?:\s+pada\s+\d|$)""",
            RegexOption.IGNORE_CASE,
        )

        val biFast = Regex(
            """Dana\s+masuk\s+melalui\s+layanan\s+BI-Fast\s+sebesar\s+$RP_AMOUNT""",
            RegexOption.IGNORE_CASE,
        )
    }
}
