package com.nijika21.yourmoney.platform.widget

import android.content.Context
import com.nijika21.yourmoney.data.security.SecurityStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Triggers an asynchronous refresh or wipe redraw of the home-screen balance widget. */
interface WidgetRefreshTrigger {
    fun requestRefresh()
    fun clearAndRedraw() {}
}

data class WidgetSnapshot(
    val totalSaldoIdr: Long,
    val balanceHidden: Boolean,
    val updatedAtMillis: Long,
)

/** Local snapshot cache powering the Glance widget without unlocking SQLCipher on every launcher redraw. */
@Singleton
class WidgetSnapshotStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val securityStore: SecurityStore,
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision.asStateFlow()

    fun read(): WidgetSnapshot {
        val defaultHidden = securityStore.hasPinCached()
        val hidden = if (prefs.contains(KEY_BALANCE_HIDDEN)) {
            prefs.getBoolean(KEY_BALANCE_HIDDEN, defaultHidden)
        } else {
            defaultHidden
        }
        return WidgetSnapshot(
            totalSaldoIdr = prefs.getLong(KEY_TOTAL_SALDO_IDR, 0L),
            balanceHidden = hidden,
            updatedAtMillis = prefs.getLong(KEY_UPDATED_AT_MILLIS, 0L),
        )
    }

    fun saveBalance(totalIdr: Long, updatedAt: Long) {
        prefs.edit()
            .putLong(KEY_TOTAL_SALDO_IDR, totalIdr)
            .putLong(KEY_UPDATED_AT_MILLIS, updatedAt)
            .apply()
        _revision.value = _revision.value + 1L
    }

    fun toggleHidden(): Boolean = synchronized(this) {
        val next = !read().balanceHidden
        prefs.edit().putBoolean(KEY_BALANCE_HIDDEN, next).apply()
        _revision.value = _revision.value + 1L
        next
    }

    fun clearAll() {
        prefs.edit().clear().commit()
        _revision.value = _revision.value + 1L
    }

    private companion object {
        const val PREFS_NAME = "yourmoney_widget_prefs"
        const val KEY_TOTAL_SALDO_IDR = "total_saldo_idr"
        const val KEY_BALANCE_HIDDEN = "balance_hidden"
        const val KEY_UPDATED_AT_MILLIS = "updated_at_millis"
    }
}
