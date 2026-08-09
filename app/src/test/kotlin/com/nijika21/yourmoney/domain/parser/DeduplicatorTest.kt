package com.nijika21.yourmoney.domain.parser

import com.nijika21.yourmoney.domain.model.DupState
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
 * The two-tier duplicate rule (§3.6 as amended — see `handoff.md` §5).
 *
 * The tests below are really about one asymmetry. A missed merge shows one
 * transaction as two: visible, and fixable in a tap. A wrong merge silently
 * deletes money the user really spent, and nothing on any screen says so. So
 * everything that is not certain has to end up as a question rather than an
 * action.
 */
class DeduplicatorTest {

    private val first = row("a", waktu = T0)

    @Test
    fun `BCA's two ATM notifications are merged without asking`() {
        // The real gaps, measured on the device: 10.209s for setor tunai and
        // 11.782s for tarik tunai. Both must clear the auto-merge bar — at the
        // original 10s they did not, and every ATM operation raised a question
        // the user should never have been asked.
        for (gap in listOf(10_209L, 11_782L)) {
            val row = row("b", waktu = T0 + gap)
            val itsTwin = requireNotNull(Deduplicator.findEarlierTwin(row, listOf(first)))
            assertEquals(
                "a real ${gap}ms ATM pair must merge silently",
                Deduplicator.Verdict.AUTO_MERGE,
                Deduplicator.verdictFor(row, itsTwin),
            )
        }

        val second = row("b", waktu = T0 + 10_209)
        val twin = requireNotNull(Deduplicator.findEarlierTwin(second, listOf(first)))

        assertEquals(first.id, twin.id)
        assertEquals(Deduplicator.Verdict.AUTO_MERGE, Deduplicator.verdictFor(second, twin))

        val confirmed = Deduplicator.confirm(second, "g1", NOW)
        assertEquals(DupState.DUPLIKAT, confirmed.dupState)
        assertNotNull("a confirmed duplicate must stop counting", confirmed.deletedAt)
        assertEquals("g1", confirmed.groupId)
    }

    @Test
    fun `a match past the auto-merge window is only ever a question`() {
        val second = row("b", waktu = T0 + Deduplicator.AUTO_MERGE_MILLIS + 1)
        val twin = requireNotNull(Deduplicator.findEarlierTwin(second, listOf(first)))

        assertEquals(Deduplicator.Verdict.ASK, Deduplicator.verdictFor(second, twin))

        val flagged = Deduplicator.flag(second, twin, "g1", NOW)
        assertEquals(DupState.MUNGKIN, flagged.dupState)
        // The whole point of the deviation: it keeps counting until answered.
        assertNull("a flagged row must still count in every total", flagged.deletedAt)
        assertEquals(second.nominal, flagged.nominal)
        assertEquals(second.jenis, flagged.jenis)
    }

    @Test
    fun `the auto-merge boundary is inclusive`() {
        val onTheLine = row("b", waktu = T0 + Deduplicator.AUTO_MERGE_MILLIS)
        val twin = requireNotNull(Deduplicator.findEarlierTwin(onTheLine, listOf(first)))
        assertEquals(Deduplicator.Verdict.AUTO_MERGE, Deduplicator.verdictFor(onTheLine, twin))
    }

    @Test
    fun `answering no leaves two independent transactions`() {
        val second = row("b", waktu = T0 + 30_000)
        val twin = requireNotNull(Deduplicator.findEarlierTwin(second, listOf(first)))
        val flagged = Deduplicator.flag(second, twin, "g1", NOW)

        val kept = Deduplicator.reject(flagged, NOW)
        assertEquals(DupState.BUKAN, kept.dupState)
        assertNull("both rows keep counting", kept.deletedAt)
        assertEquals(second.nominal, kept.nominal)
    }

