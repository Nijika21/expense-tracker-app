package com.nijika21.yourmoney.data.repository

import com.nijika21.yourmoney.data.db.entity.RawNotificationEntity
import com.nijika21.yourmoney.domain.matcher.TransferMatcher
import com.nijika21.yourmoney.domain.model.DupState
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.MatchState
import com.nijika21.yourmoney.domain.model.ParseState
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.parser.NotificationParser
import com.nijika21.yourmoney.domain.parser.ParseOutcome
import com.nijika21.yourmoney.domain.parser.ParsedTransaction
import com.nijika21.yourmoney.domain.parser.ParserRegistry
import com.nijika21.yourmoney.domain.time.FixedTimeProvider
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * The pipeline itself — the highest-risk file in the project, and until now the
 * only substantial one with no tests at all.
 *
 * Every case below is a bug that actually happened or was found by audit, not a
 * hypothetical. They need no device: `ParsingRepository` talks only to DAOs, so
 * faithful in-memory fakes ([FakeTransactionDao]) reproduce the exact
 * interleavings that cost real money to discover.
 */
class ParsingRepositoryTest {

    private val rawDao = FakeRawNotificationDao()
    private val txDao = FakeTransactionDao()
    private val time = FixedTimeProvider(Instant.ofEpochMilli(T0 + 10_000_000))

    private fun repository(vararg parsers: NotificationParser) = ParsingRepository(
        rawDao = rawDao,
        ledger = LedgerRepository(FakeWalletDao(), txDao, FakeReconcileDao(), time),
        registry = ParserRegistry(parsers.toList()),
        time = time,
    )

    // ---------------------------------------------------------------- races

    @Test
    fun `two concurrent sweeps cannot book one notification twice`() = runTest {
        // The audit's headline. Three places start a sweep independently and the
        // application scope is multi-threaded, so this interleaving is the normal
        // cold start. Five separate things that looked like guards all fail
        // together: the exists-check is check-then-act, the ids are fresh UUIDs
        // so ABORT never fires, rawNotificationId is not unique, and the
        // deduplicator deliberately refuses to merge two rows off one raw.
        rawDao.insert(raw("r1", "masuk 150000", postTime = T0))
        val repo = repository(StubParser())

        // Suspend the winner *after* its exists-check and *before* its insert,
        // which is the only window the race actually occupies. Verified to
        // discriminate: with `gate.withLock` removed from parsePending this test
        // fails with two rows.
        var suspendOnce = true
        txDao.beforeInsert = {
            if (suspendOnce) {
                suspendOnce = false
                yield()
            }
        }

        // Joined explicitly: runTest only awaits its children after the body
        // returns, so asserting without this measures an empty database.
        listOf(
            launch { repo.parsePending() },
            launch { repo.parsePending() },
        ).joinAll()

        assertEquals("one notification, one row", 1, txDao.live().size)
        assertEquals(150_000L, txDao.live().single().nominal)
    }

    @Test
    fun `a raw that already produced a row is never parsed into a second one`() = runTest {
        rawDao.insert(raw("r1", "masuk 150000", postTime = T0))
        val repo = repository(StubParser())

        repo.parsePending()
        // Send it back through the queue, as the UNRECOGNIZED repair path does.
        rawDao.markState("r1", ParseState.BARU.name, null)
        repo.parsePending()

        assertEquals(1, txDao.live().size)
        assertEquals(ParseState.PARSED.name, rawDao.statesById()["r1"])
    }

    // ------------------------------------------------------------- failures

    @Test
    fun `a throwing parser is counted, leaves the raw for later, and does not stop the queue`() =
        runTest {
            // This was the one path where a transaction could vanish with no
            // evidence anywhere: the raw correctly stayed BARU, the exception went
            // to getOrDefault, and diagnostics read parsed=0 unrecognized=0 —
            // indistinguishable from having nothing to do.
            rawDao.insert(raw("bad", "boom", postTime = T0))
            rawDao.insert(raw("good", "masuk 150000", postTime = T0 + 1_000))

            val run = repository(ExplodingParser(), StubParser()).parsePending()

            assertEquals(1, run.failed)
            assertNotNull("the failure must say what broke", run.lastError)
            assertEquals("the rest of the queue still lands", 1, run.parsed)
            assertEquals(ParseState.BARU.name, rawDao.statesById()["bad"])
            assertEquals(ParseState.PARSED.name, rawDao.statesById()["good"])
        }

