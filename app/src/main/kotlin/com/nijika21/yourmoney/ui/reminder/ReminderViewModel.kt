package com.nijika21.yourmoney.ui.reminder

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nijika21.yourmoney.data.repository.LedgerRepository
import com.nijika21.yourmoney.data.repository.ReminderRepository
import com.nijika21.yourmoney.data.repository.ReminderSettings
import com.nijika21.yourmoney.data.repository.ReminderSettingsRepository
import com.nijika21.yourmoney.domain.model.CashDayStatus
import com.nijika21.yourmoney.domain.model.WalletIds
import com.nijika21.yourmoney.domain.money.Rupiah
import com.nijika21.yourmoney.domain.time.TimeProvider
import com.nijika21.yourmoney.platform.alarm.ReminderScheduler
import com.nijika21.yourmoney.platform.notification.ReminderForegroundService
import com.nijika21.yourmoney.platform.notification.ReminderNotifier
import com.nijika21.yourmoney.platform.usage.ForegroundAppMonitor
import com.nijika21.yourmoney.ui.format.formatDate
import com.nijika21.yourmoney.ui.format.formatHero
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import javax.inject.Inject

data class QueueDayUi(
    val isoDate: String,
    val title: String,
    val subtitle: String,
    val status: CashDayStatus,
    val pending: Boolean,
)

data class ReminderPromptUiState(
    val enabled: Boolean = true,
    val activeIsoDate: String = "",
    val isToday: Boolean = true,
    val activeDateLabel: String = "Hari ini",
    val pendingCount: Int = 0,
    val overdueBanner: String? = null,
    val reminderTime: String = "20:00",
    val snoozePresets: List<Int> = listOf(30, 60, 120),
    val cashKeluarActiveDay: String = Rupiah.grouped(0),
    val cashKeluarActiveDayRaw: Long = 0L,
    val saldoTunai: String = formatHero(0),
    val queueRows: List<QueueDayUi> = emptyList(),
)

