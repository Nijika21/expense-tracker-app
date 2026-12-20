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

        val jenis = resolveDirection(raw.title, clean) ?: return ParseOutcome.NotMine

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

    private fun resolveDirection(title: String?, cleanBody: String): Jenis? {
        val coreBody = memoClause.replace(cleanBody, "").trim()
        val titleText = title?.trim().orEmpty()
        val coreCombined = listOfNotNull(
            titleText.takeIf { it.isNotEmpty() },
            coreBody.takeIf { it.isNotEmpty() },
        ).joinToString(" ")

        val hasIn = inflowCue.containsMatchIn(coreCombined)
        val hasOut = outflowCue.containsMatchIn(coreCombined)
        if (hasIn && !hasOut) return Jenis.MASUK
        if (hasOut && !hasIn) return Jenis.KELUAR

        val strongIn = strongInflowCue.containsMatchIn(coreCombined)
        val strongOut = strongOutflowCue.containsMatchIn(coreCombined)
        if (strongIn && !strongOut) return Jenis.MASUK
        if (strongOut && !strongIn) return Jenis.KELUAR

        if (titleText.isNotEmpty()) {
            val titleIn = inflowCue.containsMatchIn(titleText)
            val titleOut = outflowCue.containsMatchIn(titleText)
            if (titleIn && !titleOut) return Jenis.MASUK
            if (titleOut && !titleIn) return Jenis.KELUAR
        }

        val inFirst = inflowCue.find(coreBody)
        val outFirst = outflowCue.find(coreBody)
        if (inFirst != null && outFirst != null && inFirst.range.first != outFirst.range.first) {
            return if (inFirst.range.first < outFirst.range.first) Jenis.MASUK else Jenis.KELUAR
        }
        return null
    }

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
        val memoClause = Regex(
            """\b(?:ket\.?|keterangan|berita|catatan|memo|notes?)\s*[:\-]\s*.*$""",
            RegexOption.IGNORE_CASE,
        )
        val strongInflowCue = Regex(
            """\b(?:uang\s+masuk|dana\s+masuk|transfer\s+masuk|kredit\s+masuk|masuk\s+ke\s+rekening|isi\s+saldo\s+berhasil|top[\s-]*up\s+berhasil|bunga\s+harian|kamu\s+menerima|anda\s+menerima|menerima\s+(?:transfer|uang|dana|pembayaran)|diterima\s+dari|received\s+from|credited\s+to)\b""",
            RegexOption.IGNORE_CASE,
        )
        val strongOutflowCue = Regex(
            """\b(?:pembayaran\s+qris|transaksi\s+qris|pembayaran\s+berhasil|pembayaran\s+ke|transaksi\s+keluar|transfer\s+ke|kirim\s+ke|dikirim\s+ke|pembelian\s+di|penarikan\s+tunai|tarik\s+tunai|dibebankan|debited\s+from|paid\s+to)\b""",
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
) {
    override fun parseSpecial(raw: RawNotification, clean: String, balance: Long?): ParseOutcome? {
        val full = listOfNotNull(raw.title?.trim()?.takeIf { it.isNotEmpty() }, clean).joinToString(" ")
        if (!anyPocketKeyword.containsMatchIn(full)) return null

        pocketFromToRegex.find(clean)?.let { m ->
            val nominal = pocketAmountRegex.find(clean)?.groupValues?.get(1)?.let(AmountNormalizer::parse)
            if (nominal == null || nominal <= 0L) return ParseOutcome.Ignored
            val src = trimTrailingNoise(m.groupValues[1]).take(40)
            val dst = trimTrailingNoise(m.groupValues[2]).take(40)
            if (src.isEmpty() || dst.isEmpty()) return ParseOutcome.Ignored
            return buildPocketMove(WalletIds.BLU, nominal, raw.postTime, src, dst, balance)
        }

        if (!subPocketKeyword.containsMatchIn(full)) return null

        if (moveCue.containsMatchIn(full)) {
            val nominal = pocketAmountRegex.find(clean)?.groupValues?.get(1)?.let(AmountNormalizer::parse)
            val pocket = (subPocketNameRegex.find(clean) ?: raw.title?.let(subPocketNameRegex::find))
                ?.groupValues?.get(1)
                ?.let(::trimTrailingNoise)
                ?.take(40)
                ?.takeIf { it.isNotEmpty() }
            val intoSub = intoSubCue.containsMatchIn(full)
            val outOfSub = outOfSubCue.containsMatchIn(full)
            if (nominal != null && nominal > 0L && pocket != null && (intoSub xor outOfSub)) {
                val (src, dst) = if (intoSub) "bluAccount" to pocket else pocket to "bluAccount"
                return buildPocketMove(WalletIds.BLU, nominal, raw.postTime, src, dst, balance)
            }
        }
        return ParseOutcome.Ignored
    }

    private companion object {
        val anyPocketKeyword = Regex("""\b(?:bluAccount|bluSaving|bluDeposit|bluGether)\b""", RegexOption.IGNORE_CASE)
        val subPocketKeyword = Regex("""\b(?:bluSaving|bluDeposit|bluGether)\b""", RegexOption.IGNORE_CASE)
        val moveCue = Regex("""\b(?:top[\s-]*up|pindah(?:kan)?|setor|tarik|pencairan|cair)\b""", RegexOption.IGNORE_CASE)
        val intoSubCue = Regex("""\b(?:top[\s-]*up|setor)\b|\bpindah(?:kan)?\b.*?\b(?:ke|to)\b""", RegexOption.IGNORE_CASE)
        val outOfSubCue = Regex("""\b(?:tarik|pencairan|cair)\b|\bpindah(?:kan)?\b.*?\b(?:dari|from)\b""", RegexOption.IGNORE_CASE)
        val subPocketNameRegex = Regex(
            """\b((?:bluSaving|bluDeposit|bluGether)(?:\s+[A-Za-z0-9&.'\-]+){0,3}?)(?=\s+(?:Rp\.?|IDR|sebesar|berhasil|sukses|succeeded|completed|telah|pada|tgl|tanggal|ke|dari|to|from)\b|[,.!()\n]|$)""",
            RegexOption.IGNORE_CASE,
        )
    }
}

