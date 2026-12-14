package com.nijika21.yourmoney.domain.parser

import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.money.AmountNormalizer

/** Parses BCA mobile notifications (ATM cash ops, Financial Diary, and BI-Fast). */
class BcaParser : NotificationParser {

    override val id: String = "bca"
    override val version: Int = 1
    override val packages: Set<String> = setOf("com.bca")

    override fun parse(raw: RawNotification): ParseOutcome {
        val body = raw.body() ?: return ParseOutcome.NotMine

        cashOperation(body, raw)?.let { return it }
        financialDiary(body, raw)?.let { return it }
        biFast(body, raw)?.let { return it }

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

        // Restrict counterparty search to text between the amount and "di kategori" / first sentence.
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
        val setorTunai = CashMovement(WalletIds.TUNAI, WalletIds.BCA, "Setor tunai")
        val tarikTunai = CashMovement(WalletIds.BCA, WalletIds.TUNAI, "Tarik tunai")

        val cashOperations: List<Pair<Regex, CashMovement>> = listOf(
            Regex("""Berhasil\s*[-–—]?\s*Tarik\s+Tunai\s+(?:(?:Rp|IDR)\s*)?([\d.,]*\d)""", RegexOption.IGNORE_CASE) to
                tarikTunai,
            Regex("""Berhasil\s*[-–—]?\s*Setor\s+Tunai\s+(?:(?:Rp|IDR)\s*)?([\d.,]*\d)""", RegexOption.IGNORE_CASE) to
                setorTunai,
        )

        val diaryHead = Regex(
            """Financial\s+Diary:\s*(Pemasukan|Pengeluaran)\s+sebesar\s+IDR\s*([\d.,]*\d)""",
            RegexOption.IGNORE_CASE,
        )

        val diaryKategori = Regex("""di\s+kategori\s+([^.\n]+)""", RegexOption.IGNORE_CASE)

        val diaryCounterparty = Regex(
            """\s(?:dari|ke)\s+(.+)""",
            RegexOption.IGNORE_CASE,
        )

        val biFast = Regex(
            """Dana\s+masuk\s+melalui\s+layanan\s+BI-Fast\s+sebesar\s+$RP_AMOUNT""",
            RegexOption.IGNORE_CASE,
        )
    }
}
