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

    override fun onCreate(savedInstanceState: Bundle?) {
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val hasReminderDeepLink = handleReminderIntent(intent)
        lifecycleScope.launch {
            appLockManager.initialize(hasReminderDeepLink = hasReminderDeepLink)
        }

        setContent {
            val reminderTick by openReminderSignal.collectAsStateWithLifecycle()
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
        if (handleReminderIntent(intent)) {
            appLockManager.noteReminderDeepLink()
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
                "Buka Pengaturan > Notifikasi > Akses notifikasi secara manual.",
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
            Toast.makeText(this, "Buka Pengaturan > Akses penggunaan aplikasi.", Toast.LENGTH_LONG).show()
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
            Toast.makeText(this, "Atur optimasi baterai untuk Your Money secara manual.", Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        const val EXTRA_OPEN_REMINDER = "open_reminder"
    }
}
