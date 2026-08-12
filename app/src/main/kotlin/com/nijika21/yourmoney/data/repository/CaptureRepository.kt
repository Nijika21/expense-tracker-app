package com.nijika21.yourmoney.data.repository

import com.nijika21.yourmoney.data.db.dao.DiscoveredSourceDao
import com.nijika21.yourmoney.data.db.dao.RawNotificationDao
import com.nijika21.yourmoney.data.db.entity.RawNotificationEntity
import com.nijika21.yourmoney.data.db.entity.toDomain
import com.nijika21.yourmoney.domain.capture.ContentHasher
import com.nijika21.yourmoney.domain.capture.DiscoveredSource
import com.nijika21.yourmoney.domain.capture.SourceRegistry
import com.nijika21.yourmoney.domain.model.ParseState
import com.nijika21.yourmoney.domain.model.RawNotification
import com.nijika21.yourmoney.domain.time.TimeProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** What happened to one captured notification. Surfaced in diagnostics. */
enum class CaptureResult {
    /** Whitelisted package; content stored. */
    STORED,

    /** Whitelisted, but same sbn key + content hash already present (§3.6). */
    DUPLICATE,

    /** Not whitelisted; package name counted, content discarded unread. */
    DISCOVERED_ONLY,
}

/**
 * The write half of the ingestion pipeline (TDD §3.3).
 *
 * Raws are persisted **before** any parsing is attempted. Parsers will be
 * wrong, and banks change wording after app updates; with raws kept, fixing a
 * parser is a version bump plus a re-run over history. Without them, every
 * parser bug is permanent data loss.
 */
@Singleton
class CaptureRepository @Inject constructor(
    private val rawDao: RawNotificationDao,
    private val discoveredDao: DiscoveredSourceDao,
    private val time: TimeProvider,
) {

    private val gate = Mutex()

    /**
     * One capture at a time.
     *
     * The `sbnKey` + content-hash check below is a read followed by a write, and
     * the two callers — the live `onNotificationPosted` and the shade backfill on
     * connect — launch into the same multi-threaded application scope and can be
     * looking at the same notification at once. Both would see "not stored yet"
     * and both would insert. `@Insert(onConflict = IGNORE)` cannot save it: the
     * primary key is a fresh UUID every time, so there is no conflict to ignore.
     *
     * The result is two raw rows for one notification, which become two ledger
     * rows with *different* raw ids — so `Deduplicator` does look at them, but
     * only auto-merges within 20 s; past that the app asks the user about a
     * duplicate it created itself.
     */
    suspend fun capture(
        packageName: String,
        sbnKey: String,
        title: String?,
        text: String?,
        bigText: String?,
        postTime: Long,
    ): CaptureResult = gate.withLock {
        // The privacy boundary, checked first and before anything is written.
        // Only whitelisted packages ever have their content persisted, even
        // though the listener permission exposes the entire stream.
        if (!SourceRegistry.isCaptured(packageName)) {
            discoveredDao.record(packageName, time.nowMillis())
            return@withLock CaptureResult.DISCOVERED_ONLY
        }

        val contentHash = ContentHasher.hash(packageName, title, text, bigText)
        if (rawDao.existsBySbnKeyAndHash(sbnKey, contentHash)) {
            return@withLock CaptureResult.DUPLICATE
        }

        rawDao.insert(
            RawNotificationEntity(
                id = UUID.randomUUID().toString(),
                packageName = packageName,
                sbnKey = sbnKey,
                title = title,
                text = text,
                bigText = bigText,
                postTime = postTime,
                contentHash = contentHash,
                // BARU, not UNRECOGNIZED: no parser has looked at it yet.
                // The registry lands in M3 and will move these along.
                parseState = ParseState.BARU.name,
                parserId = null,
                receivedAt = time.nowMillis(),
            ),
        )
        CaptureResult.STORED
    }

    fun observeRecent(limit: Int = 200): Flow<List<RawNotification>> =
        rawDao.observeRecent(limit).map { rows -> rows.map { it.toDomain() } }

    /** Raws nothing has recognised yet — a wording gap, not classified noise. */
    fun observeUnrecognized(limit: Int = 50): Flow<List<RawNotification>> =
        rawDao.observeByState(ParseState.UNRECOGNIZED.name, limit)
            .map { rows -> rows.map { it.toDomain() } }

    fun observeCapturedCount(): Flow<Long> = rawDao.observeCount()

    /**
     * How many notifications each wallet has that no parser could read, within
     * [HARI_BELUM_TERBACA] days. Wallets with none are absent from the map.
     *
     * This is the signal behind Dompet's amber status dot. `UNRECOGNIZED` means
     * *"no parser claimed this wording"* — which is what a platform quietly
     * rewording its notifications looks like from in here, and the one failure
     * that would otherwise be silent: the ledger simply stops gaining rows.
     */
    fun observeBelumTerbacaPerWallet(): Flow<Map<String, Int>> {
        val since = time.nowMillis() - TimeUnit.DAYS.toMillis(HARI_BELUM_TERBACA)
        return rawDao.observeCountByPackage(ParseState.UNRECOGNIZED.name, since)
            .map { rows ->
                rows.groupingBy { SourceRegistry.walletFor(it.packageName) ?: "" }
                    .fold(0) { total, row -> total + row.jumlah }
                    .filterKeys { it.isNotEmpty() }
            }
    }

    fun observeDiscoveredSources(): Flow<List<DiscoveredSource>> =
        discoveredDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    suspend fun clearDiscoveredSources() = discoveredDao.clear()

    private companion object {
        /**
         * How far back an unread notification still counts as a live problem.
         * Long enough that a wallet used a few times a month keeps its warning,
         * short enough that one stray unparsed advert does not brand a wallet
         * broken forever.
         */
        const val HARI_BELUM_TERBACA = 30L
    }
}
