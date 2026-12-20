package com.nijika21.yourmoney.data.security

import android.content.Context
import android.os.SystemClock
import com.nijika21.yourmoney.data.db.YourMoneyDatabase
import com.nijika21.yourmoney.data.db.dao.TransactionDao
import com.nijika21.yourmoney.data.repository.ReminderSettingsRepository
import com.nijika21.yourmoney.platform.alarm.ReminderScheduler
import com.nijika21.yourmoney.platform.backup.AutoBackupScheduler
import com.nijika21.yourmoney.platform.recurring.RecurringReminderScheduler
import com.nijika21.yourmoney.platform.widget.WidgetRefreshTrigger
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
    private val reminderSettings: ReminderSettingsRepository,
    private val reminderScheduler: ReminderScheduler,
    private val autoBackupStore: AutoBackupStore,
    private val autoBackupScheduler: AutoBackupScheduler,
    private val recurringReminderScheduler: RecurringReminderScheduler,
    private val widgetRefreshTrigger: WidgetRefreshTrigger,
) {
    private val _gateState = MutableStateFlow<AppGateState>(AppGateState.Loading)
    val gateState: StateFlow<AppGateState> = _gateState.asStateFlow()

    @Volatile
    private var backgroundedAtElapsedMs: Long = 0L

    @Volatile
    private var suppressRequestedAtElapsedMs: Long = 0L

    @Volatile
    private var activeSuppressionAtElapsedMs: Long = 0L

    @Volatile
    private var pendingDeepLinkSubtitle: String? = null

    suspend fun initialize(hasReminderDeepLink: Boolean = false) {
        if (hasReminderDeepLink) {
            pendingDeepLinkSubtitle = "Buka kunci untuk melanjutkan ke pengingat tunai"
        }
        val rec = try {
            withContext(Dispatchers.IO) { securityStore.read() }
        } catch (_: SecurityStoreCorruptException) {
            // Fail closed: never bypass PIN or route to migration when security store is unreadable.
            _gateState.value = AppGateState.Locked(pendingDeepLinkSubtitle)
            return
        }
        if (!rec.setupCompleted) {
            val txCount = withContext(Dispatchers.IO) { runCatching { transactionDao.count() }.getOrDefault(0L) }
            _gateState.value = if (txCount > 0L) {
                AppGateState.QuickPinMigration
            } else {
                AppGateState.SetupWizard
            }
            return
        }
        if (!rec.hasPin) {
            pendingDeepLinkSubtitle = null
            _gateState.value = AppGateState.Unlocked
            return
        }
        if (_gateState.value !is AppGateState.Unlocked) {
            _gateState.value = AppGateState.Locked(pendingDeepLinkSubtitle)
        }
    }

    fun noteReminderDeepLink() {
        pendingDeepLinkSubtitle = "Buka kunci untuk melanjutkan ke pengingat tunai"
        val cur = _gateState.value
        if (cur is AppGateState.Locked) {
            _gateState.value = AppGateState.Locked(pendingDeepLinkSubtitle)
        }
    }

    /** Arms a one-shot lock suppression right before launching Settings, SAF, or Share sheet. */
    fun suppressNextLockOnce() {
        suppressRequestedAtElapsedMs = SystemClock.elapsedRealtime()
    }

    fun clearLockSuppression() {
        suppressRequestedAtElapsedMs = 0L
        activeSuppressionAtElapsedMs = 0L
    }

    fun onAppBackgrounded() {
        if (_gateState.value is AppGateState.Unlocked && securityStore.hasPinCached()) {
            val now = SystemClock.elapsedRealtime()
            backgroundedAtElapsedMs = now
            val requestedAt = suppressRequestedAtElapsedMs
            suppressRequestedAtElapsedMs = 0L
            // Only activate suppression if backgrounding actually followed the external launch.
            activeSuppressionAtElapsedMs = if (requestedAt > 0L && now - requestedAt <= SUPPRESS_HANDOFF_MS) {
                now
            } else {
                0L
            }
        }
    }

    fun onAppForegrounded() {
        suppressRequestedAtElapsedMs = 0L
        val current = _gateState.value
        if (current !is AppGateState.Unlocked) return
        val bgAt = backgroundedAtElapsedMs
        backgroundedAtElapsedMs = 0L
        val suppressedAt = activeSuppressionAtElapsedMs
        activeSuppressionAtElapsedMs = 0L
        if (bgAt <= 0L) return

        val now = SystemClock.elapsedRealtime()
        if (suppressedAt > 0L && now - suppressedAt <= MAX_SUPPRESS_WINDOW_MS) {
            return
        }

        if (!securityStore.hasPinCached()) return
        val timeoutMs = securityStore.autoLockSecondsCached() * 1000L
        if (now - bgAt >= timeoutMs) {
            _gateState.value = AppGateState.Locked(pendingDeepLinkSubtitle)
        }
    }

    fun markUnlocked() {
        pendingDeepLinkSubtitle = null
        backgroundedAtElapsedMs = 0L
        clearLockSuppression()
        _gateState.value = AppGateState.Unlocked
    }

    fun lockNow() {
        if (securityStore.hasPinCached()) {
            _gateState.value = AppGateState.Locked(pendingDeepLinkSubtitle)
        }
    }

    /** Full destructive wipe before process restart so SQLCipher reboots with a fresh key and DB. */
    suspend fun emergencyWipeAllData() = withContext(Dispatchers.IO) {
        runCatching { reminderScheduler.cancelAll() }
        runCatching { reminderSettings.resetToDefaults() }
        runCatching { recurringReminderScheduler.cancel() }
        runCatching { autoBackupScheduler.cancel() }
        runCatching { autoBackupStore.clearAll() }
        securityStore.wipeAll()
        runCatching { database.close() }
        runCatching { context.deleteDatabase(YourMoneyDatabase.NAME) }
        context.getSharedPreferences("yourmoney_db", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("yourmoney_recurring_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        runCatching {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (ks.containsAlias("yourmoney_db_key")) ks.deleteEntry("yourmoney_db_key")
        }
        runCatching { widgetRefreshTrigger.clearAndRedraw() }
        pendingDeepLinkSubtitle = null
        backgroundedAtElapsedMs = 0L
        clearLockSuppression()
    }

    private companion object {
        const val SUPPRESS_HANDOFF_MS = 2_500L
        const val MAX_SUPPRESS_WINDOW_MS = 120_000L
    }
}
