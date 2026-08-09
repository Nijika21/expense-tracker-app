package com.nijika21.yourmoney.data.repository

import com.nijika21.yourmoney.data.db.dao.RawNotificationDao
import com.nijika21.yourmoney.data.db.entity.toDomain
import com.nijika21.yourmoney.domain.capture.CaptureSignal
import com.nijika21.yourmoney.domain.capture.TransactionSignal
import com.nijika21.yourmoney.domain.matcher.TransferMatcher
import com.nijika21.yourmoney.domain.model.DupState
import com.nijika21.yourmoney.domain.model.MatchState
import com.nijika21.yourmoney.domain.model.ParseState
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.domain.model.Transaction
import com.nijika21.yourmoney.domain.parser.Deduplicator
import com.nijika21.yourmoney.domain.parser.ParseOutcome
import com.nijika21.yourmoney.domain.parser.ParserRegistry
import com.nijika21.yourmoney.domain.time.TimeProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** What one sweep did. Surfaced in diagnostics; also what the tests assert on. */
data class ParseRun(
    val parsed: Int = 0,
    val ignored: Int = 0,
    val unrecognized: Int = 0,
    val merged: Int = 0,
    val autoDeduped: Int = 0,
    val flaggedForReview: Int = 0,
    val expired: Int = 0,
    /**
     * Raws that threw and were left BARU for the next sweep.
     *
     * Counted rather than swallowed. A throwing parser used to be the one way a
     * transaction could vanish with **no** evidence anywhere: the raw stayed
     * BARU, the exception went to `getOrDefault`, and diagnostics read
     * `parsed=0 unrecognized=0` — indistinguishable from an empty queue. That is
     * strictly worse than the UNRECOGNIZED path, which exists precisely so a
     * wording nobody handles stays visible.
     */
    val failed: Int = 0,
    /** The most recent failure, so diagnostics can say *what* broke, not just that something did. */
    val lastError: String? = null,
) {
    /** Raws this run moved out of BARU. Drives the drain loop's termination. */
    val settled: Int get() = parsed + ignored + unrecognized
}

/**
 * The second half of the ingestion pipeline (TDD §3.3): raws in, ledger rows out.
 *
 * ```
 * raw (BARU) → ParserRegistry → Deduplicator → TransferMatcher → transaction
 * ```
 *
 * Runs whenever a notification is captured and once at app start, which is what
 * lets the matcher and the deduplicator work without any scheduled job: both
 * only ever compare a new row against rows already in the database, so a sweep
 * reproduces exactly what live parsing would have done. That is also why the
 * queue is drained **oldest first** — handing the matcher the second half of a
 * pair before the first would leave both unmatched.
 */
