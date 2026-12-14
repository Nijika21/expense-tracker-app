package com.nijika21.yourmoney.data.repository

import androidx.room.withTransaction
import com.nijika21.yourmoney.data.db.YourMoneyDatabase
import com.nijika21.yourmoney.data.db.dao.RawNotificationDao
import com.nijika21.yourmoney.data.db.entity.toDomain
import com.nijika21.yourmoney.domain.capture.CaptureSignal
import com.nijika21.yourmoney.domain.capture.TransactionSignal
import com.nijika21.yourmoney.domain.matcher.TransferMatcher
import com.nijika21.yourmoney.domain.model.DupState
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

data class ParseRun(
    val parsed: Int = 0,
    val ignored: Int = 0,
    val unrecognized: Int = 0,
    val merged: Int = 0,
    val autoDeduped: Int = 0,
    val flaggedForReview: Int = 0,
    val expired: Int = 0,
    val failed: Int = 0,
    val lastError: String? = null,
) {
    val settled: Int get() = parsed + ignored + unrecognized
}

/** Runs `raw (BARU) -> ParserRegistry -> Deduplicator -> TransferMatcher -> transaction` serially. */
@Singleton
class ParsingRepository {
    private val rawDao: RawNotificationDao
    private val ledger: LedgerRepository
    private val registry: ParserRegistry
    private val time: TimeProvider
    private val db: YourMoneyDatabase?

    @Inject
    constructor(
        rawDao: RawNotificationDao,
        ledger: LedgerRepository,
        registry: ParserRegistry,
        time: TimeProvider,
        db: YourMoneyDatabase,
    ) {
        this.rawDao = rawDao
        this.ledger = ledger
        this.registry = registry
        this.time = time
        this.db = db
    }

    constructor(
        rawDao: RawNotificationDao,
        ledger: LedgerRepository,
        registry: ParserRegistry,
        time: TimeProvider,
    ) {
        this.rawDao = rawDao
        this.ledger = ledger
        this.registry = registry
        this.time = time
        this.db = null
    }

    private val gate = Mutex()
    private val _lastRun = MutableStateFlow(ParseRun())
    val lastRun: StateFlow<ParseRun> = _lastRun.asStateFlow()

    private suspend inline fun <T> inTransaction(crossinline block: suspend () -> T): T =
        if (db != null) db.withTransaction { block() } else block()

    fun observeDuplicateQuestions(): Flow<List<Transaction>> =
        ledger.observeDuplicateQuestions()

    /** Resolves a `MUNGKIN` duplicate: collapses it when [sameTransaction] is true, else clears flag. */
    suspend fun answerDuplicateQuestion(id: String, sameTransaction: Boolean) = gate.withLock {
        val row = ledger.transaksi(id) ?: return@withLock
        if (row.dupState != DupState.MUNGKIN) return@withLock
        val now = time.nowMillis()
        ledger.terapkanKeputusan(
            if (sameTransaction) Deduplicator.confirm(row, row.groupId, now)
            else Deduplicator.reject(row, now),
            now,
        )
    }

    /** Drains all `BARU` raws oldest-first, then expires stale transfer candidates. */
    suspend fun parsePending(limit: Int = 500): ParseRun = gate.withLock {
        drainPending(limit).also { _lastRun.value = it }
    }

    private suspend fun drainPending(limit: Int): ParseRun {
        var run = ParseRun()
        while (true) {
            val batch = rawDao.byState(ParseState.BARU.name, limit)
            if (batch.isEmpty()) break
            val settledBefore = run.settled
            for (entity in batch) {
                run = attemptParse(entity.toDomain(), run)
            }
            if (run.settled == settledBefore) break
            if (batch.size < limit) break
        }
        return run.copy(expired = expireStaleCandidates())
    }

