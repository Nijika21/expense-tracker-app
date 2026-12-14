package com.nijika21.yourmoney

import android.app.Application
import android.util.Log
import com.nijika21.yourmoney.data.repository.LedgerRepository
import com.nijika21.yourmoney.data.repository.ParsingRepository
import com.nijika21.yourmoney.data.repository.ReminderRepository
import com.nijika21.yourmoney.data.repository.ReminderSettingsRepository
import com.nijika21.yourmoney.di.ApplicationScope
import com.nijika21.yourmoney.platform.alarm.ReminderScheduler
import com.nijika21.yourmoney.platform.notification.ReminderNotifier
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class YourMoneyApp : Application() {

    @Inject lateinit var ledgerRepository: dagger.Lazy<LedgerRepository>
    @Inject lateinit var parsingRepository: dagger.Lazy<ParsingRepository>
    @Inject lateinit var reminderRepository: dagger.Lazy<ReminderRepository>
    @Inject lateinit var reminderSettingsRepository: dagger.Lazy<ReminderSettingsRepository>
    @Inject lateinit var reminderScheduler: dagger.Lazy<ReminderScheduler>
    @Inject lateinit var reminderNotifier: dagger.Lazy<ReminderNotifier>

    @Inject @ApplicationScope lateinit var scope: CoroutineScope

    override fun onCreate() {
        super.onCreate()

        scope.launch {
            runCatching { ledgerRepository.get().seedWalletsIfEmpty() }
                .onFailure { Log.e("YM.App", "Wallet seed failed", it) }

            runCatching { parsingRepository.get().sweepIncludingUnrecognized() }
                .onFailure { Log.e("YM.App", "Parse sweep failed", it) }

            runCatching {
                reminderNotifier.get().ensureChannel()
                val settings = reminderSettingsRepository.get().current()
                reminderScheduler.get().scheduleNextDaily(settings.hour, settings.minute)
                reminderRepository.get().rollAndSync(includeToday = false)
            }.onFailure { Log.e("YM.App", "Reminder init failed", it) }
        }
    }
}
