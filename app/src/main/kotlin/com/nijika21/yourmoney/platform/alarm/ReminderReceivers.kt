package com.nijika21.yourmoney.platform.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.nijika21.yourmoney.data.repository.ReminderRepository
import com.nijika21.yourmoney.data.repository.ReminderSettingsRepository
import com.nijika21.yourmoney.platform.notification.ReminderForegroundService
import com.nijika21.yourmoney.platform.notification.ReminderNotifier
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Fires when the exact daily, snooze, or repeat alarm triggers. */
@AndroidEntryPoint
class ReminderAlarmReceiver : BroadcastReceiver() {

    @Inject lateinit var settingsRepository: ReminderSettingsRepository
    @Inject lateinit var scheduler: ReminderScheduler

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = settingsRepository.current()
                if (action == ACTION_DAILY_ALARM) {
                    // Always chain tomorrow's exact one-shot alarm immediately.
                    scheduler.scheduleNextDaily(settings.hour, settings.minute)
                }
                if (action == ACTION_SNOOZE_ALARM) {
                    settingsRepository.setSnoozedUntil(0L)
                }
                ReminderForegroundService.start(context)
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

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (action) {
                    ACTION_SNOOZE -> {
                        val minutes = intent.getIntExtra(EXTRA_SNOOZE_MINUTES, 30)
                        scheduler.cancelSnoozeAndRepeat()
                        val until = scheduler.scheduleSnooze(minutes)
                        settingsRepository.setSnoozedUntil(until)
                        ReminderForegroundService.stop(context)
                    }
                    ACTION_REPOST -> {
                        val settings = settingsRepository.current()
                        val pending = reminderRepository.pendingDays()
                        if (pending.isNotEmpty()) {
                            notifier.notify(pending.size, settings.snoozePresetsMinutes)
                        }
                    }
                }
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

/** Re-registers the exact daily alarm after reboot, time/timezone change, or app update. */
@AndroidEntryPoint
class BootAndTimeReceiver : BroadcastReceiver() {

    @Inject lateinit var settingsRepository: ReminderSettingsRepository
    @Inject lateinit var scheduler: ReminderScheduler

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = settingsRepository.current()
                scheduler.scheduleNextDaily(settings.hour, settings.minute)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
