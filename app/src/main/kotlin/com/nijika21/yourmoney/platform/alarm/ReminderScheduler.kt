package com.nijika21.yourmoney.platform.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.nijika21.yourmoney.domain.time.TimeProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDateTime
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton

/** Schedules exact chained one-shot alarms for the daily cash reminder. */
@Singleton
class ReminderScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val time: TimeProvider,
) {
    private val alarmManager: AlarmManager
        get() = context.getSystemService(AlarmManager::class.java)

    fun canScheduleExactAlarms(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        alarmManager.canScheduleExactAlarms()
    } else {
        true
    }

    /** Schedules the next occurrence of [hour]:[minute] local time with a 30s early-delivery guard. */
    fun scheduleNextDaily(hour: Int, minute: Int) {
        val zone = time.zone()
        val now = LocalDateTime.now(time.clock)
        val targetToday = LocalDateTime.of(now.toLocalDate(), LocalTime.of(hour, minute))
        val nextTrigger = if (targetToday.isAfter(now.plusSeconds(EARLY_GUARD_SECONDS))) {
            targetToday
        } else {
            targetToday.plusDays(1)
        }
        val triggerMillis = nextTrigger.atZone(zone).toInstant().toEpochMilli()

        scheduleExactOrFallback(
            requestCode = REQ_DAILY,
            action = ReminderAlarmReceiver.ACTION_DAILY_ALARM,
            triggerAtMillis = triggerMillis,
        )
    }

    /** Schedules a one-shot snooze alarm [minutes] from now and returns the trigger epoch millis. */
    fun scheduleSnooze(minutes: Int): Long {
        val triggerMillis = time.nowMillis() + minutes.coerceAtLeast(1) * 60_000L
        scheduleSnoozeAt(triggerMillis)
        return triggerMillis
    }

    /** Schedules a one-shot snooze alarm at an exact future epoch millis (used on reboot restore). */
    fun scheduleSnoozeAt(triggerAtMillis: Long) {
        scheduleExactOrFallback(
            requestCode = REQ_SNOOZE,
            action = ReminderAlarmReceiver.ACTION_SNOOZE_ALARM,
            triggerAtMillis = triggerAtMillis,
        )
    }

    /** Schedules a repeat nag alarm if the user has not answered yet. */
    fun scheduleRepeat(minutes: Int) {
        val triggerMillis = time.nowMillis() + minutes.coerceAtLeast(1) * 60_000L
        scheduleExactOrFallback(
            requestCode = REQ_REPEAT,
            action = ReminderAlarmReceiver.ACTION_REPEAT_ALARM,
            triggerAtMillis = triggerMillis,
        )
    }

    fun cancelSnoozeAndRepeat() {
        cancel(REQ_SNOOZE, ReminderAlarmReceiver.ACTION_SNOOZE_ALARM)
        cancel(REQ_REPEAT, ReminderAlarmReceiver.ACTION_REPEAT_ALARM)
    }

    fun cancelAll() {
        cancel(REQ_DAILY, ReminderAlarmReceiver.ACTION_DAILY_ALARM)
        cancelSnoozeAndRepeat()
    }

    private fun scheduleExactOrFallback(requestCode: Int, action: String, triggerAtMillis: Long) {
        val pending = pendingIntent(requestCode, action)
        if (canScheduleExactAlarms()) {
            try {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
                return
            } catch (_: SecurityException) {
                // Fall back to inexact alarm if exact-alarm permission was revoked mid-flight.
            }
        }
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
    }

    private fun cancel(requestCode: Int, action: String) {
        alarmManager.cancel(pendingIntent(requestCode, action))
    }

    private fun pendingIntent(requestCode: Int, action: String): PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private companion object {
        const val REQ_DAILY = 4200
        const val REQ_SNOOZE = 4201
        const val REQ_REPEAT = 4202
        const val EARLY_GUARD_SECONDS = 30L
    }
}
