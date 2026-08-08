package com.nijika21.yourmoney.domain.matcher

import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.MatchState
import com.nijika21.yourmoney.domain.model.Sumber
import com.nijika21.yourmoney.domain.model.Transaction
import com.nijika21.yourmoney.domain.model.WalletIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Moving money between two of this user's own wallets fires two notifications.
 * Booked naively that is a phantom expense and a phantom income on the same day
 * — the headline figure wrong twice over. These tests are mostly about the cases
 * where the matcher must *refuse*, because a wrong merge invents a transfer and
 * deletes a real transaction.
 */
class TransferMatcherTest {

    /** The real pair from the corpus: 2.639 s apart on the actual device. */
    private val gopayOut = row(
        id = "out",
        jenis = Jenis.KELUAR,
        nominal = 8127,
        walletId = WalletIds.GOPAY,
        waktu = LIVE_PAIR_START,
    )
    private val bcaIn = row(
        id = "in",
        jenis = Jenis.MASUK,
        nominal = 8127,
        walletId = WalletIds.BCA,
        waktu = LIVE_PAIR_START + 2_639,
    )

    @Test
    fun `the live corpus pair collapses into one transfer`() {
        val merge = TransferMatcher.merge(gopayOut, bcaIn, "g1", NOW)
        assertNotNull(merge)
        requireNotNull(merge)

        assertEquals(Jenis.PINDAH_DOMPET, merge.pindah.jenis)
        assertEquals(WalletIds.GOPAY, merge.pindah.walletId)
        assertEquals(WalletIds.BCA, merge.pindah.walletTujuanId)
        assertEquals(8127L, merge.pindah.nominal)
        assertEquals(MatchState.MATCHED, merge.pindah.matchState)
    }

    @Test
    fun `the transfer reuses the outflow's id so its raw is not orphaned`() {
        // A brand-new id would have to point at one of two raws and would strand
        // the other; a later re-parse would then produce a second copy of a
        // transfer that is already in the ledger.
        val merge = requireNotNull(TransferMatcher.merge(gopayOut, bcaIn, "g1", NOW))
        assertEquals(gopayOut.id, merge.pindah.id)
        assertEquals(gopayOut.rawNotificationId, merge.pindah.rawNotificationId)
    }

    @Test
    fun `the absorbed half leaves the ledger but stays on the record`() {
        val merge = requireNotNull(TransferMatcher.merge(gopayOut, bcaIn, "g1", NOW))
        assertEquals(bcaIn.id, merge.absorbed.id)
        assertNotNull("must stop counting, or the income is doubled", merge.absorbed.deletedAt)
        assertEquals("g1", merge.absorbed.groupId)
        assertEquals(MatchState.MATCHED, merge.absorbed.matchState)
    }

    @Test
    fun `argument order does not change the result`() {
        val forwards = requireNotNull(TransferMatcher.merge(gopayOut, bcaIn, "g1", NOW))
        val backwards = requireNotNull(TransferMatcher.merge(bcaIn, gopayOut, "g1", NOW))
        assertEquals(forwards.pindah, backwards.pindah)
        assertEquals(forwards.absorbed, backwards.absorbed)
    }

    @Test
    fun `a shortfall is not a transfer`() {
        // §3.5 would read this as a 9.500 transfer plus a 2.500 admin fee. No
        // wallet on this device has ever behaved that way: the amounts always
        // agree, and a fee arrives as its own notification (OVO's Rp1.000).
        // Inferring one from a gap is a guess, and the guess costs a real
        // transaction — so this pair stays two rows and becomes a question.
        val bankOut = row("out", Jenis.KELUAR, 12_000, WalletIds.BCA, LIVE_PAIR_START)
        val walletIn =
            row("in", Jenis.MASUK, 9_500, WalletIds.SHOPEEPAY, LIVE_PAIR_START + 4_000)

        assertNull(TransferMatcher.findCounterpart(bankOut, listOf(walletIn)))
        assertNull(TransferMatcher.merge(bankOut, walletIn, "g1", NOW))
    }

    @Test
    fun `an unrelated purchase never pairs with a topup`() {
        // The regression this whole rule exists for. BcaParser deliberately
        // offers every Financial Diary row as a candidate — including card
        // purchases naming nobody — so under the old ±10.000 tolerance an
        // ordinary Rp50.000 purchase and an unrelated Rp45.000 topup a minute
        // later merged into an invented transfer plus an invented Rp5.000 fee,
        // quietly removing 45.000 from both of the day's headline figures.
        val purchase = row("buy", Jenis.KELUAR, 50_000, WalletIds.BCA, LIVE_PAIR_START)
        val topup =
            row("top", Jenis.MASUK, 45_000, WalletIds.SHOPEEPAY, LIVE_PAIR_START + 60_000)

        assertNull(TransferMatcher.findCounterpart(purchase, listOf(topup)))
    }

    @Test
    fun `a merge moves no money in or out of the ledger`() {
        // The invariant that matters: whatever the merge does to the shape of the
        // rows, every wallet's balance has to end up exactly where it started.
        val before = netByWallet(listOf(gopayOut, bcaIn))

        val merge = requireNotNull(TransferMatcher.merge(gopayOut, bcaIn, "g1", NOW))
        val after = netByWallet(listOf(merge.pindah, merge.absorbed))

        assertEquals(before, after)
    }

