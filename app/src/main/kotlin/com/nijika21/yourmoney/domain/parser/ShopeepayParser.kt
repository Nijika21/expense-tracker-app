package com.nijika21.yourmoney.domain.parser

import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.money.AmountNormalizer

/**
 * ShopeePay.
 *
 * One wording so far, captured on the device:
 *
 * `Pengisian saldo sebesar Rp9.500 telah ditambahkan ke ShopeePay-mu. Saldo saat
 * ini sebesar Rp39.500.`
 *
 * It is the only notification in the corpus that states a **resulting balance**,
 * which reconcile (06, M5) could eventually check a computed balance against.
 * That number is deliberately *not* carried on [ParsedTransaction]: nothing in
 * M3 reads it, and a field nobody reads is an unused abstraction. Nothing is
 * lost by leaving it — the raw is stored verbatim forever (§3.3), so the figure
 * is still there when there is finally something to do with it.
 *
 * Both the standalone wallet app and the Shopee app it is embedded in are
 * claimed, because a receipt can come from either and an entry that never fires
 * costs nothing while a missing one loses transactions silently.
 */
class ShopeepayParser : NotificationParser {

    override val id: String = "shopeepay"
    override val version: Int = 1
    override val packages: Set<String> = setOf("com.shopeepay.id", "com.shopee.id")

    override fun parse(raw: RawNotification): ParseOutcome {
        val body = raw.bigText?.takeIf { it.isNotBlank() } ?: raw.text ?: return ParseOutcome.NotMine

        val match = topup.find(body) ?: return ParseOutcome.NotMine
        val nominal = AmountNormalizer.parse(match.groupValues[1]) ?: return ParseOutcome.NotMine

        return ParseOutcome.Parsed(
            ParsedTransaction(
                jenis = Jenis.MASUK,
                nominal = nominal,
                waktu = raw.postTime,
                walletId = WalletIds.SHOPEEPAY,
                keterangan = "Isi saldo",
                // A topup is money arriving from somewhere else — usually one of
                // this user's own banks, which will have posted its own outgoing
                // notification seconds earlier. Exactly what the matcher is for.
                transferCandidate = true,
            ),
        )
    }

    private companion object {
        /**
         * Anchored on `Pengisian saldo sebesar` so the *second* amount in the
         * sentence — the resulting balance — can never be mistaken for the topup.
         * Getting that backwards would book the whole wallet balance as income.
         */
        val topup = Regex(
            """Pengisian\s+saldo\s+sebesar\s+(Rp\s*[\d.,]+)""",
            RegexOption.IGNORE_CASE,
        )
    }
}
