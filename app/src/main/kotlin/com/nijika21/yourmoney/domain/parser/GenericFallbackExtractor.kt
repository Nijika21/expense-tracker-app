package com.nijika21.yourmoney.domain.parser

import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.domain.money.AmountNormalizer

/** Best-effort pre-fill hints for unrecognized notifications shown in the `Perlu dicek` review queue. */
data class FallbackReviewHint(
    val suggestedNominal: Long?,
    val suggestedJenis: Jenis,
    val suggestedKeterangan: String,
    val reportedBalance: Long?,
    val suggestedTemplate: String?,
)

/**
 * Tier-3 provider-agnostic hint extractor.
 * Never auto-books transactions; only pre-fills the 1-tap `Perlu dicek` review sheet.
 */
object GenericFallbackExtractor {

    private val amountRegex = Regex("""(?:Rp\.?|IDR)\s*([\d.,]*\d)""", RegexOption.IGNORE_CASE)
    private val inflowRegex = Regex(
        """\b(?:diterima|terima|uang\s+masuk|dana\s+masuk|saldo\s+masuk|transfer\s+masuk|top[\s-]*up|isi\s+saldo|received|credited|refund)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val outflowRegex = Regex(
        """\b(?:bayar|pembayaran|dibayar|belanja|pembelian|kirim|dikirim|transfer\s+ke|tarik\s+tunai|terpotong|debit|debet|spent|paid|payment|transferred)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val inCounterparty = Regex(
        """\b(?:dari|from)\s+([A-Za-z0-9&.'\-][A-Za-z0-9&.'\- ]{1,30}?)(?=\s+(?:sebesar|berhasil|sukses|pada|rp|idr|via)\b|[,.!()\n]|$)""",
        RegexOption.IGNORE_CASE,
    )
    private val outCounterparty = Regex(
        """\b(?:ke|di|kepada|to|at)\s+([A-Za-z0-9&.'\-][A-Za-z0-9&.'\- ]{1,30}?)(?=\s+(?:sebesar|berhasil|sukses|telah|pada|rp|idr|via)\b|[,.!()\n]|$)""",
        RegexOption.IGNORE_CASE,
    )

    fun extract(raw: RawNotification, fallbackWalletName: String): FallbackReviewHint {
        val body = raw.body().orEmpty()
        val combined = listOfNotNull(raw.title, body).joinToString(" ")
        val balance = extractReportedBalance(body)
        val clean = stripReportedBalanceClause(body)

        val nominal = amountRegex.find(clean)?.groupValues?.get(1)?.let(AmountNormalizer::parse)
        val hasIn = inflowRegex.containsMatchIn(combined)
        val hasOut = outflowRegex.containsMatchIn(combined)
        val jenis = if (hasIn && !hasOut) Jenis.MASUK else Jenis.KELUAR

        val ketMatch = (if (jenis == Jenis.MASUK) inCounterparty else outCounterparty).find(clean)
        val ket = ketMatch?.groupValues?.get(1)?.let(::trimTrailingNoise)?.take(36)
            ?.takeIf { it.length >= 2 }
            ?: raw.title?.trim()?.take(36)?.takeIf { it.isNotEmpty() }
            ?: fallbackWalletName

        val template = if (body.isNotBlank()) {
            NotificationTemplateEngine.synthesizeFromSample(body, ket)
        } else {
            null
        }

        return FallbackReviewHint(
            suggestedNominal = nominal,
            suggestedJenis = jenis,
            suggestedKeterangan = ket,
            reportedBalance = balance,
            suggestedTemplate = template,
        )
    }
}