    @Test
    fun `two payments in the same direction never pair`() {
        val other = row("b", Jenis.KELUAR, 8127, WalletIds.BCA, LIVE_PAIR_START + 1_000)
        assertNull(TransferMatcher.findCounterpart(gopayOut, listOf(other)))
    }

    @Test
    fun `a row never pairs with something in its own wallet`() {
        val other = row("b", Jenis.MASUK, 8127, WalletIds.GOPAY, LIVE_PAIR_START + 1_000)
        assertNull(TransferMatcher.findCounterpart(gopayOut, listOf(other)))
    }

    @Test
    fun `outside the window is not a pair`() {
        val late = bcaIn.copy(waktu = LIVE_PAIR_START + TransferMatcher.WINDOW_MILLIS + 1)
        assertNull(TransferMatcher.findCounterpart(gopayOut, listOf(late)))

        val justInside = bcaIn.copy(waktu = LIVE_PAIR_START + TransferMatcher.WINDOW_MILLIS)
        assertNotNull(TransferMatcher.findCounterpart(gopayOut, listOf(justInside)))
    }

    @Test
    fun `only identical amounts pair`() {
        // Off in either direction, by any distance, is two transactions. One
        // rupiah out is enough — there is no tolerance left to lean on.
        for (nominal in listOf(8_126L, 8_128L, 9_000L, 100_000L)) {
            assertNull(
                "$nominal must not pair with 8127",
                TransferMatcher.findCounterpart(gopayOut, listOf(bcaIn.copy(nominal = nominal))),
            )
        }
        assertNotNull(TransferMatcher.findCounterpart(gopayOut, listOf(bcaIn)))
    }

    @Test
    fun `the closest candidate in time is chosen`() {
        // Two equally valid counterparts: with firstOrNull the winner was
        // whichever the query happened to return first.
        val nearer = bcaIn.copy(id = "near", waktu = LIVE_PAIR_START + 3_000)
        val further = bcaIn.copy(id = "far", waktu = LIVE_PAIR_START + 40_000)

        assertEquals("near", TransferMatcher.findCounterpart(gopayOut, listOf(nearer, further))?.id)
        assertEquals("near", TransferMatcher.findCounterpart(gopayOut, listOf(further, nearer))?.id)
    }

    @Test
    fun `rows that were never candidates are ignored`() {
        // A merchant payment, an already-matched row, or a soft-deleted one.
        assertTrue(!TransferMatcher.isOpenCandidate(gopayOut.copy(matchState = null)))
        assertTrue(!TransferMatcher.isOpenCandidate(gopayOut.copy(matchState = MatchState.MATCHED)))
        assertTrue(!TransferMatcher.isOpenCandidate(gopayOut.copy(deletedAt = NOW)))
        // An ATM row resolves both sides itself and must never be picked up.
        assertTrue(!TransferMatcher.isOpenCandidate(gopayOut.copy(jenis = Jenis.PINDAH_DOMPET)))
    }

    @Test
    fun `an expired candidate stays exactly the transaction it was`() {
        val stale = gopayOut.copy(waktu = NOW - TransferMatcher.WINDOW_MILLIS - 1)
        assertTrue(TransferMatcher.isExpired(stale, NOW))

        val expired = TransferMatcher.expire(stale, NOW)
        assertEquals(MatchState.UNMATCHED, expired.matchState)
        // Nothing about the money changes — it was always a real KELUAR.
        assertEquals(stale.jenis, expired.jenis)
        assertEquals(stale.nominal, expired.nominal)
        assertNull(expired.deletedAt)
    }

    @Test
    fun `a candidate inside its window is not expired yet`() {
        assertTrue(!TransferMatcher.isExpired(gopayOut.copy(waktu = NOW - 1_000), NOW))
    }

    private fun netByWallet(rows: List<Transaction>): Map<String, Long> {
        val net = mutableMapOf<String, Long>()
        for (row in rows) {
            if (row.deletedAt != null) continue
            net[row.walletId] = (net[row.walletId] ?: 0) + row.jenis.effectOnSource(row.nominal)
            row.walletTujuanId?.let {
                net[it] = (net[it] ?: 0) + row.jenis.effectOnDestination(row.nominal)
            }
        }
        return net.filterValues { it != 0L }
    }

    private fun row(
        id: String,
        jenis: Jenis,
        nominal: Long,
        walletId: String,
        waktu: Long,
    ) = Transaction(
        id = id,
        jenis = jenis,
        nominal = nominal,
        waktu = waktu,
        walletId = walletId,
        keterangan = "fixture",
        sumber = Sumber.OTOMATIS,
        parserId = "test",
        parserVersion = 1,
        rawNotificationId = "raw-$id",
        matchState = MatchState.PENDING,
        createdAt = waktu,
    )

    private companion object {
        const val LIVE_PAIR_START = 1_785_949_111_984
        const val NOW = LIVE_PAIR_START + 500_000
    }
}
