package com.nijika21.yourmoney.platform.usage

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.PowerManager
import android.os.Process
import com.nijika21.yourmoney.domain.time.TimeProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Checks the current foreground app for the vibration blacklist while a reminder is active. */
@Singleton
class ForegroundAppMonitor @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val time: TimeProvider,
) {
    @Volatile
    private var lastKnownPackage: String? = null

    fun hasUsageAccess(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        @Suppress("DEPRECATION")
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName,
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun currentForegroundPackage(): String? {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (powerManager?.isInteractive == false) {
            lastKnownPackage = null
            return null
        }
        if (!hasUsageAccess()) return null
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return null
        val now = time.nowMillis()
        val events = usm.queryEvents(now - LOOKBACK_MILLIS, now)
        val event = UsageEvents.Event()
        var latestPkg: String? = null
        var latestTime = 0L
        var sawEvent = false
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.timeStamp < latestTime) continue
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    latestTime = event.timeStamp
                    latestPkg = event.packageName
                    sawEvent = true
                }
                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> {
                    latestTime = event.timeStamp
                    latestPkg = null
                    sawEvent = true
                }
            }
        }
        if (sawEvent) {
            lastKnownPackage = latestPkg
        }
        return lastKnownPackage
    }

    fun isBlacklistedInForeground(blacklist: Set<String>): Boolean {
        if (blacklist.isEmpty()) return false
        val pkg = currentForegroundPackage() ?: return false
        return pkg in blacklist
    }

    private companion object {
        const val LOOKBACK_MILLIS = 10 * 60 * 1000L
    }
}
