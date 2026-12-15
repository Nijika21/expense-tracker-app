package com.nijika21.yourmoney.domain.parser

import com.nijika21.yourmoney.domain.capture.SensitiveContentGuard
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.money.AmountNormalizer

/**
 * Community-pattern built-in parsers for the remaining 8 major Indonesian banks & e-wallets:
 * Livin' Mandiri, BRImo, wondr BNI / BNI Mobile, SeaBank, blu by BCA, Jenius, BSI Mobile, and LinkAja.
 * Any unseen wording safely returns [ParseOutcome.NotMine] and routes to Tier-2 / Tier-3 review.
 */
abstract class StructuredIndonesianBankParser(
    override val id: String,
    private val walletId: String,
    override val packages: Set<String>,
    private val defaultLabel: String,
    private val ignoreExtra: List<Regex> = emptyList(),
) : NotificationParser {

    override val version: Int = 1

    override fun parse(raw: RawNotification): ParseOutcome {
        if (raw.packageName !in packages) return ParseOutcome.NotMine
        if (SensitiveContentGuard.isSensitive(raw.title, raw.text, raw.bigText)) return ParseOutcome.Ignored
        if (SensitiveContentGuard.isFailedAttempt(raw.title, raw.text, raw.bigText)) return ParseOutcome.Ignored

        val body = raw.body() ?: return ParseOutcome.NotMine
        val combined = listOfNotNull(raw.title, body).joinToString(" ").replace(multiSpace, " ").trim()
        if (commonPromoNoise.containsMatchIn(combined)) return ParseOutcome.Ignored
        if (ignoreExtra.any { it.containsMatchIn(combined) }) return ParseOutcome.Ignored

        val balance = extractReportedBalance(body)
        val clean = stripReportedBalanceClause(body).replace(multiSpace, " ").trim()

        parseSpecial(raw, clean, balance)?.let { return it }

        val amountMatch = amountToken.find(clean) ?: return ParseOutcome.NotMine
        val nominal = AmountNormalizer.parse(amountMatch.groupValues[1]) ?: return ParseOutcome.NotMine
        if (nominal <= 0L) return ParseOutcome.NotMine

        val hasIn = inflowCue.containsMatchIn(combined)
        val hasOut = outflowCue.containsMatchIn(combined)
        val jenis = when {
            hasIn && !hasOut -> Jenis.MASUK
            hasOut && !hasIn -> Jenis.KELUAR
            else -> return ParseOutcome.NotMine
        }

        val counterparty = extractCounterparty(clean, jenis) ?: defaultLabel
        val isTransfer = transferCue.containsMatchIn(combined)
        return ParseOutcome.Parsed(
            ParsedTransaction(
                jenis = jenis,
                nominal = nominal,
                waktu = raw.postTime,
                walletId = walletId,
                keterangan = counterparty,
                transferCandidate = isTransfer,
                reportedBalance = balance,
            ),
        )
    }

    protected open fun parseSpecial(raw: RawNotification, clean: String, balance: Long?): ParseOutcome? = null

    private fun extractCounterparty(clean: String, jenis: Jenis): String? {
        val pattern = if (jenis == Jenis.MASUK) inCounterparty else outCounterparty
        val match = pattern.find(clean) ?: return null
        return trimTrailingNoise(match.groupValues[1]).take(32).takeIf { it.length >= 2 }
    }

    private companion object {
        val multiSpace = Regex("""\s+""")
        val commonPromoNoise = Regex(
            """\b(?:promo|cashback|diskon|discount|voucher|kupon|undian|hadiah|menangin|klaim\s+hadiah|bonus\s+points?|gratis\s+ongkir|spesial\s+untuk|penawaran|cicilan\s+0%)\b""",
            RegexOption.IGNORE_CASE,
        )
        val amountToken = Regex("""$RP_AMOUNT""", RegexOption.IGNORE_CASE)
        val inflowCue = Regex(
            """\b(?:uang\s+masuk|dana\s+masuk|transfer\s+masuk|telah\s+diterima|menerima|diterima\s+dari|isi\s+saldo\s+berhasil|top[\s-]*up\s+berhasil|setoran|bunga\s+harian|received|credited|\bCR\b)\b""",
            RegexOption.IGNORE_CASE,
        )
        val outflowCue = Regex(
            """\b(?:pembayaran|membayar|bayar|qris|transaksi\s+keluar|transfer\s+ke|kirim\s+ke|dikirim\s+ke|pembelian|dibebankan|penarikan|tarik\s+tunai|debet|debit|payment|spent|paid|transferred|\bDB\b)\b""",
            RegexOption.IGNORE_CASE,
        )
        val transferCue = Regex(
            """\b(?:transfer|kirim|dana\s+masuk|uang\s+masuk|top[\s-]*up|isi\s+saldo|bi-fast)\b""",
            RegexOption.IGNORE_CASE,
        )
        val inCounterparty = Regex(
            """\b(?:dari|from)\s+([A-Za-z0-9&.'\-][A-Za-z0-9&.'\- ]{1,30}?)(?=\s+(?:sebesar|berhasil|sukses|pada|tgl|tanggal|rp|idr|ke\s+rekening|via)\b|[,.!()\n]|$)""",
            RegexOption.IGNORE_CASE,
        )
        val outCounterparty = Regex(
            """\b(?:ke|di|kepada|to|at)\s+([A-Za-z0-9&.'\-][A-Za-z0-9&.'\- ]{1,30}?)(?=\s+(?:sebesar|berhasil|sukses|telah|pada|tgl|tanggal|rp|idr|via)\b|[,.!()\n]|$)""",
            RegexOption.IGNORE_CASE,
        )
    }
}

