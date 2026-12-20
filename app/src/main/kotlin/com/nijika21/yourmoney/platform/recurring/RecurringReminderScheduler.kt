package com.nijika21.yourmoney.platform.recurring

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Schedules offline WorkManager checks for upcoming recurring bills. */
@Singleton
class RecurringReminderScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    fun syncSchedule() {
        val request = PeriodicWorkRequestBuilder<RecurringReminderWorker>(
            12,
            TimeUnit.HOURS,
        ).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    fun checkNow() {
        val request = OneTimeWorkRequestBuilder<RecurringReminderWorker>().build()
        WorkManager.getInstance(context).enqueue(request)
    }

    fun cancel() {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }

    companion object {
        const val WORK_NAME = "yourmoney_recurring_due_check"
    }
}
