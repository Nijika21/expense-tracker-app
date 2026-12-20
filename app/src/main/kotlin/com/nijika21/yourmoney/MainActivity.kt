package com.nijika21.yourmoney

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.nijika21.yourmoney.data.security.AppLockManager
import com.nijika21.yourmoney.platform.notification.TxNotificationListenerService
import com.nijika21.yourmoney.platform.oem.BatteryOptimizationHelper
import com.nijika21.yourmoney.ui.nav.YourMoneyNavGraph
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Single-activity host enforcing FLAG_SECURE, PIN gate lifecycle, and system settings deep links. */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var appLockManager: AppLockManager
    @Inject lateinit var batteryOptimizationHelper: BatteryOptimizationHelper

    private val openReminderSignal = MutableStateFlow(0)
    private val openQuickCashSignal = MutableStateFlow(0)
    private val openRecurringSignal = MutableStateFlow(0)
    private val dismissBlindQuickCashSignal = MutableStateFlow(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val hasReminderDeepLink = handleReminderIntent(intent)
        handleQuickCashIntent(intent)
        handleRecurringIntent(intent)
        lifecycleScope.launch {
            appLockManager.initialize(hasReminderDeepLink = hasReminderDeepLink)
        }

        setContent {
            val reminderTick by openReminderSignal.collectAsStateWithLifecycle()
            val quickCashTick by openQuickCashSignal.collectAsStateWithLifecycle()
            val recurringTick by openRecurringSignal.collectAsStateWithLifecycle()
            val dismissBlindTick by dismissBlindQuickCashSignal.collectAsStateWithLifecycle()
            YourMoneyTheme {
                YourMoneyNavGraph(
                    onOpenListenerSettings = ::openListenerSettings,
                    onOpenExactAlarmSettings = ::openExactAlarmSettings,
                    onOpenUsageAccessSettings = ::openUsageAccessSettings,
                    onOpenNotificationSettings = ::openNotificationSettings,
                    onOpenBatterySettings = ::openBatterySettings,
                    onSuppressNextLock = appLockManager::suppressNextLockOnce,
                    onRestartApp = ::restartAppCleanly,
                    openReminderSignal = reminderTick,
                    onReminderSignalConsumed = { openReminderSignal.value = 0 },
                    openQuickCashSignal = quickCashTick,
                    onQuickCashSignalConsumed = { openQuickCashSignal.value = 0 },
                    openRecurringSignal = recurringTick,
                    onRecurringSignalConsumed = { openRecurringSignal.value = 0 },
                    dismissBlindQuickCashSignal = dismissBlindTick,
                    onDismissBlindQuickCashConsumed = { dismissBlindQuickCashSignal.value = 0 },
                    onExitBlindQuickEntry = { moveTaskToBack(true) },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        appLockManager.onAppForegrounded()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            appLockManager.onAppBackgrounded()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val openedReminder = handleReminderIntent(intent)
        val openedQuickCash = handleQuickCashIntent(intent)
        val openedRecurring = handleRecurringIntent(intent)
        if (openedReminder) {
            appLockManager.noteReminderDeepLink()
        }
        if (!openedReminder && !openedQuickCash && !openedRecurring) {
            dismissBlindQuickCashSignal.value = dismissBlindQuickCashSignal.value + 1
        }
    }

    private fun handleReminderIntent(intent: Intent?): Boolean {
        if (intent?.getBooleanExtra(EXTRA_OPEN_REMINDER, false) == true) {
            intent.removeExtra(EXTRA_OPEN_REMINDER)
            openReminderSignal.value = openReminderSignal.value + 1
            return true
        }
        return false
    }

    private fun handleQuickCashIntent(intent: Intent?): Boolean {
        if (intent?.getBooleanExtra(EXTRA_QUICK_CASH_ENTRY, false) == true) {
            intent.removeExtra(EXTRA_QUICK_CASH_ENTRY)
            openQuickCashSignal.value = openQuickCashSignal.value + 1
            return true
        }
        return false
    }

    private fun handleRecurringIntent(intent: Intent?): Boolean {
        if (intent?.getBooleanExtra(EXTRA_OPEN_RECURRING, false) == true) {
            intent.removeExtra(EXTRA_OPEN_RECURRING)
            openRecurringSignal.value = openRecurringSignal.value + 1
            return true
        }
        return false
    }

    /** Clean process restart after emergency wipe so Hilt re-initializes SQLCipher with a fresh key. */
    private fun restartAppCleanly() {
        val restartIntent = Intent.makeRestartActivityTask(componentName)
        startActivity(restartIntent)
        finishAffinity()
        Process.killProcess(Process.myPid())
    }

    private fun openListenerSettings() {
        appLockManager.suppressNextLockOnce()
        val intent = Intent(TxNotificationListenerService.settingsIntentAction)
        runCatching { startActivity(intent) }.onFailure {
            appLockManager.clearLockSuppression()
            Toast.makeText(
                this,
                "Buka Pengaturan > Notifikasi > Akses notifikasi.",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    private fun openExactAlarmSettings() {
        appLockManager.suppressNextLockOnce()
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:$packageName")
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:$packageName")
            }
        }
        runCatching { startActivity(intent) }.onFailure {
            appLockManager.clearLockSuppression()
            Toast.makeText(this, "Buka Pengaturan > Alarm & pengingat.", Toast.LENGTH_LONG).show()
        }
    }

    private fun openUsageAccessSettings() {
        appLockManager.suppressNextLockOnce()
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        runCatching { startActivity(intent) }.onFailure {
            appLockManager.clearLockSuppression()
            Toast.makeText(this, "Buka Pengaturan > Akses penggunaan.", Toast.LENGTH_LONG).show()
        }
    }

    private fun openNotificationSettings() {
        appLockManager.suppressNextLockOnce()
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        }
        runCatching { startActivity(intent) }.onFailure {
            appLockManager.clearLockSuppression()
            Toast.makeText(this, "Buka Pengaturan > Notifikasi aplikasi.", Toast.LENGTH_LONG).show()
        }
    }

    private fun openBatterySettings() {
        appLockManager.suppressNextLockOnce()
        val launched = batteryOptimizationHelper.launchBatterySettings(this)
        if (!launched) {
            appLockManager.clearLockSuppression()
            Toast.makeText(this, "Buka Pengaturan > Baterai untuk mengatur optimasi baterai Your Money.", Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        const val EXTRA_OPEN_REMINDER = "open_reminder"
        const val EXTRA_QUICK_CASH_ENTRY = "quick_cash_entry"
        const val EXTRA_OPEN_RECURRING = "open_recurring"
    }
}
