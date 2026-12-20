package com.nijika21.yourmoney.data.repository

import androidx.room.withTransaction
import com.nijika21.yourmoney.data.db.YourMoneyDatabase
import com.nijika21.yourmoney.data.db.dao.CustomParserRuleDao
import com.nijika21.yourmoney.data.db.dao.RawNotificationDao
import com.nijika21.yourmoney.data.db.entity.CustomParserRuleEntity
import com.nijika21.yourmoney.data.db.entity.toDomain
import com.nijika21.yourmoney.domain.capture.CaptureSignal
import com.nijika21.yourmoney.domain.capture.TransactionSignal
import com.nijika21.yourmoney.domain.matcher.TransferMatcher
import com.nijika21.yourmoney.domain.model.DupState
import com.nijika21.yourmoney.domain.model.Jenis
import com.nijika21.yourmoney.domain.model.ParseState
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.domain.model.Transaction
import com.nijika21.yourmoney.domain.model.Wallet
import com.nijika21.yourmoney.domain.parser.CustomRuleAction
import com.nijika21.yourmoney.domain.parser.Deduplicator
import com.nijika21.yourmoney.domain.parser.NotificationTemplateEngine
import com.nijika21.yourmoney.domain.parser.ParseOutcome
import com.nijika21.yourmoney.domain.parser.ParsedTransaction
import com.nijika21.yourmoney.domain.parser.ParserRegistry
import com.nijika21.yourmoney.domain.parser.body
import com.nijika21.yourmoney.domain.time.TimeProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale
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
    private val customRuleDao: CustomParserRuleDao?
    private val categoryRepository: CategoryRepository?
    private val time: TimeProvider
    private val db: YourMoneyDatabase?

    @Inject
    constructor(
        rawDao: RawNotificationDao,
        ledger: LedgerRepository,
        registry: ParserRegistry,
        customRuleDao: CustomParserRuleDao,
        categoryRepository: CategoryRepository,
        time: TimeProvider,
        db: YourMoneyDatabase,
    ) {
        this.rawDao = rawDao
        this.ledger = ledger
        this.registry = registry
        this.customRuleDao = customRuleDao
        this.categoryRepository = categoryRepository
        this.time = time
        this.db = db
    }

    constructor(
        rawDao: RawNotificationDao,
        ledger: LedgerRepository,
        registry: ParserRegistry,
        time: TimeProvider,
        customRuleDao: CustomParserRuleDao? = null,
        categoryRepository: CategoryRepository? = null,
    ) {
        this.rawDao = rawDao
        this.ledger = ledger
        this.registry = registry
        this.customRuleDao = customRuleDao
        this.categoryRepository = categoryRepository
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

    /** Confirms an unrecognized notification, optionally teaching a reusable template rule and re-parsing queued raws. */
    suspend fun confirmReviewNotification(
        raw: RawNotification,
        walletId: String,
        jenis: Jenis,
        nominal: Long,
        keterangan: String,
        rememberPattern: Boolean,
        customTemplate: String? = null,
        walletTujuanId: String? = null,
        biayaAdmin: Long = 0L,
    ): Boolean = gate.withLock {
        if (nominal <= 0L || keterangan.isBlank()) return@withLock false
        val effectiveTujuan = if (jenis == Jenis.PINDAH_DOMPET) {
            require(!walletTujuanId.isNullOrBlank() && walletTujuanId != walletId) {
                "Pilih dompet tujuan yang berbeda."
            }
            walletTujuanId
        } else {
            null
        }
        if (ledger.sudahAdaUntukRaw(raw.id)) {
            rawDao.markState(raw.id, ParseState.PARSED.name, "user-review")
            return@withLock true
        }
        val trimmedKeterangan = keterangan.trim()
        val autoCategoryId = if (jenis == Jenis.KELUAR) {
            categoryRepository?.resolveCategory(Jenis.KELUAR, trimmedKeterangan, null)
        } else {
            null
        }
        val written = inTransaction {
            val tx = ledger.catatOtomatis(
                parsed = ParsedTransaction(
                    jenis = jenis,
                    nominal = nominal,
                    biayaAdmin = biayaAdmin.coerceAtLeast(0L),
                    waktu = raw.postTime,
                    walletId = walletId,
                    walletTujuanId = effectiveTujuan,
                    keterangan = trimmedKeterangan,
                    transferCandidate = false,
                ),
                parserId = "user-review",
                parserVersion = 1,
                rawNotificationId = raw.id,
                categoryId = autoCategoryId,
            )
            rawDao.markState(raw.id, ParseState.PARSED.name, "user-review")
            if (rememberPattern && jenis != Jenis.PINDAH_DOMPET && customRuleDao != null) {
                val body = raw.body().orEmpty()
                val tpl = customTemplate?.takeIf { NotificationTemplateEngine.validate(it) == null }
                    ?: NotificationTemplateEngine.synthesizeFromSample(body, keterangan)
                if (tpl != null) {
                    customRuleDao.upsert(
                        CustomParserRuleEntity(
                            id = UUID.randomUUID().toString(),
                            walletId = walletId,
                            packageName = raw.packageName,
                            titleContains = null,
                            templatePattern = tpl,
                            action = if (jenis == Jenis.MASUK) CustomRuleAction.MASUK.name else CustomRuleAction.KELUAR.name,
                            createdAt = time.nowMillis(),
                        ),
                    )
                }
            }
            tx
        }
        resolve(written, ParseRun(parsed = 1))
        if (rememberPattern && jenis != Jenis.PINDAH_DOMPET && customRuleDao != null) {
            for (entity in rawDao.byState(ParseState.UNRECOGNIZED.name, 200)) {
                attemptParse(entity.toDomain(), ParseRun())
            }
        }
        true
    }

    /** Marks an unrecognized notification as ignored, optionally saving an ignore rule for similar promos. */
    suspend fun ignoreReviewNotification(raw: RawNotification, rememberIgnore: Boolean = false) = gate.withLock {
        rawDao.markState(raw.id, ParseState.IGNORED.name, "user-ignore")
        if (rememberIgnore && customRuleDao != null) {
            val tpl = NotificationTemplateEngine.synthesizeIgnorePattern(raw.body().orEmpty())
            if (tpl != null) {
                customRuleDao.upsert(
                    CustomParserRuleEntity(
                        id = UUID.randomUUID().toString(),
                        walletId = "",
                        packageName = raw.packageName,
                        titleContains = null,
                        templatePattern = tpl,
                        action = CustomRuleAction.IGNORE.name,
                        createdAt = time.nowMillis(),
                    ),
                )
            }
        }
    }

    private suspend fun parseOne(raw: RawNotification, run: ParseRun): ParseRun {
        if (ledger.sudahAdaUntukRaw(raw.id)) {
            rawDao.markState(raw.id, ParseState.PARSED.name, raw.parserId)
            return run
        }

        // Tier 1: Built-in verified parsers
        val attempt = registry.parse(raw)
        var parserId = attempt.parser?.id
        var parserVersion = attempt.parser?.version ?: 1
        var outcome = attempt.outcome

        // Tier 2: User-taught safe template rules
        if (outcome is ParseOutcome.NotMine && customRuleDao != null) {
            val rules = customRuleDao.forPackage(raw.packageName).map { it.toDomain() }
            if (rules.isNotEmpty()) {
                val customOutcome = NotificationTemplateEngine.match(raw, rules)
                if (customOutcome !is ParseOutcome.NotMine) {
                    outcome = customOutcome
                    parserId = "custom-template"
                    parserVersion = 1
                }
            }
        }

        return when (val resolved = outcome) {
            is ParseOutcome.Parsed -> {
                val effectiveParserId = parserId ?: "builtin"
                val txToPersist = if (resolved.tx.pocketMoveFrom != null || resolved.tx.pocketMoveTo != null) {
                    val subWallets = ledger.activeSubWalletsOf(resolved.tx.walletId)
                    val srcId = resolvePocketWalletId(resolved.tx.pocketMoveFrom, resolved.tx.walletId, subWallets)
                    val dstId = resolvePocketWalletId(resolved.tx.pocketMoveTo, resolved.tx.walletId, subWallets)
                    if (srcId != null && dstId != null && srcId != dstId &&
                        ledger.isWalletActive(srcId) && ledger.isWalletActive(dstId)
                    ) {
                        resolved.tx.copy(
                            jenis = Jenis.PINDAH_DOMPET,
                            walletId = srcId,
                            walletTujuanId = dstId,
                            transferCandidate = false,
                        )
                    } else {
                        rawDao.markState(raw.id, ParseState.IGNORED.name, effectiveParserId)
                        return run.copy(ignored = run.ignored + 1)
                    }
                } else {
                    resolved.tx
                }
                val destId = txToPersist.walletTujuanId
                val walletActive = ledger.isWalletActive(txToPersist.walletId) &&
                    (destId == null || ledger.isWalletActive(destId))
                if (!walletActive) {
                    rawDao.markState(raw.id, ParseState.IGNORED.name, effectiveParserId)
                    return run.copy(ignored = run.ignored + 1)
                }
                val autoCategoryId = if (txToPersist.jenis == Jenis.KELUAR) {
                    categoryRepository?.resolveCategory(Jenis.KELUAR, txToPersist.keterangan, null)
                } else {
                    null
                }
                val written = inTransaction {
                    val tx = ledger.catatOtomatis(
                        parsed = txToPersist,
                        parserId = effectiveParserId,
                        parserVersion = parserVersion,
                        rawNotificationId = raw.id,
                        categoryId = autoCategoryId,
                    )
                    rawDao.markState(raw.id, ParseState.PARSED.name, effectiveParserId)
                    tx
                }
                resolve(written, run.copy(parsed = run.parsed + 1))
            }

            ParseOutcome.Ignored -> {
                rawDao.markState(raw.id, ParseState.IGNORED.name, parserId)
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

    /** Runs duplicate detection before transfer matching, then attempts unambiguous talangan auto-offset. */
    private suspend fun resolve(row: Transaction, run: ParseRun): ParseRun {
        val deduped = applyDuplicateCheck(row, run)
        val surviving = deduped.surviving ?: return deduped.run
        val afterTransfer = applyTransferMatch(surviving, deduped.run)
        if (afterTransfer.merged == deduped.run.merged &&
            surviving.jenis == Jenis.MASUK &&
            surviving.dupState != DupState.MUNGKIN
        ) {
            ledger.tryAutoOffsetTalangan(surviving)
        }
        return afterTransfer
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

    private fun resolvePocketWalletId(
        pocketName: String?,
        parentWalletId: String,
        subWallets: List<Wallet>,
    ): String? {
        val trimmed = pocketName?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val normalized = normalizePocketName(trimmed)
        if (normalized in MAIN_POCKET_ALIASES) return parentWalletId
        return subWallets.firstOrNull { it.nama.trim().equals(trimmed, ignoreCase = true) }?.id
            ?: subWallets.firstOrNull { normalizePocketName(it.nama) == normalized }?.id
    }

    private fun normalizePocketName(raw: String): String {
        var normalized = raw.trim().lowercase(Locale.ROOT).replace(WHITESPACE_REGEX, " ")
        var changed: Boolean
        do {
            changed = false
            for (prefix in LEADING_POCKET_WRAPPERS) {
                if (normalized.startsWith(prefix)) {
                    normalized = normalized.removePrefix(prefix).trimStart()
                    changed = true
                }
            }
            for (suffix in TRAILING_POCKET_WRAPPERS) {
                if (normalized.endsWith(suffix)) {
                    normalized = normalized.removeSuffix(suffix).trimEnd()
                    changed = true
                }
            }
        } while (changed)
        return normalized.replace(WHITESPACE_REGEX, " ").trim()
    }

    private companion object {
        val WHITESPACE_REGEX = Regex("""\s+""")
        val LEADING_POCKET_WRAPPERS = listOf("kantong ", "pocket ", "your ")
        val TRAILING_POCKET_WRAPPERS = listOf(" pocket")
        val MAIN_POCKET_ALIASES = setOf(
            "main",
            "main pocket",
            "utama",
            "kantong utama",
            "bluaccount",
            "blu account",
            "saldo aktif",
            "active balance",
        )
    }
}
