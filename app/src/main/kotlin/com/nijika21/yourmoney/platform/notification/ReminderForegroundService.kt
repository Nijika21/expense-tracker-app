package com.nijika21.yourmoney.platform.notification

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.nijika21.yourmoney.data.repository.ReminderRepository
import com.nijika21.yourmoney.data.repository.ReminderSettingsRepository
import com.nijika21.yourmoney.platform.alarm.ReminderScheduler
import com.nijika21.yourmoney.platform.usage.ForegroundAppMonitor
import com.nijika21.yourmoney.platform.vibration.VibrationController
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Keeps the daily cash reminder alive until answered, snoozed, or settled, holding vibration in blacklisted apps. */
@AndroidEntryPoint
class ReminderForegroundService : Service() {

    @Inject lateinit var reminderRepository: ReminderRepository
    @Inject lateinit var settingsRepository: ReminderSettingsRepository
    @Inject lateinit var notifier: ReminderNotifier
    @Inject lateinit var vibrator: VibrationController
    @Inject lateinit var foregroundMonitor: ForegroundAppMonitor
    @Inject lateinit var scheduler: ReminderScheduler

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var activeJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopReminder()
                return START_NOT_STICKY
            }
            ACTION_TEST -> {
                runReminderCycle(forceTest = true)
                return START_NOT_STICKY
            }
            else -> {
                runReminderCycle(forceTest = false)
                return START_STICKY
            }
        }
    }

    private fun startInForeground(pendingCount: Int, snoozePresets: List<Int>, held: Boolean = false) {
        val notification = notifier.buildNotification(pendingCount, snoozePresets, held)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                ReminderNotifier.NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(ReminderNotifier.NOTIFICATION_ID, notification)
        }
    }

    private fun runReminderCycle(forceTest: Boolean) {
        activeJob?.cancel()
        activeJob = serviceScope.launch {
            val settings = settingsRepository.current()
            if (!isActive) return@launch

            if (forceTest) {
                startInForeground(
                    pendingCount = 1,
                    snoozePresets = settings.snoozePresetsMinutes,
                    held = false,
                )
                vibrator.start(TEST_DURATION_MILLIS, serviceScope)
                delay(TEST_DURATION_MILLIS)
                stopReminder()
                return@launch
            }

            if (!settings.enabled) {
                // Satisfy Android 12+ startForegroundService() contract before stopping immediately.
                startInForeground(
                    pendingCount = 0,
                    snoozePresets = settings.snoozePresetsMinutes,
                    held = false,
                )
                scheduler.cancelAll()
                stopReminder()
                return@launch
            }

            val pending = reminderRepository.rollAndSync(includeToday = true)
            if (!isActive) return@launch
            if (pending.isEmpty()) {
                startInForeground(
                    pendingCount = 0,
                    snoozePresets = settings.snoozePresetsMinutes,
                    held = false,
                )
                stopReminder()
                return@launch
            }

            val initialHeld = foregroundMonitor.isBlacklistedInForeground(settings.blacklistedPackages)
            startInForeground(
                pendingCount = pending.size,
                snoozePresets = settings.snoozePresetsMinutes,
                held = initialHeld,
            )

            if (initialHeld) {
                vibrator.stop()
                while (isActive && foregroundMonitor.isBlacklistedInForeground(settings.blacklistedPackages)) {
                    delay(BLACKLIST_POLL_MILLIS)
                }
                if (!isActive) return@launch
                val latestSettings = settingsRepository.current()
                if (!latestSettings.enabled) {
                    scheduler.cancelAll()
                    stopReminder()
                    return@launch
                }
                val latestPending = reminderRepository.pendingDays()
                if (latestPending.isEmpty()) {
                    stopReminder()
                    return@launch
                }
                notifier.notify(
                    pendingCount = latestPending.size,
                    snoozePresetsMinutes = latestSettings.snoozePresetsMinutes,
                    heldForBlacklist = false,
                )
                vibrator.start(latestSettings.vibrateMaxMinutes * 60_000L, serviceScope)
                scheduler.scheduleRepeat(latestSettings.repeatIntervalMinutes)
                return@launch
            }

            vibrator.start(settings.vibrateMaxMinutes * 60_000L, serviceScope)
            scheduler.scheduleRepeat(settings.repeatIntervalMinutes)
        }
    }

    private fun stopReminder() {
        activeJob?.cancel()
        activeJob = null
        vibrator.stop()
        notifier.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        vibrator.stop()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.nijika21.yourmoney.action.REMINDER_START"
        const val ACTION_TEST = "com.nijika21.yourmoney.action.REMINDER_TEST"
        const val ACTION_STOP = "com.nijika21.yourmoney.action.REMINDER_STOP"

        private const val BLACKLIST_POLL_MILLIS = 15_000L
        private const val TEST_DURATION_MILLIS = 15_000L

        fun start(context: Context) {
            val intent = Intent(context, ReminderForegroundService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun triggerTest(context: Context) {
            val intent = Intent(context, ReminderForegroundService::class.java).apply {
                action = ACTION_TEST
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, ReminderForegroundService::class.java)) }
        }
    }
}