class LivinParser : StructuredIndonesianBankParser(
    id = "livin",
    walletId = WalletIds.LIVIN,
    packages = setOf("id.bmri.livin"),
    defaultLabel = "Livin' Mandiri",
)

class BrimoParser : StructuredIndonesianBankParser(
    id = "brimo",
    walletId = WalletIds.BRIMO,
    packages = setOf("id.co.bri.brimo"),
    defaultLabel = "BRImo",
) {
    override fun parseSpecial(raw: RawNotification, clean: String, balance: Long?): ParseOutcome? {
        sobatBriIn.find(clean)?.let { m ->
            val nominal = AmountNormalizer.parse(m.groupValues[1]) ?: return null
            val ket = ketRegex.find(clean)?.groupValues?.get(1)?.let(::trimTrailingNoise)?.take(32)
                ?.takeIf { it.isNotEmpty() } ?: "Transfer masuk BRI"
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.MASUK,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.BRIMO,
                    keterangan = ket,
                    transferCandidate = true,
                    reportedBalance = balance,
                ),
            )
        }
        return null
    }

    private companion object {
        val sobatBriIn = Regex("""Dana\s+$RP_AMOUNT\s+masuk\s+ke\s+rekening""", RegexOption.IGNORE_CASE)
        val ketRegex = Regex("""KET\.?:\s*([^\n]+)""", RegexOption.IGNORE_CASE)
    }
}

class WondrBniParser : StructuredIndonesianBankParser(
    id = "wondr",
    walletId = WalletIds.WONDR,
    packages = setOf("id.bni.wondr", "src.com.bni"),
    defaultLabel = "wondr BNI",
)

class SeaBankParser : StructuredIndonesianBankParser(
    id = "seabank",
    walletId = WalletIds.SEABANK,
    packages = setOf("id.co.seabank.android", "id.co.bankbkemobile.digitalbank"),
    defaultLabel = "SeaBank",
)

class BluParser : StructuredIndonesianBankParser(
    id = "blu",
    walletId = WalletIds.BLU,
    packages = setOf("com.bcadigital.blu"),
    defaultLabel = "blu by BCA",
    ignoreExtra = listOf(
        Regex("""\b(?:bluSaving|bluDeposit|bluGether)\b""", RegexOption.IGNORE_CASE),
    ),
)

class JeniusParser : StructuredIndonesianBankParser(
    id = "jenius",
    walletId = WalletIds.JENIUS,
    packages = setOf("com.btpn.dc"),
    defaultLabel = "Jenius",
)

class BsiParser : StructuredIndonesianBankParser(
    id = "bsi",
    walletId = WalletIds.BSI,
    packages = setOf("com.bsm.activity2", "co.id.bankbsi.superapp"),
    defaultLabel = "BSI Mobile",
)

class LinkAjaParser : StructuredIndonesianBankParser(
    id = "linkaja",
    walletId = WalletIds.LINKAJA,
    packages = setOf("com.telkom.mwallet"),
    defaultLabel = "LinkAja",
)
