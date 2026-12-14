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

/**
 * Keeps the daily cash reminder alive until the user answers, snoozes, or
 * every pending day settles (TDD §3.7).
 *
 * Respects the foreground-app blacklist: if a blacklisted app (game, call,
 * camera) is currently open, vibration holds and polls every 5s until the user
 * exits that app.
 */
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
            ACTION_REPOST -> {
                repostIfNeeded()
                return START_STICKY
            }
            ACTION_TEST -> {
                startInForeground(pendingCount = 1, snoozePresets = listOf(30, 60, 120))
                runReminderCycle(forceTest = true)
                return START_STICKY
            }
            else -> {
                startInForeground(pendingCount = 1, snoozePresets = listOf(30, 60, 120))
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
            val pending = reminderRepository.rollAndSync(includeToday = true)
            if (!forceTest && pending.isEmpty()) {
                stopReminder()
                return@launch
            }
            val count = maxOf(pending.size, 1)

            // Hold vibration if the user is currently inside a blacklisted app.
            if (!forceTest && foregroundMonitor.isBlacklistedInForeground(settings.blacklistedPackages)) {
                vibrator.stop()
                notifier.notify(count, settings.snoozePresetsMinutes, heldForBlacklist = true)
                while (isActive && foregroundMonitor.isBlacklistedInForeground(settings.blacklistedPackages)) {
                    delay(BLACKLIST_POLL_MILLIS)
                }
                if (!isActive) return@launch
                val stillPending = reminderRepository.pendingDays()
                if (stillPending.isEmpty()) {
                    stopReminder()
                    return@launch
                }
            }

            notifier.notify(count, settings.snoozePresetsMinutes, heldForBlacklist = false)
            val maxVibrateMs = if (forceTest) 15_000L else settings.vibrateMaxMinutes * 60_000L
            vibrator.start(maxVibrateMs, serviceScope)

            if (!forceTest) {
                scheduler.scheduleRepeat(settings.repeatIntervalMinutes)
            }
        }
    }

    private fun repostIfNeeded() {
        serviceScope.launch {
            val settings = settingsRepository.current()
            val pending = reminderRepository.pendingDays()
            if (pending.isEmpty()) {
                stopReminder()
                return@launch
            }
            val held = foregroundMonitor.isBlacklistedInForeground(settings.blacklistedPackages)
            notifier.notify(pending.size, settings.snoozePresetsMinutes, heldForBlacklist = held)
        }
    }

    private fun stopReminder() {
        activeJob?.cancel()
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
        const val ACTION_REPOST = "com.nijika21.yourmoney.action.REMINDER_REPOST"
        const val ACTION_STOP = "com.nijika21.yourmoney.action.REMINDER_STOP"

        private const val BLACKLIST_POLL_MILLIS = 5_000L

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
            val intent = Intent(context, ReminderForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }
}
