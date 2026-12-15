package com.nijika21.yourmoney.platform.notification

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.nijika21.yourmoney.data.repository.AllowlistCache
import com.nijika21.yourmoney.data.repository.CaptureHealthRepository
import com.nijika21.yourmoney.data.repository.CaptureRepository
import com.nijika21.yourmoney.data.repository.CaptureResult
import com.nijika21.yourmoney.data.repository.ParsingRepository
import com.nijika21.yourmoney.di.ApplicationScope
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The capture half of M1 (TDD §3.3).
 *
 * The contract for [onNotificationPosted] is that it returns in well under a
 * millisecond: it runs on a shared system thread, and blocking it degrades
 * notification delivery for the whole device. So this method only reads the
 * extras and hands the write to an application-scoped coroutine. No parsing,
 * no I/O, no allocation of consequence happens here.
 */
@AndroidEntryPoint
class TxNotificationListenerService : NotificationListenerService() {

    @Inject lateinit var captureRepository: CaptureRepository

    @Inject lateinit var parsingRepository: ParsingRepository

    @Inject lateinit var allowlistCache: AllowlistCache

    @Inject lateinit var captureHealthRepository: CaptureHealthRepository

    @Inject @ApplicationScope lateinit var scope: CoroutineScope

    private var heartbeatJob: Job? = null

    override fun onListenerConnected() {
        super.onListenerConnected()
        Log.i(TAG, "Listener connected; capture is live.")
        scope.launch {
            runCatching { allowlistCache.refreshNow() }
            runCatching { captureHealthRepository.onListenerConnected() }
                .onFailure { Log.e(TAG, "Health connect hook failed", it) }
        }
        startHeartbeat()
        backfillFromShade()
    }

    private fun startHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isActive) {
                delay(CaptureHealthRepository.HEARTBEAT_INTERVAL_MILLIS)
                runCatching { captureHealthRepository.recordHeartbeat() }
                    .onFailure { Log.w(TAG, "Heartbeat write failed", it) }
            }
        }
    }

    /**
     * Sweeps everything currently in the notification shade.
     *
     * [onNotificationPosted] only fires for notifications posted *while we are
     * bound*. Anything that arrived while this process was dead is never
     * redelivered — the system rebinds the listener and simply carries on. On
     * this OEM that is not a corner case: XOS kills background apps
     * aggressively (§3), which is the whole reason setup step 4 exists, and
     * every notification missed that way is a transaction silently absent from
     * the ledger.
     *
     * `getActiveNotifications()` is the only way to see them, so it runs on
     * every connect. It is safe to run always: `CaptureRepository` drops a
     * re-post on `sbnKey` plus content hash, so a notification already stored
     * costs one query and changes nothing.
     *
     * What this cannot recover is anything the user already swiped away while
     * the app was dead. Nothing can, which is why the OEM battery deep links in
     * M8 matter more than any amount of catch-up logic here.
     */
    private fun backfillFromShade() {
        scope.launch {
            Log.i(TAG, "Shade backfill: coroutine entered.")
            // Read from the coroutine, not from inside onListenerConnected.
            // Called there directly it comes back empty: the callback fires
            // before the binding is ready to answer, and the only symptom is a
            // silent nothing — which is how a whole shade full of missed
            // transactions looks exactly like a shade that was already empty.
            //
            // Every outcome below is logged, including the boring ones. The
            // first cut returned quietly on null, which is indistinguishable
            // from success at a glance and cost an hour of looking in the wrong
            // place.
            val active = runCatching { activeNotifications }
                .onFailure { Log.w(TAG, "Shade backfill: could not read the shade", it) }
                .getOrNull()
            if (active == null) {
                Log.w(TAG, "Shade backfill: getActiveNotifications() gave nothing back.")
                return@launch
            }

            val payloads = active.mapNotNull { it.toPayload() }
            var stored = 0
            for (payload in payloads) {
                val result = runCatching { payload.capture() }
                    .onFailure { Log.e(TAG, "Backfill capture failed for ${payload.pkg}", it) }
                    .getOrNull()
                if (result == CaptureResult.STORED) stored++
            }
            Log.i(TAG, "Shade backfill: ${active.size} in shade, ${payloads.size} usable, $stored new.")

            if (stored > 0) {
                runCatching { parsingRepository.parsePending() }
                    .onFailure { Log.e(TAG, "Parse after backfill failed", it) }
            }
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        heartbeatJob?.cancel()
        heartbeatJob = null
        Log.w(TAG, "Listener disconnected — capture is DOWN until it reconnects.")

        val stillEnabled = isEnabled(this)
        scope.launch {
            runCatching { captureHealthRepository.onListenerDisconnected(stillEnabled) }
                .onFailure { Log.e(TAG, "Health disconnect hook failed", it) }
        }

        runCatching {
            requestRebind(ComponentName(this, TxNotificationListenerService::class.java))
        }.onFailure { Log.e(TAG, "requestRebind failed", it) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val payload = sbn?.toPayload() ?: return

        scope.launch {
            val result = runCatching { payload.capture() }
                .onFailure { Log.e(TAG, "Capture failed for ${payload.pkg}", it) }
                .getOrNull()

            // Parse only when something new landed. A re-post or an off-whitelist
            // package added nothing to the queue, and sweeping it again would run
            // the matcher over the whole pending set for no reason.
            if (result != CaptureResult.STORED) return@launch

            runCatching { parsingRepository.parsePending() }
                .onFailure { Log.e(TAG, "Parse sweep failed after ${payload.pkg}", it) }
        }
    }

    /** The fields worth keeping, read off the binder thread before we leave it. */
    private data class Payload(
        val pkg: String,
        val key: String,
        val title: String?,
        val text: String?,
        val bigText: String?,
        val postTime: Long,
    )

    private suspend fun Payload.capture(): CaptureResult = captureRepository.capture(
        packageName = pkg,
        sbnKey = key,
        title = title,
        text = text,
        bigText = bigText,
        postTime = postTime,
    )

    /**
     * Null when there is nothing worth storing — our own notifications, or a
     * group summary. GoPay's `ranker_group` arrives with title, text and bigText
     * all null and stored one blank row in the corpus for nothing. Skipping
     * emptiness is not a heuristic and loses no data: there is nothing to parse.
     */
    private fun StatusBarNotification.toPayload(): Payload? {
        if (packageName == this@TxNotificationListenerService.packageName) return null
        val notif = notification ?: return null
        if ((notif.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return null
        if (!allowlistCache.shouldAcceptOnBinder(packageName)) return null

        val extras = notif.extras
        val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val bigText = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        if (title.isNullOrBlank() && text.isNullOrBlank() && bigText.isNullOrBlank()) return null

        return Payload(packageName, key, title, text, bigText, postTime)
    }

    /**
     * Not overridden on purpose. A removed notification tells us nothing the
     * ledger cares about, and reacting to it would only add work on the same
     * latency-sensitive thread.
     */
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = Unit

    companion object {
        private const val TAG = "YM.Listener"

        /**
         * Whether the user has granted notification access. There is no
         * permission to request — it is a Settings toggle — so setup step 3
         * deep-links to [settingsIntentAction] and then re-checks this.
         */
        fun isEnabled(context: Context): Boolean {
            val component = ComponentName(context, TxNotificationListenerService::class.java)
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners",
            ) ?: return false
            return flat.split(':').any {
                ComponentName.unflattenFromString(it) == component
            }
        }

        const val settingsIntentAction: String =
            Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS
    }
}
