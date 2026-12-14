package com.nijika21.yourmoney.domain.parser

import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.money.AmountNormalizer

/**
 * BCA mobile.
 *
 * The title is useless here — it is always the app name (`BCA mobile`), never
 * the event — so everything comes out of the body. Two wordings exist:
 *
 * 1. `Financial Diary: Pemasukan sebesar IDR 8,127.00 dari ***PET **AK ***GSA di
 *    kategori Transfer Rekening.`
 * 2. `Berhasil - Tarik Tunai 100,000`
 *
 * **An ATM operation fires both of them**, seconds apart, for the same movement
 * (user, 2026-08-08). A confirmed setor tunai arrives as `Berhasil - Setor tunai
 * 150,000` *and* `Financial Diary: Pemasukan sebesar IDR 150,000 di kategori
 * Setoran Tunai`. Read naively that is the same 150 000 booked twice.
 *
 * The fix is to make both wordings produce the **same row**: when the Financial
 * Diary category mentions cash, it is not a transfer at all, it is the same
 * `PINDAH_DOMPET` the `Berhasil` line describes — identical wallets, identical
 * amount, identical keterangan. Two identical rows seconds apart is precisely
 * what [Deduplicator] collapses, and it collapses them automatically because
 * nothing else can produce two of those that close together.
 *
 * The alternative — ignoring the Financial Diary copy — was rejected: if BCA
 * ever sends only that one, ignoring it loses the transaction outright, and
 * silence is the failure mode this whole design is built to avoid.
 *
 * **Scoped to `com.bca` alone.** `com.bca.mybca.omni.android` is whitelisted for
 * capture but has never delivered a notification, so its wording is unknown —
 * claiming it here would be a parser written against a guess. When myBCA finally
 * fires, its raw lands in the UNRECOGNIZED queue with the real wording in it.
 */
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

    /**
     * `Dana masuk melalui layanan BI-Fast sebesar Rp 10,000.00`.
     *
     * An incoming interbank transfer arrives **twice**, the same way an ATM
     * operation does: this line and a `Financial Diary: Pemasukan … dari <mask>`
     * line, 1.431 s apart on the device. Both become a MASUK of the same amount
     * into the same wallet, so [Deduplicator] collapses them well inside the
     * auto-merge window, and the diary copy wins because it arrives first and
     * carries the sender's name instead of the rail's.
     *
     * Left unparsed this simply sat in the UNRECOGNIZED queue forever, which is
     * why it is here rather than ignored.
     */
    private fun biFast(body: String, raw: RawNotification): ParseOutcome? {
        val match = biFast.find(body) ?: return null
        val nominal = AmountNormalizer.parse(match.groupValues[1]) ?: return null
        return ParseOutcome.Parsed(
            ParsedTransaction(
                jenis = Jenis.MASUK,
                nominal = nominal,
                waktu = raw.postTime,
                walletId = WalletIds.BCA,
                // Names the rail, not the sender. The diary twin knows who.
                keterangan = "Transfer masuk",
                transferCandidate = true,
            ),
        )
    }

    /**
     * The `Berhasil - <op> Tunai <amount>` line.
     *
     * Cash has no app, so the other side can never post a notification of its
     * own. Both wallets are known right here, which is why this resolves to
     * `PINDAH_DOMPET` immediately and never enters the transfer matcher — a
     * structurally unpairable candidate would sit PENDING until it timed out and
     * then be raised as an unmatched transfer the user has to answer about
     * nothing (§3.5's named edge case).
     */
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

        val kategori = diaryKategori.find(body)?.groupValues?.get(1)?.trim()

        // A cash category means this is the ATM operation's second notification,
        // not a transfer. Direction comes from Pemasukan/Pengeluaran, which is
        // certain, rather than from the category text, which is not: only
        // "Setoran Tunai" has been seen verbatim, and the withdrawal wording is
        // still unconfirmed (`handoff.md` §6 item 12). Matching on the word
        // "tunai" needs no guess about the rest of it.
        if (kategori != null && kategori.contains("tunai", ignoreCase = true)) {
            val movement = if (masuk) setorTunai else tarikTunai
            return movement.toOutcome(nominal, raw)
        }

        // Everything else is a real movement. A counterparty is the best label
        // when there is one, but plenty of rows have none at all — a card
        // purchase reads `Financial Diary: Pengeluaran sebesar IDR 10,000.00 di
        // kategori Belanja.` and nothing more. Requiring one dropped those into
        // the UNRECOGNIZED queue, which is a real expense quietly missing from
        // the ledger, so the category carries the label instead.
        val counterparty = diaryCounterparty.find(body)?.groupValues?.get(1)?.trim()
            ?.takeIf { it.isNotEmpty() }
        val label = counterparty ?: kategori?.takeIf { it.isNotEmpty() } ?: return null

        return ParseOutcome.Parsed(
            ParsedTransaction(
                jenis = if (masuk) Jenis.MASUK else Jenis.KELUAR,
                nominal = nominal,
                waktu = raw.postTime,
                walletId = WalletIds.BCA,
                keterangan = label,
                // **Every** diary row is offered to the matcher, including the
                // ones naming nobody. It is tempting to exclude those as retail
                // purchases, and that was tried — but an OVO topup debits BCA as
                // `di kategori Pembayaran` with no counterparty at all, 886 ms
                // before OVO announces the matching credit. Excluding it left a
                // phantom expense *and* a phantom income, both in the headline
                // figures. A candidate that never finds a partner only ends up
                // UNMATCHED and stays the correct KELUAR it already was, so the
                // errors are nowhere near symmetric.
                transferCandidate = true,
            ),
        )
    }

    /**
     * A movement between BCA and cash. [keterangan] is fixed rather than taken
     * from the notification so that both of an ATM operation's two notifications
     * produce a byte-identical row — whichever one the deduplicator keeps, the
     * ledger reads the same.
     */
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

        /**
         * The dash class covers the hyphen plus the en/em dashes an OEM font or a
         * copy rewrite could substitute. The amount carries no `Rp`/`IDR` marker
         * at all, which is safe only because the phrase in front of it anchors it.
         */
        val cashOperations: List<Pair<Regex, CashMovement>> = listOf(
            Regex("""Berhasil\s*[-–—]?\s*Tarik\s+Tunai\s+(?:(?:Rp|IDR)\s*)?([\d.,]*\d)""", RegexOption.IGNORE_CASE) to
                tarikTunai,
            Regex("""Berhasil\s*[-–—]?\s*Setor\s+Tunai\s+(?:(?:Rp|IDR)\s*)?([\d.,]*\d)""", RegexOption.IGNORE_CASE) to
                setorTunai,
        )

        /**
         * Split into three patterns rather than one, because the parts are
         * genuinely optional and in no fixed combination: the confirmed setor
         * tunai diary line has a category and **no** counterparty, while the
         * transfer sample has both.
         */
        val diaryHead = Regex(
            """Financial\s+Diary:\s*(Pemasukan|Pengeluaran)\s+sebesar\s+IDR\s*([\d.,]*\d)""",
            RegexOption.IGNORE_CASE,
        )

        /**
         * Ends at the first full stop or newline rather than running to the end
         * of the body, which is load-bearing twice over.
         *
         * The old `(.+?)\.?\s*$` was lazy but still had to reach `$`, so it
         * swallowed whatever followed: `di kategori Belanja. Butuh uang tunai?
         * Tarik di ATM.` yielded the category *"Belanja. Butuh uang tunai? Tarik
         * di ATM"*, which contains "tunai" — and the cash branch below then books
         * an ordinary card purchase as `PINDAH_DOMPET bca→tunai`, inflating the
         * cash balance and hiding the spending. One promotional sentence in BCA's
         * copy was enough.
         *
         * The same anchor also failed on any body with a second line (`$` is not
         * MULTILINE and `.` does not cross `\n`), which returned no category at
         * all and dropped confirmed cash rows into UNRECOGNIZED.
         */
        val diaryKategori = Regex("""di\s+kategori\s+([^.\n]+)""", RegexOption.IGNORE_CASE)

        /** MULTILINE so a trailing second line cannot hide the counterparty. */
        val diaryCounterparty = Regex(
            """\s(?:dari|ke)\s+(.+?)(?:\s+di\s+kategori\s|\.?\s*$)""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE),
        )

        /** Note the space after `Rp` here — BCA writes it both ways. */
        val biFast = Regex(
            """Dana\s+masuk\s+melalui\s+layanan\s+BI-Fast\s+sebesar\s+(Rp\s*[\d.,]*\d)""",
            RegexOption.IGNORE_CASE,
        )
    }
}
