package com.nijika21.yourmoney.ui.theme

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView

/** Semantic haptic feedback vocabulary (`docs/DESIGN.md` Law #12); respects system touch-feedback settings. */
@Stable
class YourMoneyHaptics(private val view: View?) {

    /** Light detent tick for tab switching and segmented control toggles. */
    fun tabTick() {
        perform(HapticFeedbackConstants.CLOCK_TICK)
    }

    /** Crisp frequent tick while scrolling date/time picker wheels. */
    fun wheelTick() {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        perform(code)
    }

    /** Instant crisp numeric key tap synced directly with pointer-down on keypads. */
    fun keyTap() {
        perform(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    /** Subtle tactile click synced with physical 4dp button press-down. */
    fun buttonPress() {
        perform(HapticFeedbackConstants.VIRTUAL_KEY)
    }

    /** Affirmative confirmation on save, reconcile, or day-complete. */
    fun confirm() {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.CONTEXT_CLICK
        }
        perform(code)
    }

    /** Distinct warning pulse on destructive delete or discard actions. */
    fun reject() {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.REJECT
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        perform(code)
    }

    /** Firm trigger for FAB long-press shortcut menu activation. */
    fun longPress() {
        perform(HapticFeedbackConstants.LONG_PRESS)
    }

    private fun perform(constant: Int) {
        view?.performHapticFeedback(constant)
    }
}

val LocalYourMoneyHaptics: ProvidableCompositionLocal<YourMoneyHaptics> =
    staticCompositionLocalOf { YourMoneyHaptics(null) }

@Composable
fun rememberYourMoneyHaptics(): YourMoneyHaptics {
    val view = LocalView.current
    return remember(view) { YourMoneyHaptics(view) }
}
