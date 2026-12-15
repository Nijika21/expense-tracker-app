package com.nijika21.yourmoney.data.repository

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.nijika21.yourmoney.data.db.dao.CaptureGapDao
import com.nijika21.yourmoney.data.db.entity.CaptureGapEntity
import com.nijika21.yourmoney.data.db.entity.CaptureGapReason
import com.nijika21.yourmoney.domain.time.TimeProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private val Context.captureHealthDataStore by preferencesDataStore(name = "capture_health")

/** Tracks live listener binding state, heartbeat gaps, and dismissed newly-installed app prompts. */
@Singleton
class CaptureHealthRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val captureGapDao: CaptureGapDao,
    private val allowlistCache: AllowlistCache,
    private val time: TimeProvider,
) {
    private val gate = Mutex()
    private val _isListenerConnected = MutableStateFlow(false)
    val isListenerConnected: StateFlow<Boolean> = _isListenerConnected.asStateFlow()

    val latestActiveGap: Flow<CaptureGapEntity?> = captureGapDao.observeLatestActive()
    val recentGaps: Flow<List<CaptureGapEntity>> = captureGapDao.observeRecent(10)

    val dismissedDetectedWalletIds: Flow<Set<String>> = context.captureHealthDataStore.data.map { prefs ->
        prefs[KEY_DISMISSED_DETECTED] ?: emptySet()
    }

    suspend fun recordHeartbeat() = gate.withLock {
        val now = time.nowMillis()
        context.captureHealthDataStore.edit { it[KEY_LAST_ALIVE_AT] = now }
    }

    suspend fun onListenerConnected() = gate.withLock {
        _isListenerConnected.value = true
        val now = time.nowMillis()
        captureGapDao.closeOpenByReason(CaptureGapReason.LISTENER_DISCONNECTED.name, now)
        captureGapDao.closeOpenByReason(CaptureGapReason.ACCESS_REVOKED.name, now)
        checkAndRecordStaleGapLocked(now, refreshHeartbeat = true)
    }

    suspend fun onListenerDisconnected(permissionStillGranted: Boolean) = gate.withLock {
        _isListenerConnected.value = false
        if (!allowlistCache.hasAnyActiveLinkedWallet()) return@withLock
        val now = time.nowMillis()
        val reason = if (permissionStillGranted) {
            CaptureGapReason.LISTENER_DISCONNECTED
        } else {
            CaptureGapReason.ACCESS_REVOKED
        }
        val latest = captureGapDao.latestOpen()
        if (latest == null || latest.reason != reason.name) {
            captureGapDao.insert(
                CaptureGapEntity(
                    id = UUID.randomUUID().toString(),
                    startedAt = now,
                    endedAt = null,
                    reason = reason.name,
                    dismissed = false,
                ),
            )
        }
    }

    suspend fun checkAndRecordStaleGap(
        now: Long = time.nowMillis(),
        refreshHeartbeat: Boolean = false,
    ): Boolean = gate.withLock {
        checkAndRecordStaleGapLocked(now, refreshHeartbeat)
    }

    private suspend fun checkAndRecordStaleGapLocked(now: Long, refreshHeartbeat: Boolean): Boolean {
        val prefs = context.captureHealthDataStore.data.first()
        val lastAlive = prefs[KEY_LAST_ALIVE_AT] ?: 0L
        val recorded = if (
            lastAlive > 0L &&
            (now - lastAlive) > STALE_GAP_THRESHOLD_MILLIS &&
            allowlistCache.hasAnyActiveLinkedWallet()
        ) {
            captureGapDao.insert(
                CaptureGapEntity(
                    id = UUID.randomUUID().toString(),
                    startedAt = lastAlive,
                    endedAt = now,
                    reason = CaptureGapReason.HEARTBEAT_STALE.name,
                    dismissed = false,
                ),
            )
            true
        } else {
            false
        }
        if (refreshHeartbeat || recorded) {
            context.captureHealthDataStore.edit { it[KEY_LAST_ALIVE_AT] = now }
        }
        return recorded
    }

    suspend fun dismissGap(id: String) = captureGapDao.dismiss(id)

    suspend fun dismissAllGaps() = captureGapDao.dismissAll()

    suspend fun dismissDetectedWallet(walletId: String) {
        context.captureHealthDataStore.edit { prefs ->
            val current = prefs[KEY_DISMISSED_DETECTED] ?: emptySet()
            prefs[KEY_DISMISSED_DETECTED] = current + walletId
        }
    }

    companion object {
        const val HEARTBEAT_INTERVAL_MILLIS = 15 * 60_000L
        const val STALE_GAP_THRESHOLD_MILLIS = 3 * 3_600_000L
        private val KEY_LAST_ALIVE_AT = longPreferencesKey("last_alive_at")
        private val KEY_DISMISSED_DETECTED = stringSetPreferencesKey("dismissed_detected_wallets")
    }
}