class JeniusParser : StructuredIndonesianBankParser(
    id = "jenius",
    walletId = WalletIds.JENIUS,
    packages = setOf("com.btpn.dc"),
    defaultLabel = "Jenius",
) {
    override fun parseSpecial(raw: RawNotification, clean: String, balance: Long?): ParseOutcome? {
        val full = listOfNotNull(raw.title?.trim()?.takeIf { it.isNotEmpty() }, clean).joinToString(" ")
        if (!anyPocketKeyword.containsMatchIn(full)) return null

        pocketFromToRegex.find(clean)?.let { m ->
            val src = trimTrailingNoise(m.groupValues[1]).take(40)
            val dst = trimTrailingNoise(m.groupValues[2]).take(40)
            if (anyPocketKeyword.containsMatchIn(src) || anyPocketKeyword.containsMatchIn(dst)) {
                val nominal = pocketAmountRegex.find(clean)?.groupValues?.get(1)?.let(AmountNormalizer::parse)
                if (nominal == null || nominal <= 0L || src.isEmpty() || dst.isEmpty()) return ParseOutcome.Ignored
                return buildPocketMove(WalletIds.JENIUS, nominal, raw.postTime, src, dst, balance)
            }
        }

        if (subPocketKeyword.containsMatchIn(full) && moveCue.containsMatchIn(full)) {
            val nominal = pocketAmountRegex.find(clean)?.groupValues?.get(1)?.let(AmountNormalizer::parse)
            val pocket = (subPocketNameRegex.find(clean) ?: raw.title?.let(subPocketNameRegex::find))
                ?.groupValues?.get(1)
                ?.let(::trimTrailingNoise)
                ?.take(40)
                ?.takeIf { it.isNotEmpty() }
            val intoSub = intoSubCue.containsMatchIn(full)
            val outOfSub = outOfSubCue.containsMatchIn(full)
            if (nominal != null && nominal > 0L && pocket != null && (intoSub xor outOfSub)) {
                val (src, dst) = if (intoSub) "Saldo Aktif" to pocket else pocket to "Saldo Aktif"
                return buildPocketMove(WalletIds.JENIUS, nominal, raw.postTime, src, dst, balance)
            }
            return ParseOutcome.Ignored
        }

        return null
    }

    private companion object {
        val anyPocketKeyword = Regex(
            """\b(?:Flexi\s+Saver|Dream\s+Saver|Maxi\s+Saver|e-Card|x-Card|m-Card|Saldo\s+Aktif|Active\s+Balance)\b""",
            RegexOption.IGNORE_CASE,
        )
        val subPocketKeyword = Regex(
            """\b(?:Flexi\s+Saver|Dream\s+Saver|Maxi\s+Saver|e-Card|x-Card|m-Card)\b""",
            RegexOption.IGNORE_CASE,
        )
        val moveCue = Regex(
            """\b(?:moved|move|transfer|pindah(?:kan)?|top[\s-]*up|setor|tarik|pencairan|cair|add\s+money|withdraw)\b""",
            RegexOption.IGNORE_CASE,
        )
        val intoSubCue = Regex(
            """\b(?:top[\s-]*up|setor|add\s+money)\b|\b(?:pindah(?:kan)?|move(?:d)?|transfer)\b.*?\b(?:ke|to)\b""",
            RegexOption.IGNORE_CASE,
        )
        val outOfSubCue = Regex(
            """\b(?:tarik|pencairan|cair|withdraw)\b|\b(?:pindah(?:kan)?|move(?:d)?|transfer)\b.*?\b(?:dari|from)\b""",
            RegexOption.IGNORE_CASE,
        )
        val subPocketNameRegex = Regex(
            """\b((?:Flexi\s+Saver|Dream\s+Saver|Maxi\s+Saver|e-Card|x-Card|m-Card)(?:\s+[A-Za-z0-9&.'\-]+){0,2}?)(?=\s+(?:Rp\.?|IDR|sebesar|berhasil|sukses|succeeded|completed|telah|pada|tgl|tanggal|ke|dari|to|from)\b|[,.!()\n]|$)""",
            RegexOption.IGNORE_CASE,
        )
    }
}

private val pocketAmountRegex = Regex("""$RP_AMOUNT""", RegexOption.IGNORE_CASE)
private val pocketFromToRegex = Regex(
    """\b(?:dari|from)\s+(.+?)\s+(?:ke|to)\s+([A-Za-z0-9&.'\- ]+?)(?=\s+(?:berhasil|sukses|succeeded|completed|telah|pada|tgl|tanggal|sebesar|Rp\.?|IDR)\b|[,.!()\n]|$)""",
    RegexOption.IGNORE_CASE,
)

private fun buildPocketMove(
    walletId: String,
    nominal: Long,
    postTime: Long,
    src: String,
    dst: String,
    balance: Long?,
): ParseOutcome.Parsed = ParseOutcome.Parsed(
    ParsedTransaction(
        jenis = Jenis.PINDAH_DOMPET,
        nominal = nominal,
        waktu = postTime,
        walletId = walletId,
        walletTujuanId = walletId,
        keterangan = "$src \u2192 $dst",
        transferCandidate = false,
        reportedBalance = balance,
        pocketMoveFrom = src,
        pocketMoveTo = dst,
    ),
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
