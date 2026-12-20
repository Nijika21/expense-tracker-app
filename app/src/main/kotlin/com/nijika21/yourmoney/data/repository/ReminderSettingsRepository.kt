package com.nijika21.yourmoney.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.reminderDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "reminder_settings",
)

data class ReminderSettings(
    val enabled: Boolean = true,
    val hour: Int = 20,
    val minute: Int = 0,
    val vibrateMaxMinutes: Int = 3,
    val repeatIntervalMinutes: Int = 10,
    val snoozePresetsMinutes: List<Int> = listOf(30, 60, 120),
    val blacklistedPackages: Set<String> = DEFAULT_BLACKLIST,
    val snoozedUntilMillis: Long = 0L,
) {
    val formattedTime: String
        get() = "%02d:%02d".format(hour, minute)

    companion object {
        val DEFAULT_BLACKLIST: Set<String> = setOf(
            "com.mobile.legends",
            "com.google.android.dialer",
            "com.android.incallui",
            "com.android.camera",
            "com.android.camera2",
            "com.transsion.camera",
        )
    }
}

@Singleton
class ReminderSettingsRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val store = context.reminderDataStore

    val settings: Flow<ReminderSettings> = store.data.map { prefs ->
        val rawSnooze = prefs[KEY_SNOOZE_PRESETS]
        val presets = rawSnooze
            ?.split(",")
            ?.mapNotNull { it.trim().toIntOrNull() }
            ?.filter { it > 0 }
            ?.takeIf { it.size == 3 && it.distinct().size == 3 }
            ?: listOf(30, 60, 120)

        ReminderSettings(
            enabled = prefs[KEY_ENABLED] ?: true,
            hour = (prefs[KEY_HOUR] ?: 20).coerceIn(0, 23),
            minute = (prefs[KEY_MINUTE] ?: 0).coerceIn(0, 59),
            vibrateMaxMinutes = (prefs[KEY_VIBRATE_MAX] ?: 3).coerceIn(1, 10),
            repeatIntervalMinutes = (prefs[KEY_REPEAT_MIN] ?: 10).coerceIn(5, 60),
            snoozePresetsMinutes = presets,
            blacklistedPackages = prefs[KEY_BLACKLIST] ?: ReminderSettings.DEFAULT_BLACKLIST,
            snoozedUntilMillis = prefs[KEY_SNOOZED_UNTIL] ?: 0L,
        )
    }

    suspend fun current(): ReminderSettings = settings.first()

    suspend fun setEnabled(enabled: Boolean) {
        store.edit { prefs ->
            prefs[KEY_ENABLED] = enabled
        }
    }

    suspend fun setReminderTime(hour: Int, minute: Int) {
        store.edit { prefs ->
            prefs[KEY_HOUR] = hour.coerceIn(0, 23)
            prefs[KEY_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    suspend fun setVibrateMaxMinutes(minutes: Int) {
        store.edit { prefs ->
            prefs[KEY_VIBRATE_MAX] = minutes.coerceIn(1, 10)
        }
    }

    suspend fun setRepeatIntervalMinutes(minutes: Int) {
        store.edit { prefs ->
            prefs[KEY_REPEAT_MIN] = minutes.coerceIn(5, 60)
        }
    }

    suspend fun setSnoozePresets(presets: List<Int>) {
        if (presets.size != 3 || presets.any { it <= 0 } || presets.distinct().size != 3) return
        store.edit { prefs ->
            prefs[KEY_SNOOZE_PRESETS] = presets.joinToString(",")
        }
    }

    suspend fun toggleBlacklist(packageName: String) {
        store.edit { prefs ->
            val current = (prefs[KEY_BLACKLIST] ?: ReminderSettings.DEFAULT_BLACKLIST).toMutableSet()
            if (!current.add(packageName)) current.remove(packageName)
            prefs[KEY_BLACKLIST] = current
        }
    }

    suspend fun setSnoozedUntil(epochMillis: Long) {
        store.edit { prefs ->
            prefs[KEY_SNOOZED_UNTIL] = epochMillis
        }
    }

    /** Atomically replaces all reminder settings during encrypted backup restore. */
    suspend fun replaceAll(
        hour: Int,
        minute: Int,
        vibrateMaxMinutes: Int,
        repeatIntervalMinutes: Int,
        snoozePresetsMinutes: List<Int>,
        blacklistedPackages: Set<String>,
        enabled: Boolean = true,
    ) {
        val validPresets = snoozePresetsMinutes.takeIf {
            it.size == 3 && it.all { m -> m > 0 } && it.distinct().size == 3
        } ?: listOf(30, 60, 120)
        store.edit { prefs ->
            prefs[KEY_ENABLED] = enabled
            prefs[KEY_HOUR] = hour.coerceIn(0, 23)
            prefs[KEY_MINUTE] = minute.coerceIn(0, 59)
            prefs[KEY_VIBRATE_MAX] = vibrateMaxMinutes.coerceIn(1, 10)
            prefs[KEY_REPEAT_MIN] = repeatIntervalMinutes.coerceIn(5, 60)
            prefs[KEY_SNOOZE_PRESETS] = validPresets.joinToString(",")
            prefs[KEY_BLACKLIST] = blacklistedPackages
            prefs[KEY_SNOOZED_UNTIL] = 0L
        }
    }

    suspend fun resetToDefaults() {
        store.edit { it.clear() }
    }

    private companion object {
        val KEY_ENABLED = booleanPreferencesKey("reminder_enabled")
        val KEY_HOUR = intPreferencesKey("reminder_hour")
        val KEY_MINUTE = intPreferencesKey("reminder_minute")
        val KEY_VIBRATE_MAX = intPreferencesKey("vibrate_max_minutes")
        val KEY_REPEAT_MIN = intPreferencesKey("repeat_interval_minutes")
        val KEY_SNOOZE_PRESETS = stringPreferencesKey("snooze_presets_minutes")
        val KEY_BLACKLIST = stringSetPreferencesKey("blacklisted_packages")
        val KEY_SNOOZED_UNTIL = longPreferencesKey("snoozed_until_millis")
    }
}
