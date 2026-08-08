package com.nijika21.yourmoney.domain.parser

import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.money.AmountNormalizer

/**
 * GoPay (standalone).
 *
 * Two wordings, both seen on the device:
 *
 * 1. `Transfer berhasil` / `Rp8.127 udah dikirim ke BCA NAMA PENERIMA.`
 * 2. `Pembayaran berhasil!` / `Mantaap, kamu barusan bayar Rp26.374 ke PT KEPO
 *    SOLUSI INDONESIA.`
 *
 * **The channel cannot be used to filter.** Receipts and advertising both arrive
 * on `promotional_notifications`, so the text is the only thing that separates a
 * payment from *"Cihuy, kamu dapet 26 GoPay Coins!"*. Every pattern below
 * therefore demands the `Rp` marker: `26 GoPay Coins` is a bare number sitting
 * next to a currency-shaped word, and anything that reads it as an amount books
 * 26 rupiah of income that never existed.
 *
 * The two wordings differ in more than phrasing, and the difference matters to
 * the matcher: a transfer names a *recipient* and can be half of a wallet-to-
 * wallet move, while a merchant payment names a shop and never can be.
 */
class GopayParser : NotificationParser {

    override val id: String = "gopay"
    override val version: Int = 1

    /**
     * `com.gojek.app` is whitelisted for capture but has never fired, so its
     * wording is unknown and claiming it here would be a guess. Its first real
     * notification will surface in the UNRECOGNIZED queue with the answer in it.
     */
    override val packages: Set<String> = setOf("com.gojek.gopay")

    override fun parse(raw: RawNotification): ParseOutcome {
        val body = raw.body() ?: return ParseOutcome.NotMine

        transferOut.find(body)?.let { match ->
            val nominal = AmountNormalizer.parse(match.groupValues[1]) ?: return ParseOutcome.NotMine
            val recipient = match.groupValues[2].trim().ifEmpty { return ParseOutcome.NotMine }
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.KELUAR,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.GOPAY,
                    keterangan = recipient,
                    // Money sent to a named account: the other half may well be
                    // one of this user's own wallets. The corpus's live pair is
                    // exactly this notification and BCA's, 2.6 seconds later.
                    transferCandidate = true,
                ),
            )
        }

        merchantPayment.find(body)?.let { match ->
            val nominal = AmountNormalizer.parse(match.groupValues[1]) ?: return ParseOutcome.NotMine
            val merchant = match.groupValues[2].trim().ifEmpty { return ParseOutcome.NotMine }
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.KELUAR,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.GOPAY,
                    keterangan = merchant,
                    // A shop is not one of this user's wallets, so this must never
                    // be offered to the matcher — otherwise two unrelated
                    // purchases of the same size become an invented transfer.
                    transferCandidate = false,
                ),
            )
        }

        return ParseOutcome.NotMine
    }

    private companion object {
        /** `Rp8.127 udah dikirim ke BCA NAMA PENERIMA.` */
        val transferOut = Regex(
            """(Rp\s*[\d.,]*\d)\s+udah\s+dikirim\s+ke\s+(.+?)\.?\s*$""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE),
        )

        /**
         * `Mantaap, kamu barusan bayar Rp26.374 ke PT KEPO SOLUSI INDONESIA.`
         * The amount sits mid-sentence behind a greeting that GoPay rewrites
         * freely, so the anchor is the verb, never the start of the string.
         */
        val merchantPayment = Regex(
            """barusan\s+bayar\s+(Rp\s*[\d.,]*\d)\s+ke\s+(.+?)\.?\s*$""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE),
        )
    }
}