    @Test
    fun `a queue where everything throws terminates instead of spinning`() = runTest {
        // The drain loop re-reads BARU until it is empty. Rows that throw stay
        // BARU, so without a no-progress check the loop would never end.
        repeat(3) { rawDao.insert(raw("bad$it", "boom", postTime = T0 + it)) }

        val run = repository(ExplodingParser()).parsePending()

        assertEquals(3, run.failed)
        assertEquals(0, run.parsed)
    }

    // --------------------------------------------------------------- drain

    @Test
    fun `a backlog larger than one batch still pairs a transfer across the boundary`() = runTest {
        // Parsing one batch and then expiring every stale candidate meant the
        // first half of a transfer was closed to UNMATCHED before the second half
        // was ever read — and isOpenCandidate requires PENDING, so the pair could
        // never merge afterwards. A phantom expense AND a phantom income at once.
        rawDao.insert(raw("out", "keluar 8127 candidate", postTime = T0))
        repeat(3) { rawDao.insert(raw("filler$it", "keluar 500", postTime = T0 + 100 + it)) }
        rawDao.insert(raw("in", "masuk 8127 candidate", postTime = T0 + 2_639))

        // A batch of two forces the pair into different batches.
        val run = repository(StubParser()).parsePending(limit = 2)

        assertEquals("everything is drained, not just the first batch", 5, run.parsed)
        assertEquals(1, run.merged)

        val transfer = txDao.live().single { it.jenis == Jenis.PINDAH_DOMPET.name }
        assertEquals(8_127L, transfer.nominal)
        assertEquals(WalletIds.GOPAY, transfer.walletId)
        assertEquals(WalletIds.BCA, transfer.walletTujuanId)
        assertEquals(MatchState.MATCHED.name, transfer.matchState)
    }

    // ----------------------------------------------------------- duplicates

    @Test
    fun `the two notifications of one ATM operation collapse to a single row`() = runTest {
        // 10.209 s apart on the device — inside the auto-merge tier.
        rawDao.insert(raw("a", "masuk 150000", postTime = T0))
        rawDao.insert(raw("b", "masuk 150000", postTime = T0 + 10_209))

        val run = repository(StubParser()).parsePending()

        assertEquals(2, run.parsed)
        assertEquals(1, run.autoDeduped)
        assertEquals(1, txDao.live().size)
        assertEquals(150_000L, txDao.live().sumOf { it.nominal })
    }

    @Test
    fun `past the auto-merge window both rows keep counting until a human answers`() = runTest {
        rawDao.insert(raw("a", "masuk 150000", postTime = T0))
        rawDao.insert(raw("b", "masuk 150000", postTime = T0 + 30_000))
        val repo = repository(StubParser())

        val run = repo.parsePending()
        assertEquals(1, run.flaggedForReview)
        assertEquals("being unsure is not a reason to hide money", 2, txDao.live().size)

        val flagged = txDao.live().single { it.dupState == DupState.MUNGKIN.name }
        repo.answerDuplicateQuestion(flagged.id, sameTransaction = true)

        assertEquals(1, txDao.live().size)
    }

    @Test
    fun `an answered question is not asked again on the next sweep`() = runTest {
        // reject() used to clear the state to null, which is exactly what the
        // repair pass looks for, so the same question came back on every app
        // start with the same groupId. An answer that does not stick is not one.
        rawDao.insert(raw("a", "masuk 150000", postTime = T0))
        rawDao.insert(raw("b", "masuk 150000", postTime = T0 + 30_000))
        val repo = repository(StubParser())
        repo.parsePending()

        val flagged = txDao.live().single { it.dupState == DupState.MUNGKIN.name }
        repo.answerDuplicateQuestion(flagged.id, sameTransaction = false)
        assertEquals(DupState.BUKAN.name, txDao.rows.getValue(flagged.id).dupState)

        repeat(3) { repo.sweepIncludingUnrecognized() }

        assertEquals("both rows survive", 2, txDao.live().size)
        assertNull(
            "and nothing re-flags the one already ruled on",
            txDao.live().firstOrNull { it.dupState == DupState.MUNGKIN.name },
        )
    }

    // ------------------------------------------------------------ idempotency

    @Test
    fun `sweeping repeatedly changes nothing after the first pass`() = runTest {
        rawDao.insert(raw("out", "keluar 8127 candidate", postTime = T0))
        rawDao.insert(raw("in", "masuk 8127 candidate", postTime = T0 + 2_639))
        rawDao.insert(raw("noise", "nothing", postTime = T0 + 5_000))
        val repo = repository(StubParser())

        repo.sweepIncludingUnrecognized()
        val afterFirst = txDao.rows.values.map { it.copy(editedAt = null) }.toSet()

        repeat(3) { repo.sweepIncludingUnrecognized() }

        assertEquals(afterFirst, txDao.rows.values.map { it.copy(editedAt = null) }.toSet())
    }