    private suspend fun attemptParse(raw: RawNotification, run: ParseRun): ParseRun = try {
        parseOne(raw, run)
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (failure: Throwable) {
        run.copy(
            failed = run.failed + 1,
            lastError = "${raw.packageName}: ${failure::class.simpleName}: ${failure.message}",
        )
    }

    /** Re-parses `UNRECOGNIZED` raws, drains `BARU`, and runs an in-memory duplicate repair pass. */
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

    /** Scans unresolved rows in-memory with a 120s sliding window to avoid N+1 SQLite queries. */
    private suspend fun redetectDuplicates(): ParseRun {
        val rows = ledger.unresolved()
        if (rows.size < 2) return ParseRun()
        var run = ParseRun()
        val liveWindow = ArrayDeque<Transaction>()
        val groupById = HashMap<String, String>()
        for (row in rows) {
            val cutoff = row.waktu - Deduplicator.WINDOW_MILLIS
            while (liveWindow.isNotEmpty() && liveWindow.first().waktu < cutoff) {
                liveWindow.removeFirst()
            }
            val twin = Deduplicator.findEarlierTwin(row, liveWindow)
            if (twin == null) {
                liveWindow.addLast(row)
                continue
            }
            val effectiveTwin = groupById[twin.id]?.let { twin.copy(groupId = it) } ?: twin
            val deduped = linkAndDecideDuplicate(row, effectiveTwin, run)
            run = deduped.run
            deduped.groupId?.let { groupById[twin.id] = it }
            deduped.surviving?.let { liveWindow.addLast(it) }
        }
        return run
    }

    private suspend fun parseOne(raw: RawNotification, run: ParseRun): ParseRun {
        if (ledger.sudahAdaUntukRaw(raw.id)) {
            rawDao.markState(raw.id, ParseState.PARSED.name, raw.parserId)
            return run
        }

        val attempt = registry.parse(raw)
        val parser = attempt.parser

        return when (val outcome = attempt.outcome) {
            is ParseOutcome.Parsed -> {
                requireNotNull(parser) { "a Parsed outcome must name its parser" }
                val destId = outcome.tx.walletTujuanId
                val walletActive = ledger.isWalletActive(outcome.tx.walletId) &&
                    (destId == null || ledger.isWalletActive(destId))
                if (!walletActive) {
                    rawDao.markState(raw.id, ParseState.IGNORED.name, parser.id)
                    return run.copy(ignored = run.ignored + 1)
                }
                val written = inTransaction {
                    val tx = ledger.catatOtomatis(
                        parsed = outcome.tx,
                        parserId = parser.id,
                        parserVersion = parser.version,
                        rawNotificationId = raw.id,
                    )
                    rawDao.markState(raw.id, ParseState.PARSED.name, parser.id)
                    tx
                }
                resolve(written, run.copy(parsed = run.parsed + 1))
            }

            ParseOutcome.Ignored -> {
                rawDao.markState(raw.id, ParseState.IGNORED.name, parser?.id)
                run.copy(ignored = run.ignored + 1)
            }

            ParseOutcome.NotMine -> {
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

    private data class Deduped(val run: ParseRun, val surviving: Transaction?, val groupId: String? = null)

    /** Runs duplicate detection before transfer matching so duplicate copies are collapsed first. */
    private suspend fun resolve(row: Transaction, run: ParseRun): ParseRun {
        val deduped = applyDuplicateCheck(row, run)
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
        return linkAndDecideDuplicate(row, twin, run)
    }

    private suspend fun linkAndDecideDuplicate(
        row: Transaction,
        twin: Transaction,
        run: ParseRun,
    ): Deduped {
        val now = time.nowMillis()
        val groupId = twin.groupId ?: UUID.randomUUID().toString()
        if (twin.groupId == null) ledger.tautkanKeGrup(twin.id, groupId)

        return when (Deduplicator.verdictFor(row, twin)) {
            Deduplicator.Verdict.AUTO_MERGE -> {
                ledger.terapkanKeputusan(Deduplicator.confirm(row, groupId, now), now)
                Deduped(run.copy(autoDeduped = run.autoDeduped + 1), surviving = null, groupId = groupId)
            }

            Deduplicator.Verdict.ASK -> {
                val flagged = Deduplicator.flag(row, twin, groupId, now)
                ledger.terapkanKeputusan(flagged, now)
                Deduped(run.copy(flaggedForReview = run.flaggedForReview + 1), flagged, groupId = groupId)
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
