package com.nijika21.yourmoney.platform.backup

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.nijika21.yourmoney.data.security.AutoBackupStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Manages periodic and one-shot WorkManager scheduling for encrypted SAF auto-backups. */
@Singleton
class AutoBackupScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val store: AutoBackupStore,
) {
    fun syncSchedule() {
        val cfg = store.config.value
        if (cfg.enabled && !cfg.treeUri.isNullOrBlank() && cfg.hasPassphrase) {
            val constraints = Constraints.Builder()
                .setRequiresStorageNotLow(true)
                .build()
            val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(
                cfg.frequency.intervalDays,
                TimeUnit.DAYS,
            )
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        } else {
            cancel()
        }
    }

    fun runNow() {
        val request = OneTimeWorkRequestBuilder<AutoBackupWorker>().build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            RUN_NOW_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    fun cancel() {
        val wm = WorkManager.getInstance(context)
        wm.cancelUniqueWork(WORK_NAME)
        wm.cancelUniqueWork(RUN_NOW_WORK_NAME)
    }

    companion object {
        const val WORK_NAME = "your_money_auto_backup"
        const val RUN_NOW_WORK_NAME = "your_money_auto_backup_now"
        const val MAX_KEEP_FILES = 5
    }
}
