package com.nijika21.yourmoney.platform.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.nijika21.yourmoney.data.repository.ReminderRepository
import com.nijika21.yourmoney.data.repository.ReminderSettingsRepository
import com.nijika21.yourmoney.domain.time.TimeProvider
import com.nijika21.yourmoney.platform.notification.ReminderForegroundService
import com.nijika21.yourmoney.platform.notification.ReminderNotifier
import com.nijika21.yourmoney.platform.usage.ForegroundAppMonitor
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Fires when the exact daily, snooze, or repeat alarm triggers. */
@AndroidEntryPoint
class ReminderAlarmReceiver : BroadcastReceiver() {

    @Inject lateinit var settingsRepository: ReminderSettingsRepository
    @Inject lateinit var reminderRepository: ReminderRepository
    @Inject lateinit var scheduler: ReminderScheduler
    @Inject lateinit var notifier: ReminderNotifier

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = settingsRepository.current()
                if (!settings.enabled) {
                    scheduler.cancelAll()
                    ReminderForegroundService.stop(context)
                    return@launch
                }
                if (action == ACTION_DAILY_ALARM) {
                    scheduler.scheduleNextDaily(settings.hour, settings.minute)
                }
                if (action == ACTION_SNOOZE_ALARM) {
                    settingsRepository.setSnoozedUntil(0L)
                }
                runCatching { ReminderForegroundService.start(context) }
                    .onFailure { failure ->
                        Log.w("YM.Reminder", "FGS start blocked; falling back to notification", failure)
                        val pending = reminderRepository.rollAndSync(includeToday = true)
                        if (pending.isNotEmpty()) {
                            notifier.notify(pending.size, settings.snoozePresetsMinutes)
                        }
                    }
            } catch (failure: Throwable) {
                Log.e("YM.Reminder", "Alarm receiver failed", failure)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_DAILY_ALARM = "com.nijika21.yourmoney.alarm.DAILY_REMINDER"
        const val ACTION_SNOOZE_ALARM = "com.nijika21.yourmoney.alarm.SNOOZE_REMINDER"
        const val ACTION_REPEAT_ALARM = "com.nijika21.yourmoney.alarm.REPEAT_REMINDER"
    }
}

/** Handles notification actions: snooze buttons and Android 14+ swipe-dismiss repost. */
@AndroidEntryPoint
class ReminderActionReceiver : BroadcastReceiver() {

    @Inject lateinit var settingsRepository: ReminderSettingsRepository
    @Inject lateinit var reminderRepository: ReminderRepository
    @Inject lateinit var scheduler: ReminderScheduler
    @Inject lateinit var notifier: ReminderNotifier
    @Inject lateinit var foregroundMonitor: ForegroundAppMonitor

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (action != ACTION_SNOOZE && action != ACTION_REPOST) return@launch
                val settings = settingsRepository.current()
                if (!settings.enabled) {
                    scheduler.cancelAll()
                    ReminderForegroundService.stop(context)
                    notifier.cancel()
                    return@launch
                }
                when (action) {
                    ACTION_SNOOZE -> {
                        val minutes = intent.getIntExtra(EXTRA_SNOOZE_MINUTES, 30)
                        scheduler.cancelSnoozeAndRepeat()
                        val until = scheduler.scheduleSnooze(minutes)
                        settingsRepository.setSnoozedUntil(until)
                        ReminderForegroundService.stop(context)
                    }
                    ACTION_REPOST -> {
                        val pending = reminderRepository.pendingDays()
                        if (pending.isNotEmpty()) {
                            val held = foregroundMonitor.isBlacklistedInForeground(settings.blacklistedPackages)
                            notifier.notify(pending.size, settings.snoozePresetsMinutes, heldForBlacklist = held)
                        }
                    }
                }
            } catch (failure: Throwable) {
                Log.e("YM.Reminder", "Action receiver failed", failure)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_SNOOZE = "com.nijika21.yourmoney.action.REMINDER_SNOOZE"
        const val ACTION_REPOST = "com.nijika21.yourmoney.action.REMINDER_REPOST_NOTIF"
        const val EXTRA_SNOOZE_MINUTES = "snooze_minutes"
    }
}

/** Re-registers the daily alarm and any active snooze after reboot, time change, or app update. */
@AndroidEntryPoint
class BootAndTimeReceiver : BroadcastReceiver() {

    @Inject lateinit var settingsRepository: ReminderSettingsRepository
    @Inject lateinit var scheduler: ReminderScheduler
    @Inject lateinit var time: TimeProvider

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = settingsRepository.current()
                if (!settings.enabled) {
                    scheduler.cancelAll()
                    return@launch
                }
                scheduler.scheduleNextDaily(settings.hour, settings.minute)
                val now = time.nowMillis()
                when {
                    settings.snoozedUntilMillis > now -> scheduler.scheduleSnoozeAt(settings.snoozedUntilMillis)
                    settings.snoozedUntilMillis > 0L -> settingsRepository.setSnoozedUntil(0L)
                }
            } catch (failure: Throwable) {
                Log.e("YM.Reminder", "Boot receiver failed", failure)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