    @Test
    fun `a row the user deleted is never brought back by a later sweep`() = runTest {
        // The column-scoped writes are guarded on `deletedAt IS NULL`. The old
        // full-row update carried the snapshot's null deletedAt back to disk and
        // the row started counting again, with nothing on screen to explain it.
        rawDao.insert(raw("out", "keluar 8127 candidate", postTime = T0))
        val repo = repository(StubParser())
        repo.parsePending()

        val row = txDao.live().single()
        txDao.softDelete(row.id, time.nowMillis())

        repeat(2) { repo.sweepIncludingUnrecognized() }

        assertTrue("stays deleted", txDao.live().isEmpty())
    }

    @Test
    fun `an unpaired candidate expires as the plain transaction it always was`() = runTest {
        rawDao.insert(raw("out", "keluar 8127 candidate", postTime = T0))

        repository(StubParser()).parsePending()

        val row = txDao.live().single()
        assertEquals(Jenis.KELUAR.name, row.jenis)
        assertEquals(8_127L, row.nominal)
        assertEquals(MatchState.UNMATCHED.name, row.matchState)
        assertNull("expiring must not delete money", row.deletedAt)
    }

    // --------------------------------------------------------------- lastRun

    @Test
    fun `lastRun is a zeroed run before any sweep has happened`() = runTest {
        assertEquals(0, repository(StubParser()).lastRun.value.settled)
    }

    @Test
    fun `lastRun reflects the most recent sweep, not a running total`() = runTest {
        // Diagnostik has nothing to await a return value from — the listener
        // fires a sweep and moves on — so it has to read state instead. That
        // state must be this run's alone, or a failure from hours ago would
        // read as still happening right now.
        rawDao.insert(raw("bad", "boom", postTime = T0))
        val repo = repository(ExplodingParser(), StubParser())
        repo.parsePending()
        assertEquals(1, repo.lastRun.value.failed)

        // Take "bad" out of the queue rather than fixing it, so a second clean
        // sweep is the whole story — if lastRun accumulated instead of
        // replacing, failed would still read 1 here.
        rawDao.markState("bad", ParseState.IGNORED.name, null)
        rawDao.insert(raw("good", "masuk 150000", postTime = T0 + 1_000))

        repo.parsePending()
        assertEquals(0, repo.lastRun.value.failed)
        assertEquals(1, repo.lastRun.value.parsed)
    }

    // ------------------------------------------------------------- fixtures

    private fun raw(id: String, body: String, postTime: Long) = RawNotificationEntity(
        id = id,
        packageName = PKG,
        sbnKey = "key-$id",
        title = "Stub",
        text = body,
        bigText = body,
        postTime = postTime,
        contentHash = "hash-$id",
        parseState = ParseState.BARU.name,
        parserId = null,
        receivedAt = postTime,
    )

    /**
     * Reads a deliberately trivial grammar — `<masuk|keluar> <amount>
     * [candidate]` — so the tests exercise the *pipeline* rather than a real
     * bank's regex. `ParserCorpusTest` is where real wordings belong.
     */
    private class StubParser : NotificationParser {
        override val id = "stub"
        override val version = 1
        override val packages = setOf(PKG)

        override fun parse(raw: RawNotification): ParseOutcome {
            val parts = (raw.text ?: return ParseOutcome.NotMine).split(" ")
            val jenis = when (parts.firstOrNull()) {
                "masuk" -> Jenis.MASUK
                "keluar" -> Jenis.KELUAR
                else -> return ParseOutcome.NotMine
            }
            val nominal = parts.getOrNull(1)?.toLongOrNull() ?: return ParseOutcome.NotMine
            return ParseOutcome.Parsed(
                ParsedTransaction(
                    jenis = jenis,
                    nominal = nominal,
                    waktu = raw.postTime,
                    walletId = if (jenis == Jenis.MASUK) WalletIds.BCA else WalletIds.GOPAY,
                    keterangan = "stub",
                    transferCandidate = parts.contains("candidate"),
                ),
            )
        }
    }

    private class ExplodingParser : NotificationParser {
        override val id = "boom"
        override val version = 1
        override val packages = setOf(PKG)

        override fun parse(raw: RawNotification): ParseOutcome =
            if (raw.text == "boom") error("parser blew up") else ParseOutcome.NotMine
    }

    private companion object {
        const val PKG = "com.example.stub"
        const val T0 = 1_786_168_800_000

        init {
            // Guards an assumption the drain test leans on.
            check(TransferMatcher.WINDOW_MILLIS > 2_639)
        }
    }
}