@Singleton
class ParsingRepository @Inject constructor(
    private val rawDao: RawNotificationDao,
    private val ledger: LedgerRepository,
    private val registry: ParserRegistry,
    private val time: TimeProvider,
) {

    /**
     * One sweep at a time, whoever asked.
     *
     * Every stage here is a read-modify-write over a whole-table snapshot, and
     * three places start one independently — app start, the shade backfill on
     * listener connect, and every captured notification — all into an
     * application scope backed by a multi-threaded dispatcher. The overlap is not
     * exotic; it *is* the cold-start sequence, because the process is starting
     * precisely because the system is binding the listener.
     *
     * Concurrently, three things break. Two sweeps both read a raw as unparsed
     * and both write a row for it — `sudahAdaUntukRaw` is a check-then-act, the
     * ids are fresh UUIDs so `ABORT` never fires, and `Deduplicator` deliberately
     * refuses to merge two rows off one raw, so the double count is permanent.
     * Two rows both find the same open counterpart and both merge against it,
     * soft-deleting two inflows for one transfer. And [expireStaleCandidates]
     * writes a stale snapshot over a merge that landed in between, turning a
     * `PINDAH_DOMPET` back into a plain KELUAR while its other half stays
     * deleted.
     *
     * A single lock closes all three. It is cheap: the work is IO-bound and there
     * is no second sweep worth running in parallel with the first.
     */
    private val gate = Mutex()

    private val _lastRun = MutableStateFlow(ParseRun())

    /**
     * What the most recent sweep did. Diagnostik reads this rather than a
     * return value, because nothing that triggers a sweep — the listener, app
     * start — sticks around to receive one. Starts at a zeroed [ParseRun]
     * before the first sweep has run, which reads the same as "nothing to do"
     * rather than "unknown"; that is fine, since a fresh app start runs one
     * within moments anyway.
     */
    val lastRun: StateFlow<ParseRun> = _lastRun.asStateFlow()

    /**
     * Rows the deduplicator could not settle on its own. Still counted in every
     * total while they wait — see [Deduplicator].
     */
    fun observeDuplicateQuestions(): Flow<List<Transaction>> =
        ledger.observeDuplicateQuestions()

    /**
     * Answers one of those questions. [sameTransaction] true collapses the row
     * out of every figure (it stays on the record); false restores it to an
     * ordinary transaction and stops asking.
     */
    suspend fun answerDuplicateQuestion(id: String, sameTransaction: Boolean) = gate.withLock {
        val row = ledger.transaksi(id) ?: return@withLock
        if (row.dupState != DupState.MUNGKIN) return@withLock
        val now = time.nowMillis()
        ledger.terapkanKeputusan(
            if (sameTransaction) {
                Deduplicator.confirm(row, row.groupId, now)
            } else {
                Deduplicator.reject(row, now)
            },
            now,
        )
    }

    /**
     * Parses everything still marked [ParseState.BARU], then closes out transfer
     * candidates whose window has passed.
     *
     * Each raw is independent: one that throws is left BARU and the sweep
     * continues, because a single malformed row must not stop the rest of the
     * queue from reaching the ledger.
     */
    suspend fun parsePending(limit: Int = 500): ParseRun = gate.withLock {
        drainPending(limit).also { _lastRun.value = it }
    }

    /**
     * The body of [parsePending], without the lock, so the sweep can reuse it.
     * [gate] is not reentrant — calling the public method from inside the lock
     * would deadlock the whole pipeline on the first app start.
     *
     * **Drains the queue before expiring anything.** The old version parsed one
     * batch of [limit] and then immediately closed every stale candidate, so with
     * a backlog larger than a batch — three days of XOS killing the app is enough
     * — a transfer's first half was expired to UNMATCHED before its counterpart
     * was ever read, and `isOpenCandidate` requires PENDING, so the pair could
     * never merge afterwards. That is a phantom expense *and* a phantom income,
     * the exact double-wrong figure the matcher exists to prevent. Nothing
     * re-invoked the sweep either, so the remainder sat BARU until the next
     * notification happened to arrive.
     */
    private suspend fun drainPending(limit: Int): ParseRun {
        var run = ParseRun()
        while (true) {
            val batch = rawDao.byState(ParseState.BARU.name, limit)
            if (batch.isEmpty()) break

            val settledBefore = run.settled
            for (entity in batch) {
                run = attemptParse(entity.toDomain(), run)
            }

            // Every raw in the batch threw, so the same rows would come back
            // forever. Stop and let the failure count report it.
            if (run.settled == settledBefore) break
            if (batch.size < limit) break
        }
        return run.copy(expired = expireStaleCandidates())
    }

    /**
     * One raw, with its failure recorded rather than discarded. Each raw is
     * independent: one that throws is left BARU and the sweep continues, because
     * a single malformed row must not stop the rest of the queue reaching the
     * ledger.
     */
    private suspend fun attemptParse(raw: RawNotification, run: ParseRun): ParseRun = try {
        parseOne(raw, run)
    } catch (cancellation: CancellationException) {
        // Never swallowed: `runCatching` used to catch this too, so a cancelled
        // sweep kept grinding through the whole queue instead of unwinding.
        throw cancellation
    } catch (failure: Throwable) {
        run.copy(
            failed = run.failed + 1,
            lastError = "${raw.packageName}: ${failure::class.simpleName}: ${failure.message}",
        )
    }

    /**
     * Re-runs the parsers over notifications nothing recognised last time, then
     * sweeps the new ones.
     *
     * This is the repair path §3.4 keeps the provenance triple for. Parsers are
     * wrong, and they are wrong *later* too — a card purchase reading `Financial
     * Diary: Pengeluaran sebesar IDR 10,000.00 di kategori Belanja.` was dropped
     * to UNRECOGNIZED by the first version of `BcaParser`, and without this it
     * would stay dropped forever even after the fix shipped: nothing re-reads a
     * raw once it has been marked.
     *
     * Safe to run unconditionally. A parser that still does not recognise a raw
     * simply marks it UNRECOGNIZED again, and [parseOne] refuses to write a
     * second row for a raw that already produced one.
     *
     * App start only, not per notification: it is bounded work that only ever
     * changes outcome when a new build with different parsers has been
     * installed, which is exactly when the app starts.
     */
    suspend fun sweepIncludingUnrecognized(limit: Int = 500): ParseRun = gate.withLock {
        var run = ParseRun()
        for (entity in rawDao.byState(ParseState.UNRECOGNIZED.name, limit)) {
            run = attemptParse(entity.toDomain(), run)
        }
        val fresh = drainPending(limit)
        val repaired = redetectDuplicates()
        ParseRun(
            parsed = run.parsed + fresh.parsed,
            ignored = run.ignored + fresh.ignored,
            unrecognized = run.unrecognized + fresh.unrecognized,
            merged = run.merged + fresh.merged,
            autoDeduped = run.autoDeduped + fresh.autoDeduped + repaired.autoDeduped,
            flaggedForReview = run.flaggedForReview + fresh.flaggedForReview +
                repaired.flaggedForReview,
            expired = fresh.expired,
            failed = run.failed + fresh.failed,
            lastError = fresh.lastError ?: run.lastError,
        ).also { _lastRun.value = it }
    }

    /**
     * Re-runs the duplicate rule over rows that were already written.
     *
     * The parse path only ever checks a row at the moment it is created, so a
     * fix to [Deduplicator] reaches new notifications and nothing else. That has
     * now bitten twice — first when a parser fix could not repair rows it had
     * already dropped, and again when the rule itself skipped every transfer
     * candidate and left one incoming transfer counted twice. Both times the
     * ledger stayed visibly wrong with no way to correct it short of wiping the
     * database.
     *
     * Cheap and idempotent: rows already MATCHED, DUPLICATE or MUNGKIN_DUPLIKAT
     * are not returned by the query, and a row with no twin is left untouched.
     */
    private suspend fun redetectDuplicates(): ParseRun {
        var run = ParseRun()
        for (row in ledger.unresolved()) {
            // Re-read rather than trusting the snapshot: an earlier iteration may
            // have just deleted this row as somebody else's duplicate.
            val current = ledger.transaksi(row.id) ?: continue
            if (current.deletedAt != null) continue

            val neighbours = ledger.liveBetween(
                from = current.waktu - Deduplicator.WINDOW_MILLIS,
                until = current.waktu + Deduplicator.WINDOW_MILLIS,
            )
            val twin = Deduplicator.findEarlierTwin(current, neighbours) ?: continue

            val now = time.nowMillis()
            val groupId = twin.groupId ?: UUID.randomUUID().toString()
            if (twin.groupId == null) ledger.tautkanKeGrup(twin.id, groupId)

            run = when (Deduplicator.verdictFor(current, twin)) {
                Deduplicator.Verdict.AUTO_MERGE -> {
                    ledger.terapkanKeputusan(Deduplicator.confirm(current, groupId, now), now)
                    run.copy(autoDeduped = run.autoDeduped + 1)
                }

                Deduplicator.Verdict.ASK -> {
                    ledger.terapkanKeputusan(Deduplicator.flag(current, twin, groupId, now), now)
                    run.copy(flaggedForReview = run.flaggedForReview + 1)
                }
            }
        }
        return run
    }

    private suspend fun parseOne(raw: RawNotification, run: ParseRun): ParseRun {
        // Re-parsing a raw that already produced a row would mint a second copy
        // of the same transaction. Cheap guard, and the failure it prevents is
        // silent double-counting rather than a crash.
        if (ledger.sudahAdaUntukRaw(raw.id)) {
            rawDao.markState(raw.id, ParseState.PARSED.name, raw.parserId)
            return run
        }

        val attempt = registry.parse(raw)
        val parser = attempt.parser

        return when (val outcome = attempt.outcome) {
            is ParseOutcome.Parsed -> {
                requireNotNull(parser) { "a Parsed outcome must name its parser" }
                val written = ledger.catatOtomatis(
                    parsed = outcome.tx,
                    parserId = parser.id,
                    parserVersion = parser.version,
                    rawNotificationId = raw.id,
                )
                rawDao.markState(raw.id, ParseState.PARSED.name, parser.id)
                resolve(written, run.copy(parsed = run.parsed + 1))
            }

            ParseOutcome.Ignored -> {
                rawDao.markState(raw.id, ParseState.IGNORED.name, parser?.id)
                run.copy(ignored = run.ignored + 1)
            }

            ParseOutcome.NotMine -> {
                // Nobody claimed the wording. Whether that is a gap or just
                // marketing is the classifier's call — and only the classifier's,
                // because it never gets to gate storage (§3.3). A BUKAN verdict
                // files it away; anything else stays visible as work to do.
                val noise = TransactionSignal.classify(raw.title, raw.text, raw.bigText) ==
                    CaptureSignal.BUKAN
                if (noise) {
                    rawDao.markState(raw.id, ParseState.IGNORED.name, null)
                    run.copy(ignored = run.ignored + 1)
                } else {
                    rawDao.markState(raw.id, ParseState.UNRECOGNIZED.name, null)
                    run.copy(unrecognized = run.unrecognized + 1)
                }
            }
        }
    }

    /** What the duplicate check left behind, and what it did. */
    private data class Deduped(val run: ParseRun, val surviving: Transaction?)

    /**
     * Duplicate check first, then transfer matching — §3.3's order.
     *
     * It matters: a row that is really the second copy of an ATM deposit should
     * be collapsed before the matcher is ever offered it, otherwise the matcher
     * could pair the copy with something and leave the original stranded.
     */
    private suspend fun resolve(row: Transaction, run: ParseRun): ParseRun {
        val deduped = applyDuplicateCheck(row, run)
        // A row that just became a duplicate is out of the ledger — there is
        // nothing left to match against anything.
        val surviving = deduped.surviving ?: return deduped.run
        return applyTransferMatch(surviving, deduped.run)
    }

    private suspend fun applyDuplicateCheck(row: Transaction, run: ParseRun): Deduped {
        val neighbours = ledger.liveBetween(
            from = row.waktu - Deduplicator.WINDOW_MILLIS,
            until = row.waktu + Deduplicator.WINDOW_MILLIS,
        )
        val twin = Deduplicator.findEarlierTwin(row, neighbours)
            ?: return Deduped(run, row)

        val now = time.nowMillis()
        val groupId = twin.groupId ?: UUID.randomUUID().toString()
        // Both halves carry the link, so the pair is reconstructible from either
        // side — a question that can only name one of the two rows is useless.
        if (twin.groupId == null) ledger.tautkanKeGrup(twin.id, groupId)

        return when (Deduplicator.verdictFor(row, twin)) {
            Deduplicator.Verdict.AUTO_MERGE -> {
                ledger.terapkanKeputusan(Deduplicator.confirm(row, groupId, now), now)
                Deduped(run.copy(autoDeduped = run.autoDeduped + 1), surviving = null)
            }

            Deduplicator.Verdict.ASK -> {
                val flagged = Deduplicator.flag(row, twin, groupId, now)
                ledger.terapkanKeputusan(flagged, now)
                // Still counted in full, so it is still a legitimate transfer half.
                Deduped(run.copy(flaggedForReview = run.flaggedForReview + 1), flagged)
            }
        }
    }

    private suspend fun applyTransferMatch(row: Transaction, run: ParseRun): ParseRun {
        if (!TransferMatcher.isOpenCandidate(row)) return run

        val counterpart = TransferMatcher.findCounterpart(row, ledger.openCandidates())
            ?: return run

        val merge = TransferMatcher.merge(
            a = row,
            b = counterpart,
            groupId = UUID.randomUUID().toString(),
            now = time.nowMillis(),
        ) ?: return run

        ledger.terapkanPencocokan(merge)
        return run.copy(merged = run.merged + 1)
    }

    /**
     * Closes candidates whose window has passed. Lazy rather than a scheduled
     * job (§3.5 suggests one at +120 s): a candidate that has not been expired
     * yet is already in the ledger as an ordinary MASUK or KELUAR, so nothing is
     * missing or wrong in the meantime — it is only un-merged, and the next
     * notification or app start settles it. That buys correctness without a
     * WorkManager dependency M3 otherwise has no use for.
     */
    private suspend fun expireStaleCandidates(): Int {
        val now = time.nowMillis()
        var expired = 0
        for (candidate in ledger.openCandidates()) {
            if (!TransferMatcher.isExpired(candidate, now)) continue
            ledger.terapkanKeputusan(TransferMatcher.expire(candidate, now), now)
            expired++
        }
        return expired
    }
}
