package com.nijika21.yourmoney

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nijika21.yourmoney.platform.notification.TxNotificationListenerService
import com.nijika21.yourmoney.ui.nav.YourMoneyNavGraph
import com.nijika21.yourmoney.ui.theme.YourMoneyTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * One activity, one nav graph. The PIN gate becomes the graph's start destination
 * in M7 — every entry point funnels through it, so there is exactly one shape of
 * graph and one path to test (§4).
 *
 * `FLAG_SECURE` protects the Recents card and blocks screen capture like banking
 * and e-wallet apps.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val openReminderSignal = MutableStateFlow(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        handleReminderIntent(intent)

        setContent {
            val reminderTick by openReminderSignal.collectAsStateWithLifecycle()
            YourMoneyTheme {
                YourMoneyNavGraph(
                    onOpenListenerSettings = ::openListenerSettings,
                    onOpenExactAlarmSettings = ::openExactAlarmSettings,
                    onOpenUsageAccessSettings = ::openUsageAccessSettings,
                    onOpenNotificationSettings = ::openNotificationSettings,
                    openReminderSignal = reminderTick,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleReminderIntent(intent)
    }

    private fun handleReminderIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_REMINDER, false) == true) {
            intent.removeExtra(EXTRA_OPEN_REMINDER)
            openReminderSignal.value = openReminderSignal.value + 1
        }
    }

    private fun openListenerSettings() {
        val intent = Intent(TxNotificationListenerService.settingsIntentAction)
        runCatching { startActivity(intent) }.onFailure {
            Toast.makeText(
                this,
                "Buka Pengaturan > Notifikasi > Akses notifikasi secara manual.",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    private fun openExactAlarmSettings() {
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
            Toast.makeText(this, "Buka Pengaturan > Alarm & pengingat.", Toast.LENGTH_LONG).show()
        }
    }

    private fun openUsageAccessSettings() {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        runCatching { startActivity(intent) }.onFailure {
            Toast.makeText(this, "Buka Pengaturan > Akses penggunaan aplikasi.", Toast.LENGTH_LONG).show()
        }
    }

    private fun openNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        }
        runCatching { startActivity(intent) }.onFailure {
            Toast.makeText(this, "Buka Pengaturan > Notifikasi aplikasi.", Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        const val EXTRA_OPEN_REMINDER = "open_reminder"
    }
}
