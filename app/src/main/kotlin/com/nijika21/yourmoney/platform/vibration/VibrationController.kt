package com.nijika21.yourmoney.platform.vibration

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Alarm-usage waveform vibrator that survives DND and auto-cancels at [maxDurationMillis]. */
@Singleton
class VibrationController @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private var stopJob: Job? = null

    private fun vibrator(): Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    @Synchronized
    fun start(maxDurationMillis: Long, scope: CoroutineScope) {
        stop()
        if (!scope.isActive) return
        val v = vibrator() ?: return
        if (!v.hasVibrator()) return

        val effect = VibrationEffect.createWaveform(WAVEFORM_PATTERN, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val attrs = VibrationAttributes.Builder()
                .setUsage(VibrationAttributes.USAGE_ALARM)
                .build()
            v.vibrate(effect, attrs)
        } else {
            @Suppress("DEPRECATION")
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            @Suppress("DEPRECATION")
            v.vibrate(effect, attrs)
        }

        stopJob = scope.launch {
            delay(maxDurationMillis.coerceAtLeast(5_000L))
            stop()
        }
    }

    @Synchronized
    fun stop() {
        stopJob?.cancel()
        stopJob = null
        runCatching { vibrator()?.cancel() }
    }

    private companion object {
        val WAVEFORM_PATTERN = longArrayOf(0L, 380L, 260L, 380L, 1300L)
    }
}
