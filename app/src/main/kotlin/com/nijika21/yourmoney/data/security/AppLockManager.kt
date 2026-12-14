package com.nijika21.yourmoney.data.security

import android.content.Context
import android.os.SystemClock
import com.nijika21.yourmoney.data.db.YourMoneyDatabase
import com.nijika21.yourmoney.data.db.dao.TransactionDao
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.security.KeyStore
import javax.inject.Inject
import javax.inject.Singleton

sealed interface AppGateState {
    data object Loading : AppGateState
    data object SetupWizard : AppGateState
    data object QuickPinMigration : AppGateState
    data class Locked(val deepLinkSubtitle: String? = null) : AppGateState
    data object Unlocked : AppGateState
}

/** Coordinates single-entry PIN gate, background auto-lock timeout, and emergency wipe. */
@Singleton
class AppLockManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val securityStore: SecurityStore,
    private val transactionDao: TransactionDao,
    private val database: YourMoneyDatabase,
) {
    private val _gateState = MutableStateFlow<AppGateState>(AppGateState.Loading)
    val gateState: StateFlow<AppGateState> = _gateState.asStateFlow()

    @Volatile
    private var backgroundedAtElapsedMs: Long = 0L

    @Volatile
    private var suppressNextLockAtElapsedMs: Long = 0L

    @Volatile
    private var pendingDeepLinkSubtitle: String? = null

    suspend fun initialize(hasReminderDeepLink: Boolean = false) {
        if (hasReminderDeepLink) {
            pendingDeepLinkSubtitle = "Setelah ini lanjut ke pengingat tunai"
        }
        val rec = withContext(Dispatchers.IO) { securityStore.read() }
        if (!rec.hasPin || !rec.setupCompleted) {
            val txCount = withContext(Dispatchers.IO) { runCatching { transactionDao.count() }.getOrDefault(0L) }
            _gateState.value = if (txCount > 0L) {
                AppGateState.QuickPinMigration
            } else {
                AppGateState.SetupWizard
            }
            return
        }
        if (_gateState.value !is AppGateState.Unlocked) {
            _gateState.value = AppGateState.Locked(pendingDeepLinkSubtitle)
        }
    }

    fun noteReminderDeepLink() {
        pendingDeepLinkSubtitle = "Setelah ini lanjut ke pengingat tunai"
        val cur = _gateState.value
        if (cur is AppGateState.Locked) {
            _gateState.value = AppGateState.Locked(pendingDeepLinkSubtitle)
        }
    }

    /** Suppresses one auto-lock cycle when launching Android Settings, SAF, or Share sheet (max 2 min). */
    fun suppressNextLockOnce() {
        suppressNextLockAtElapsedMs = SystemClock.elapsedRealtime()
    }

    fun onAppBackgrounded() {
        if (_gateState.value is AppGateState.Unlocked) {
            backgroundedAtElapsedMs = SystemClock.elapsedRealtime()
        }
    }

    fun onAppForegrounded() {
        val current = _gateState.value
        if (current !is AppGateState.Unlocked) return
        val bgAt = backgroundedAtElapsedMs
        backgroundedAtElapsedMs = 0L
        if (bgAt <= 0L) return

        val now = SystemClock.elapsedRealtime()
        val suppressedAt = suppressNextLockAtElapsedMs
        suppressNextLockAtElapsedMs = 0L
        if (suppressedAt > 0L && now - suppressedAt <= MAX_SUPPRESS_WINDOW_MS) {
            return
        }

        val rec = securityStore.read()
        if (!rec.hasPin) return
        val timeoutMs = rec.autoLockSeconds * 1000L
        if (now - bgAt >= timeoutMs) {
            _gateState.value = AppGateState.Locked(pendingDeepLinkSubtitle)
        }
    }

    fun markUnlocked() {
        pendingDeepLinkSubtitle = null
        backgroundedAtElapsedMs = 0L
        _gateState.value = AppGateState.Unlocked
    }

    fun lockNow() {
        if (securityStore.read().hasPin) {
            _gateState.value = AppGateState.Locked(pendingDeepLinkSubtitle)
        }
    }

    /** Emergency wipe when the user forgot both PIN and all 3 recovery answers. */
    suspend fun emergencyWipeAllData() = withContext(Dispatchers.IO) {
        runCatching { database.clearAllTables() }
        securityStore.wipeAll()
        context.getSharedPreferences("yourmoney_db", Context.MODE_PRIVATE).edit().clear().commit()
        runCatching {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (ks.containsAlias("yourmoney_db_key")) ks.deleteEntry("yourmoney_db_key")
        }
        pendingDeepLinkSubtitle = null
        backgroundedAtElapsedMs = 0L
        _gateState.value = AppGateState.SetupWizard
    }

    private companion object {
        const val MAX_SUPPRESS_WINDOW_MS = 120_000L
    }
}