    @Test
    fun `an answered question is never asked again`() {
        // The bug: reject() used to clear the state back to null, and null is
        // precisely what the repair pass looks for ("never examined"). Every
        // filter still matched, the verdict was still ASK, and the same groupId
        // came back — so the identical question reappeared on the next app start,
        // and the one after that, forever.
        val second = row("b", waktu = T0 + 30_000)
        val twin = requireNotNull(Deduplicator.findEarlierTwin(second, listOf(first)))
        val answered = Deduplicator.reject(Deduplicator.flag(second, twin, "g1", NOW), NOW)

        assertNull(
            "a row the user has ruled on must not be re-flagged",
            Deduplicator.findEarlierTwin(answered, listOf(first)),
        )
    }

    @Test
    fun `a hand-typed row is never merged away without asking`() {
        // Two rows that agree but come from different kinds of source are the one
        // case this rule genuinely cannot read: the user may have logged the very
        // transaction the parser later found, or a different one of the same
        // size. `sameRaw` cannot separate them either — a manual row has no raw —
        // so the only safe verdict is a question.
        val typed = row("a", waktu = T0, sumber = Sumber.MANUAL)
        val parsed = row("b", waktu = T0 + 5_000, sumber = Sumber.OTOMATIS)

        val twin = requireNotNull(Deduplicator.findEarlierTwin(parsed, listOf(typed)))
        assertEquals(Deduplicator.Verdict.ASK, Deduplicator.verdictFor(parsed, twin))
    }

    @Test
    fun `rows sharing a millisecond resolve in exactly one direction`() {
        // With a plain `<=` each row was the other's earlier twin, so which one
        // got deleted came down to whichever SQLite returned first. On an
        // incoming BCA transfer that is not academic: one copy names the sender
        // and the other only names the rail.
        val a = row("aaa", waktu = T0)
        val b = row("bbb", waktu = T0)

        assertNotNull(Deduplicator.findEarlierTwin(b, listOf(a)))
        assertNull(Deduplicator.findEarlierTwin(a, listOf(b)))
    }

    @Test
    fun `outside the window nothing is a duplicate`() {
        val late = row("b", waktu = T0 + Deduplicator.WINDOW_MILLIS + 1)
        assertNull(Deduplicator.findEarlierTwin(late, listOf(first)))
    }

    @Test
    fun `a different wallet, amount or direction is a different transaction`() {
        val waktu = T0 + 1_000
        assertNull(
            "different wallet",
            Deduplicator.findEarlierTwin(
                row("b", waktu = waktu, walletId = WalletIds.GOPAY),
                listOf(first),
            ),
        )
        assertNull(
            "different amount",
            Deduplicator.findEarlierTwin(row("b", waktu = waktu, nominal = 150_001), listOf(first)),
        )
        assertNull(
            "different direction",
            Deduplicator.findEarlierTwin(row("b", waktu = waktu, jenis = Jenis.KELUAR), listOf(first)),
        )
    }

    @Test
    fun `a different destination is a different transfer`() {
        // Two moves of the same size out of one wallet to two different wallets
        // are not one event, however close together they land.
        val source = row("a", waktu = T0, jenis = Jenis.PINDAH_DOMPET, tujuan = WalletIds.BCA)
        val elsewhere =
            row("b", waktu = T0 + 1_000, jenis = Jenis.PINDAH_DOMPET, tujuan = WalletIds.GOPAY)
        assertNull(Deduplicator.findEarlierTwin(elsewhere, listOf(source)))

        val sameTarget =
            row("c", waktu = T0 + 1_000, jenis = Jenis.PINDAH_DOMPET, tujuan = WalletIds.BCA)
        assertNotNull(Deduplicator.findEarlierTwin(sameTarget, listOf(source)))
    }

    @Test
    fun `only the later row is ever flagged`() {
        // Otherwise the pair resolves differently depending on which notification
        // the parser happened to reach first.
        val second = row("b", waktu = T0 + 3_000)
        assertNull(Deduplicator.findEarlierTwin(first, listOf(second)))
        assertNotNull(Deduplicator.findEarlierTwin(second, listOf(first)))
    }