@HiltViewModel
class ReminderPromptViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val reminderRepository: ReminderRepository,
    private val settingsRepository: ReminderSettingsRepository,
    private val ledgerRepository: LedgerRepository,
    private val scheduler: ReminderScheduler,
    private val time: TimeProvider,
) : ViewModel() {

    private val selectedIsoDate = MutableStateFlow<String?>(null)
    private var actionInFlight = false

    private val pendingDaysFlow = reminderRepository.observePendingDays()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val activeDateFlow = combine(pendingDaysFlow, selectedIsoDate) { pending, pickedIso ->
        pickedIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: pending.firstOrNull()?.let { LocalDate.parse(it.date) }
            ?: time.today()
    }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val activeDayCashKeluar = combine(activeDateFlow, ledgerRepository.observeWallets()) { date, _ ->
        date
    }.flatMapLatest { date ->
        flow { emit(reminderRepository.cashKeluarOn(date)) }
    }

    init {
        viewModelScope.launch {
            reminderRepository.rollAndSync(includeToday = false)
        }
    }

    val uiState: StateFlow<ReminderPromptUiState> = combine(
        pendingDaysFlow,
        reminderRepository.observeRecentDays(limit = 10),
        settingsRepository.settings,
        ledgerRepository.observeWallets(),
        combine(activeDateFlow, activeDayCashKeluar) { d, k -> d to k },
    ) { pending, recent, settings, wallets, (activeDate, cashKeluar) ->
        val today = time.today()
        val isToday = activeDate == today
        val tunaiSaldo = wallets.firstOrNull { it.wallet.id == WalletIds.TUNAI }?.saldo ?: 0L

        val overdueCount = pending.count { it.date != activeDate.toString() }
        val overdueBanner = when {
            overdueCount == 1 -> "1 hari lain belum dijawab"
            overdueCount > 1 -> "$overdueCount hari lain belum dijawab"
            else -> null
        }

        val queueRows = recent.map { row ->
            val date = LocalDate.parse(row.date)
            val diff = ChronoUnit.DAYS.between(date, today)
            val dayOfWeek = date.dayOfWeek.getDisplayName(TextStyle.FULL, ID_LOCALE)
                .replaceFirstChar { it.uppercase(ID_LOCALE) }
            val title = when (diff) {
                0L -> "Hari ini · $dayOfWeek"
                else -> "$dayOfWeek, ${formatDate(date)}"
            }
            val subtitle = when (row.status) {
                CashDayStatus.MENUNGGU -> if (diff <= 0L) "" else "$diff hari lalu"
                CashDayStatus.TERCATAT -> "Tercatat"
                CashDayStatus.NOL -> "Rp 0"
                CashDayStatus.TIDAK_TERCATAT -> "Tidak tercatat"
            }
            QueueDayUi(
                isoDate = row.date,
                title = title,
                subtitle = subtitle,
                status = row.status,
                pending = row.status == CashDayStatus.MENUNGGU,
            )
        }

        ReminderPromptUiState(
            enabled = settings.enabled,
            activeIsoDate = activeDate.toString(),
            isToday = isToday,
            activeDateLabel = if (isToday) "Hari ini" else formatDate(activeDate),
            pendingCount = if (settings.enabled) pending.size else 0,
            overdueBanner = overdueBanner,
            reminderTime = if (settings.enabled) settings.formattedTime else "Nonaktif",
            snoozePresets = settings.snoozePresetsMinutes,
            cashKeluarActiveDay = Rupiah.grouped(cashKeluar),
            cashKeluarActiveDayRaw = cashKeluar,
            saldoTunai = formatHero(tunaiSaldo),
            queueRows = queueRows,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ReminderPromptUiState(),
    )

    fun selectDate(isoDate: String) {
        selectedIsoDate.value = isoDate
    }

    fun markNol(onFinished: (hasMorePending: Boolean) -> Unit) {
        if (actionInFlight) return
        val dateStr = uiState.value.activeIsoDate
        val date = runCatching { LocalDate.parse(dateStr) }.getOrNull() ?: time.today()
        actionInFlight = true
        viewModelScope.launch {
            try {
                if (reminderRepository.cashKeluarOn(date) > 0L) return@launch
                reminderRepository.markNol(date)
                settlePendingAfterAnswer(onFinished)
            } finally {
                actionInFlight = false
            }
        }
    }

    fun markTercatat(onFinished: (hasMorePending: Boolean) -> Unit) {
        if (actionInFlight) return
        val dateStr = uiState.value.activeIsoDate
        val date = runCatching { LocalDate.parse(dateStr) }.getOrNull() ?: time.today()
        actionInFlight = true
        viewModelScope.launch {
            try {
                reminderRepository.markTercatat(date)
                settlePendingAfterAnswer(onFinished)
            } finally {
                actionInFlight = false
            }
        }
    }

    private suspend fun settlePendingAfterAnswer(onFinished: (hasMorePending: Boolean) -> Unit) {
        val remaining = reminderRepository.pendingDays()
        if (remaining.isEmpty()) {
            scheduler.cancelSnoozeAndRepeat()
            settingsRepository.setSnoozedUntil(0L)
            ReminderForegroundService.stop(context)
            selectedIsoDate.value = null
        } else {
            selectedIsoDate.value = remaining.first().date
        }
        onFinished(remaining.isNotEmpty())
    }

    fun snooze(minutes: Int, onDone: () -> Unit) {
        if (actionInFlight) return
        actionInFlight = true
        viewModelScope.launch {
            try {
                scheduler.cancelSnoozeAndRepeat()
                val until = scheduler.scheduleSnooze(minutes)
                settingsRepository.setSnoozedUntil(until)
                ReminderForegroundService.stop(context)
                onDone()
            } finally {
                actionInFlight = false
            }
        }
    }

    private companion object {
        val ID_LOCALE: Locale = Locale.forLanguageTag("id-ID")
    }
}

data class BlacklistAppItem(
    val packageName: String,
    val label: String,
    val selected: Boolean,
)

data class ReminderSettingsUiState(
    val settings: ReminderSettings = ReminderSettings(),
    val exactAlarmGranted: Boolean = true,
    val usageAccessGranted: Boolean = false,
    val notificationsGranted: Boolean = true,
    val blacklistItems: List<BlacklistAppItem> = emptyList(),
    val installedApps: List<BlacklistAppItem> = emptyList(),
)

@HiltViewModel
class ReminderSettingsViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settingsRepository: ReminderSettingsRepository,
    private val scheduler: ReminderScheduler,
    private val foregroundMonitor: ForegroundAppMonitor,
    private val notifier: ReminderNotifier,
) : ViewModel() {

    private val permissionTick = MutableStateFlow(0)
    private val installed = MutableStateFlow<List<Pair<String, String>>>(emptyList())

    init {
        viewModelScope.launch {
            installed.value = withContext(Dispatchers.IO) { loadLaunchableApps() }
        }
    }

    val uiState: StateFlow<ReminderSettingsUiState> = combine(
        settingsRepository.settings,
        permissionTick,
        installed,
    ) { settings, _, apps ->
        val appLabels = apps.toMap()
        val activeItems = settings.blacklistedPackages
            .sorted()
            .mapNotNull { pkg ->
                val resolvedLabel = appLabels[pkg] ?: installedAppLabelOrNull(pkg) ?: return@mapNotNull null
                BlacklistAppItem(
                    packageName = pkg,
                    label = resolvedLabel,
                    selected = true,
                )
            }
            .distinctBy { it.label.lowercase() }
        val allApps = apps.map { (pkg, label) ->
            BlacklistAppItem(
                packageName = pkg,
                label = label,
                selected = pkg in settings.blacklistedPackages,
            )
        }
        ReminderSettingsUiState(
            settings = settings,
            exactAlarmGranted = scheduler.canScheduleExactAlarms(),
            usageAccessGranted = foregroundMonitor.hasUsageAccess(),
            notificationsGranted = hasPostNotificationsPermission(),
            blacklistItems = activeItems,
            installedApps = allApps,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ReminderSettingsUiState(),
    )

    fun refreshPermissions() {
        permissionTick.value = permissionTick.value + 1
    }

    fun setEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setEnabled(enabled)
            if (!enabled) {
                scheduler.cancelAll()
                settingsRepository.setSnoozedUntil(0L)
                ReminderForegroundService.stop(context)
                notifier.cancel()
            } else {
                val current = settingsRepository.current()
                scheduler.scheduleNextDaily(current.hour, current.minute)
            }
        }
    }

    fun setReminderTime(hour: Int, minute: Int) {
        viewModelScope.launch {
            settingsRepository.setReminderTime(hour, minute)
            if (settingsRepository.current().enabled) {
                scheduler.scheduleNextDaily(hour, minute)
            }
        }
    }

    fun setVibrateMaxMinutes(minutes: Int) {
        viewModelScope.launch { settingsRepository.setVibrateMaxMinutes(minutes) }
    }

    fun setRepeatIntervalMinutes(minutes: Int) {
        viewModelScope.launch { settingsRepository.setRepeatIntervalMinutes(minutes) }
    }

    fun setSnoozePreset(index: Int, minutes: Int) {
        viewModelScope.launch {
            val current = settingsRepository.current()
            if (current.snoozePresetsMinutes.filterIndexed { i, _ -> i != index }.contains(minutes)) {
                return@launch
            }
            val updated = current.snoozePresetsMinutes.toMutableList()
            if (index in updated.indices) {
                updated[index] = minutes
                settingsRepository.setSnoozePresets(updated)
            }
        }
    }

    fun toggleBlacklist(packageName: String) {
        viewModelScope.launch { settingsRepository.toggleBlacklist(packageName) }
    }

    fun testReminderNow() {
        ReminderForegroundService.triggerTest(context)
    }

    private fun hasPostNotificationsPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    private fun installedAppLabelOrNull(packageName: String): String? = runCatching {
        val pm = context.packageManager
        val info = pm.getApplicationInfo(packageName, 0)
        pm.getApplicationLabel(info).toString().takeIf { it.isNotBlank() } ?: packageName
    }.getOrNull()

    private fun loadLaunchableApps(): List<Pair<String, String>> {
        val pm = context.packageManager
        val intent = android.content.Intent(android.content.Intent.ACTION_MAIN).apply {
            addCategory(android.content.Intent.CATEGORY_LAUNCHER)
        }
        return runCatching {
            pm.queryIntentActivities(intent, 0)
                .mapNotNull { info ->
                    val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                    if (pkg == context.packageName) return@mapNotNull null
                    val label = info.loadLabel(pm).toString().takeIf { it.isNotBlank() } ?: pkg
                    pkg to label
                }
                .distinctBy { it.first }
                .sortedBy { it.second.lowercase() }
        }.getOrDefault(emptyList())
    }
}
