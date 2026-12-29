/**
 * Tactile haptic vocabulary mapped to semantic UI actions.
 *
 * Uses platform [HapticFeedbackConstants] on Android 11+/14+ where distinct crisp waveforms exist
 * (`CONFIRM`, `REJECT`, `SEGMENT_TICK`, `CLOCK_TICK`), falling back cleanly to Compose
 * [HapticFeedback] on older devices so every phone gets consistent, understated feedback.
 */
package com.alpha.spendtracker.ui.theme

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView

class AppHaptics internal constructor(
    private val view: View,
    private val fallback: HapticFeedback
) {
    /** Subtle tap for chips, toggles, and buttons. */
    fun tick() {
        runCatching {
            if (!view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)) {
                fallback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }

    /** Crisp detent for scrubbing chart bars, sliders, or stepping values. */
    fun segmentTick() {
        runCatching {
            val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
            } else {
                HapticFeedbackConstants.CLOCK_TICK
            }
            if (!view.performHapticFeedback(constant)) {
                fallback.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            }
        }
    }

    /** Satisfying double-pulse when an expense is saved, a due is settled, or a milestone hits. */
    fun confirm() {
        runCatching {
            val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.CONFIRM
            } else {
                HapticFeedbackConstants.VIRTUAL_KEY
            }
            if (!view.performHapticFeedback(constant)) {
                fallback.performHapticFeedback(HapticFeedbackType.Confirm)
            }
        }
    }

    /** Soft refusal buzz on invalid input or blocked action. */
    fun reject() {
        runCatching {
            val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.REJECT
            } else {
                HapticFeedbackConstants.LONG_PRESS
            }
            if (!view.performHapticFeedback(constant)) {
                fallback.performHapticFeedback(HapticFeedbackType.Reject)
            }
        }
    }

    /** Strong press for drag initiation or destructive thresholds. */
    fun longPress() {
        runCatching {
            fallback.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
}

@Composable
fun rememberAppHaptics(): AppHaptics {
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    return remember(view, haptic) { AppHaptics(view, haptic) }
}