    @Test
    fun `two rows from one notification are a re-parse bug, not a duplicate`() {
        // Merging these would hide the bug behind a feature.
        val sameRaw = row("b", waktu = T0 + 1_000).copy(rawNotificationId = first.rawNotificationId)
        assertNull(Deduplicator.findEarlierTwin(sameRaw, listOf(sameRaw.copy(id = "a"), first)))
    }

    @Test
    fun `a transfer candidate is still checked for duplicates`() {
        // The bug this guards: rows are born PENDING the moment they are
        // transfer candidates, and the pipeline deduplicates BEFORE matching, so
        // treating PENDING as "already settled" skipped every candidate. One
        // incoming transfer arrived as two notifications 1.431s apart, both
        // candidates, neither compared to the other — and the day's Masuk read
        // Rp200.000 against a real Rp190.000.
        val earlier = row("a", waktu = T0).copy(matchState = MatchState.PENDING)
        val later = row("b", waktu = T0 + 1_431).copy(matchState = MatchState.PENDING)

        val twin = Deduplicator.findEarlierTwin(later, listOf(earlier))
        assertNotNull("a PENDING row must still be deduplicated", twin)
        assertEquals(Deduplicator.Verdict.AUTO_MERGE, Deduplicator.verdictFor(later, twin!!))
    }

    @Test
    fun `a row already ruled on for duplication is not asked about again`() {
        val second = row("b", waktu = T0 + 3_000)
        for (state in DupState.entries) {
            assertNull(
                "$state is an answer, not an invitation to ask again",
                Deduplicator.findEarlierTwin(second.copy(dupState = state), listOf(first)),
            )
        }
    }

    @Test
    fun `the transfer verdict has no say over the duplicate question`() {
        val second = row("b", waktu = T0 + 3_000)
        // These are two independent questions and, since schema 2, two
        // independent columns. Reading matchState here tangled them: excluding
        // PENDING once skipped every transfer candidate and let an incoming
        // transfer count twice, and excluding MATCHED meant a row merged into a
        // transfer was treated as settled for a question nobody had asked.
        for (state in MatchState.entries) {
            assertNotNull(
                "$state says nothing about whether this is a duplicate",
                Deduplicator.findEarlierTwin(second.copy(matchState = state), listOf(first)),
            )
        }
    }

    @Test
    fun `a soft-deleted row is neither flagged nor matched against`() {
        val second = row("b", waktu = T0 + 3_000)
        assertNull(Deduplicator.findEarlierTwin(second, listOf(first.copy(deletedAt = NOW))))
        assertNull(Deduplicator.findEarlierTwin(second.copy(deletedAt = NOW), listOf(first)))
    }

    @Test
    fun `the closest twin is the one reported`() {
        val older = row("old", waktu = T0)
        val nearer = row("near", waktu = T0 + 20_000)
        val subject = row("b", waktu = T0 + 25_000)
        assertEquals("near", Deduplicator.findEarlierTwin(subject, listOf(older, nearer))?.id)
    }

    private fun row(
        id: String,
        waktu: Long,
        jenis: Jenis = Jenis.MASUK,
        nominal: Long = 150_000,
        walletId: String = WalletIds.BCA,
        tujuan: String? = null,
        sumber: Sumber = Sumber.OTOMATIS,
    ) = Transaction(
        id = id,
        jenis = jenis,
        nominal = nominal,
        waktu = waktu,
        walletId = walletId,
        walletTujuanId = tujuan,
        keterangan = "fixture",
        sumber = sumber,
        parserId = "test",
        parserVersion = 1,
        rawNotificationId = "raw-$id",
        matchState = null,
        createdAt = waktu,
    )

    private companion object {
        const val T0 = 1_786_168_800_000
        const val NOW = T0 + 500_000
    }
}
