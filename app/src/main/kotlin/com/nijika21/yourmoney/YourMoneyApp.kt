package com.nijika21.yourmoney

import android.app.Application
import android.util.Log
import com.nijika21.yourmoney.data.db.dao.RawNotificationDao
import com.nijika21.yourmoney.data.repository.AllowlistCache
import com.nijika21.yourmoney.data.repository.CaptureHealthRepository
import com.nijika21.yourmoney.data.repository.CategoryRepository
import com.nijika21.yourmoney.data.repository.LedgerRepository
import com.nijika21.yourmoney.data.repository.ParsingRepository
import com.nijika21.yourmoney.data.repository.ReminderRepository
import com.nijika21.yourmoney.data.repository.ReminderSettingsRepository
import com.nijika21.yourmoney.di.ApplicationScope
import com.nijika21.yourmoney.domain.time.TimeProvider
import com.nijika21.yourmoney.platform.alarm.ReminderScheduler
import com.nijika21.yourmoney.platform.backup.AutoBackupScheduler
import com.nijika21.yourmoney.platform.notification.ReminderNotifier
import com.nijika21.yourmoney.platform.notification.TxNotificationListenerService
import com.nijika21.yourmoney.platform.recurring.RecurringReminderScheduler
import com.nijika21.yourmoney.platform.widget.WidgetRefreshTrigger
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@HiltAndroidApp
class YourMoneyApp : Application() {

    @Inject lateinit var ledgerRepository: dagger.Lazy<LedgerRepository>
    @Inject lateinit var categoryRepository: dagger.Lazy<CategoryRepository>
    @Inject lateinit var allowlistCache: dagger.Lazy<AllowlistCache>
    @Inject lateinit var captureHealthRepository: dagger.Lazy<CaptureHealthRepository>
    @Inject lateinit var parsingRepository: dagger.Lazy<ParsingRepository>
    @Inject lateinit var rawNotificationDao: dagger.Lazy<RawNotificationDao>
    @Inject lateinit var timeProvider: dagger.Lazy<TimeProvider>
    @Inject lateinit var reminderRepository: dagger.Lazy<ReminderRepository>
    @Inject lateinit var reminderSettingsRepository: dagger.Lazy<ReminderSettingsRepository>
    @Inject lateinit var reminderScheduler: dagger.Lazy<ReminderScheduler>
    @Inject lateinit var reminderNotifier: dagger.Lazy<ReminderNotifier>
    @Inject lateinit var autoBackupScheduler: dagger.Lazy<AutoBackupScheduler>
    @Inject lateinit var recurringReminderScheduler: dagger.Lazy<RecurringReminderScheduler>
    @Inject lateinit var widgetRefreshTrigger: dagger.Lazy<WidgetRefreshTrigger>

    @Inject @ApplicationScope lateinit var scope: CoroutineScope

    override fun onCreate() {
        super.onCreate()

        scope.launch {
            runCatching { ledgerRepository.get().seedWalletsIfEmpty() }
                .onFailure { Log.e("YM.App", "Wallet seed failed", it) }

            runCatching { categoryRepository.get().seedBuiltInIfEmpty() }
                .onFailure { Log.e("YM.App", "Category seed failed", it) }

            runCatching { allowlistCache.get().refreshNow() }
                .onFailure { Log.e("YM.App", "Allowlist refresh failed", it) }

            if (TxNotificationListenerService.isEnabled(this@YourMoneyApp)) {
                runCatching { captureHealthRepository.get().checkAndRecordStaleGap() }
                    .onFailure { Log.e("YM.App", "Stale gap check failed", it) }
            }

            runCatching { parsingRepository.get().sweepIncludingUnrecognized() }
                .onFailure { Log.e("YM.App", "Parse sweep failed", it) }

            runCatching {
                val cutoff = timeProvider.get().nowMillis() - TimeUnit.DAYS.toMillis(RAW_RETENTION_DAYS)
                rawNotificationDao.get().purgeOlderThan(cutoff)
            }.onFailure { Log.e("YM.App", "Raw retention purge failed", it) }

            runCatching {
                reminderNotifier.get().ensureChannel()
                val settings = reminderSettingsRepository.get().current()
                if (settings.enabled) {
                    reminderScheduler.get().scheduleNextDaily(settings.hour, settings.minute)
                    reminderRepository.get().rollAndSync(includeToday = false)
                } else {
                    reminderScheduler.get().cancelAll()
                }
            }.onFailure { Log.e("YM.App", "Reminder init failed", it) }

            runCatching { autoBackupScheduler.get().syncSchedule() }
                .onFailure { Log.e("YM.App", "Auto backup schedule sync failed", it) }

            runCatching { recurringReminderScheduler.get().syncSchedule() }
                .onFailure { Log.e("YM.App", "Recurring reminder schedule sync failed", it) }

            runCatching { widgetRefreshTrigger.get().requestRefresh() }
                .onFailure { Log.e("YM.App", "Widget refresh failed", it) }
        }
    }

    private companion object {
        const val RAW_RETENTION_DAYS = 90L
    }
}
