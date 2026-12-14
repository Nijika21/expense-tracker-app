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

enum class CaptureResult {
    STORED,
    DUPLICATE,
    DISCOVERED_ONLY,
}

/** Persists raw notifications from whitelisted packages before parsing. */
@Singleton
class CaptureRepository @Inject constructor(
    private val rawDao: RawNotificationDao,
    private val discoveredDao: DiscoveredSourceDao,
    private val time: TimeProvider,
) {
    private val gate = Mutex()

    /** Captures a notification serially; relies on the `(sbnKey, contentHash)` unique index for dedup. */
    suspend fun capture(
        packageName: String,
        sbnKey: String,
        title: String?,
        text: String?,
        bigText: String?,
        postTime: Long,
    ): CaptureResult = gate.withLock {
        if (!SourceRegistry.isCaptured(packageName)) {
            discoveredDao.record(packageName, time.nowMillis())
            return@withLock CaptureResult.DISCOVERED_ONLY
        }

        val contentHash = ContentHasher.hash(packageName, title, text, bigText)
        val rowId = rawDao.insert(
            RawNotificationEntity(
                id = UUID.randomUUID().toString(),
                packageName = packageName,
                sbnKey = sbnKey,
                title = title,
                text = text,
                bigText = bigText,
                postTime = postTime,
                contentHash = contentHash,
                parseState = ParseState.BARU.name,
                parserId = null,
                receivedAt = time.nowMillis(),
            ),
        )
        if (rowId == -1L) CaptureResult.DUPLICATE else CaptureResult.STORED
    }

    fun observeRecent(limit: Int = 200): Flow<List<RawNotification>> =
        rawDao.observeRecent(limit).map { rows -> rows.map { it.toDomain() } }

    fun observeUnrecognized(limit: Int = 50): Flow<List<RawNotification>> =
        rawDao.observeByState(ParseState.UNRECOGNIZED.name, limit)
            .map { rows -> rows.map { it.toDomain() } }

    fun observeCapturedCount(): Flow<Long> = rawDao.observeCount()

    /** Unread notification counts per wallet within the last 30 days. */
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
        const val HARI_BELUM_TERBACA = 30L
    }
}
