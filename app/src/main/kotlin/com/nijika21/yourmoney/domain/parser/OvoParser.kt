package com.nijika21.yourmoney.domain.parser

import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.money.AmountNormalizer

/**
 * OVO.
 *
 * Three wordings, all captured on 2026-08-08 by deliberately running the
 * transactions to get them:
 *
 * 1. `Top up sebesar Rp11.000 melalui Bank BCA, telah berhasil`
 * 2. `Rp1.000 telah dipotong dari OVO Cash untuk biaya top up dari Bank BCA`
 * 3. `Yay, pembayaran sebesar Rp6.671 di PT KEPO SOLUSI INDONESIA telah berhasil 🥳✨`
 *
 * The title is always the bare word `OVO`, so — as with BCA — everything has to
 * come out of the body.
 *
 * ### The fee is announced, not inferred
 *
 * The real movement is **BCA 11.000 → OVO 10.000, fee 1.000** — precisely the
 * "outflow − inflow = fee" shape §3.5 anticipates. Only the narration differs:
 * OVO credits the full Rp11.000 and then charges the Rp1.000 in a **separate
 * notification**, against OVO Cash rather than the sending bank.
 *
 * So this produces `PINDAH_DOMPET(bca→ovo, 11.000)` plus `KELUAR(ovo, 1.000)`
 * where §3.5 would give `PINDAH_DOMPET(bca→ovo, 10.000)` plus
 * `KELUAR(bca, 1.000)`. The two are **balance-identical** — BCA −11.000,
 * OVO +10.000 — and differ only in which wallet carries the fee. Ours matches
 * what OVO says actually happened, so the matcher's computed-fee path simply
 * never fires here.
 *
 * ### What OVO does not tell us
 *
 * **A transfer out to a bank produces no notification whatsoever — not even
 * its fee.** One real transfer moved 10.000 to BCA and cost 2.500, and all
 * 12.500 left OVO in total silence. The receiving bank's inflow has nothing to
 * pair with and expires UNMATCHED, and **OVO's computed balance overstates by
 * the whole 12.500**. Nothing here can fix that; it is what Reconcile (06, M5)
 * exists for. Probably the same for OVO-to-OVO transfers.
 *
 * The one thread left: BCA masks the sender as `VISI**ET INTE***SI` — *PT
 * Visionet Internasional*, OVO's legal entity — so the bank side can still be
 * recognised as OVO money even though OVO said nothing.
 */
class OvoParser : NotificationParser {

    override val id: String = "ovo"
    override val version: Int = 1
    override val packages: Set<String> = setOf("ovo.id")

    override fun parse(raw: RawNotification): ParseOutcome {
        val body = raw.bigText?.takeIf { it.isNotBlank() } ?: raw.text ?: return ParseOutcome.NotMine

        // Fee first. Its text also contains the words "top up", and checking the
        // topup pattern first would be one careless regex away from booking the
        // fee as a credit.
        topupFee.find(body)?.let { match ->
            val nominal = AmountNormalizer.parse(match.groupValues[1]) ?: return ParseOutcome.NotMine
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.KELUAR,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.OVO,
                    keterangan = "Biaya top up",
                    // A charge, not half of a movement between wallets.
                    transferCandidate = false,
                ),
            )
        }

        topup.find(body)?.let { match ->
            val nominal = AmountNormalizer.parse(match.groupValues[1]) ?: return ParseOutcome.NotMine
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.MASUK,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.OVO,
                    keterangan = "Top up",
                    // The sending bank debits itself in the same second — 886 ms
                    // apart on the device — so this is exactly what the matcher
                    // is for. It is not resolved to a PINDAH_DOMPET here even
                    // though the text names the source bank: the bank posts its
                    // own outgoing notification too, and claiming both sides
                    // unilaterally would double-count the outflow.
                    transferCandidate = true,
                ),
            )
        }

        payment.find(body)?.let { match ->
            val nominal = AmountNormalizer.parse(match.groupValues[1]) ?: return ParseOutcome.NotMine
            val merchant = match.groupValues[2].trim().ifEmpty { return ParseOutcome.NotMine }
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = Jenis.KELUAR,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = WalletIds.OVO,
                    keterangan = merchant,
                    transferCandidate = false,
                ),
            )
        }

        return ParseOutcome.NotMine
    }

    private companion object {
        val topup = Regex(
            """Top\s*up\s+sebesar\s+(Rp\s*[\d.,]+)""",
            RegexOption.IGNORE_CASE,
        )

        val topupFee = Regex(
            """(Rp\s*[\d.,]+)\s+telah\s+dipotong\s+dari\s+OVO\s+Cash""",
            RegexOption.IGNORE_CASE,
        )

        /**
         * `di`, not `ke`, for the merchant — and the sentence is wrapped in
         * marketing voice ("Yay, …🥳✨") that OVO is free to rewrite, so the
         * anchor is the verb rather than the start of the string.
         */
        val payment = Regex(
            """pembayaran\s+sebesar\s+(Rp\s*[\d.,]+)\s+di\s+(.+?)\s+telah\s+berhasil""",
            RegexOption.IGNORE_CASE,
        )
    }
}
