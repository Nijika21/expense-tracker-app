package com.nijika21.yourmoney.platform.notification

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.nijika21.yourmoney.MainActivity
import com.nijika21.yourmoney.R
import com.nijika21.yourmoney.platform.alarm.ReminderActionReceiver
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Builds and posts the silent, ongoing daily reminder notification (screen 10).
 *
 * The channel is created once with `setSound(null, null)` and `IMPORTANCE_HIGH`:
 * Android channels are immutable after creation, so sound is permanently off by
 * construction (matching screen 14's "selalu senyap").
 */
@Singleton
class ReminderNotifier @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val manager: NotificationManager
        get() = context.getSystemService(NotificationManager::class.java)

    fun ensureChannel() {
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Pengingat Tunai (Senyap)",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Pengingat harian pengeluaran tunai tanpa suara."
            setSound(null, null)
            enableVibration(false)
            setBypassDnd(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    fun buildNotification(
        pendingCount: Int,
        snoozePresetsMinutes: List<Int>,
        heldForBlacklist: Boolean = false,
    ): Notification {
        ensureChannel()

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_REMINDER, true)
        }
        val openPending = PendingIntent.getActivity(
            context,
            REQ_OPEN,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val repostIntent = Intent(context, ReminderActionReceiver::class.java).apply {
            action = ReminderActionReceiver.ACTION_REPOST
        }
        val deletePending = PendingIntent.getBroadcast(
            context,
            REQ_REPOST,
            repostIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val body = when {
            heldForBlacklist -> "Menunggu kamu selesai — ketuk kalau sudah siap jawab."
            pendingCount > 1 -> "$pendingCount hari belum dijawab. Getar berhenti setelah dijawab."
            else -> "Getar berhenti setelah dijawab."
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Pengeluaran tunai hari ini?")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openPending)
            .setDeleteIntent(deletePending)
            .addAction(0, "Jawab sekarang", openPending)

        // Android notifications render up to 3 action buttons cleanly: Jawab + 2 quick snoozes.
        snoozePresetsMinutes.take(2).forEachIndexed { idx, minutes ->
            val snoozeIntent = Intent(context, ReminderActionReceiver::class.java).apply {
                action = ReminderActionReceiver.ACTION_SNOOZE
                putExtra(ReminderActionReceiver.EXTRA_SNOOZE_MINUTES, minutes)
            }
            val snoozePending = PendingIntent.getBroadcast(
                context,
                REQ_SNOOZE_BASE + idx,
                snoozeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(0, "Tunda ${formatSnoozeShort(minutes)}", snoozePending)
        }

        return builder.build()
    }

    fun notify(
        pendingCount: Int,
        snoozePresetsMinutes: List<Int>,
        heldForBlacklist: Boolean = false,
    ) {
        val notification = buildNotification(pendingCount, snoozePresetsMinutes, heldForBlacklist)
        runCatching { manager.notify(NOTIFICATION_ID, notification) }
    }

    fun cancel() {
        runCatching { manager.cancel(NOTIFICATION_ID) }
    }

    companion object {
        const val CHANNEL_ID = "yourmoney_reminder_silent_v1"
        const val NOTIFICATION_ID = 4001
        private const val REQ_OPEN = 4100
        private const val REQ_REPOST = 4101
        private const val REQ_SNOOZE_BASE = 4110

        fun formatSnoozeShort(minutes: Int): String = when {
            minutes >= 60 && minutes % 60 == 0 -> "${minutes / 60} jam"
            else -> "$minutes mnt"
        }
    }
}
