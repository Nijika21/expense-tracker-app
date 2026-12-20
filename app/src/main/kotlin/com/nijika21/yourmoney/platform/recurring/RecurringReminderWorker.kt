package com.nijika21.yourmoney.platform.recurring

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.nijika21.yourmoney.MainActivity
import com.nijika21.yourmoney.R
import com.nijika21.yourmoney.data.db.dao.RecurringBillDao
import com.nijika21.yourmoney.data.db.entity.toDomain
import com.nijika21.yourmoney.domain.model.RecurringSchedule
import com.nijika21.yourmoney.domain.money.Rupiah
import com.nijika21.yourmoney.domain.time.TimeProvider
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@EntryPoint
@InstallIn(SingletonComponent::class)
interface RecurringEntryPoint {
    fun recurringBillDao(): RecurringBillDao
    fun timeProvider(): TimeProvider
}

/** Checks active recurring bills offline and posts at most one due-soon notification per local day. */
class RecurringReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val entryPoint = EntryPointAccessors.fromApplication(
            applicationContext,
            RecurringEntryPoint::class.java,
        )
        val bills = entryPoint.recurringBillDao().all().map { it.toDomain() }
        val today = entryPoint.timeProvider().today()
        val dueSoon = RecurringSchedule.dueSoonBills(bills, today)
        if (dueSoon.isEmpty()) {
            return@withContext Result.success()
        }

        val prefs = applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val todayKey = today.toString()
        if (prefs.getString(KEY_LAST_NOTIFIED_DATE, null) == todayKey) {
            return@withContext Result.success()
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                return@withContext Result.success()
            }
        }

        val manager = applicationContext.getSystemService(NotificationManager::class.java)
            ?: return@withContext Result.success()
        ensureChannel(manager)

        val (title, text) = if (dueSoon.size == 1) {
            val bill = dueSoon.first()
            val days = RecurringSchedule.daysUntilDue(bill, today)
            val whenLabel = if (days == 0L) "Jatuh tempo hari ini" else "Jatuh tempo besok"
            "Tagihan rutin: ${bill.nama}" to "$whenLabel · ${Rupiah.format(bill.nominal)}"
        } else {
            val total = dueSoon.sumOf { it.nominal }
            "${dueSoon.size} tagihan rutin segera jatuh tempo" to
                "Total ${Rupiah.format(total)} · Ketuk untuk menandai lunas"
        }

        val openIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_RECURRING, true)
        }
        val contentIntent = PendingIntent.getActivity(
            applicationContext,
            REQ_OPEN_RECURRING,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        val posted = runCatching { manager.notify(NOTIF_ID, notification) }.isSuccess
        if (posted) {
            prefs.edit().putString(KEY_LAST_NOTIFIED_DATE, todayKey).apply()
        }
        Result.success()
    }

    private fun ensureChannel(manager: NotificationManager) {
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Pengingat tagihan rutin",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Notifikasi saat tagihan rutin jatuh tempo hari ini atau besok."
        }
        manager.createNotificationChannel(channel)
    }

    private companion object {
        const val PREFS_NAME = "yourmoney_recurring_prefs"
        const val KEY_LAST_NOTIFIED_DATE = "last_notified_date"
        const val CHANNEL_ID = "yourmoney_recurring_due"
        const val NOTIF_ID = 4102
        const val REQ_OPEN_RECURRING = 4103
    }
}
