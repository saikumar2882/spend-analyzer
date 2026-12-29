/**
 * Motion tokens and the accessibility gate that every animated surface reads.
 */
package com.alpha.spendtracker.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * True when the user has turned animations off system-wide ("remove animations" / developer
 * animator scale 0). Callers should collapse their animation duration to 0 rather than skip the
 * animation API, so the final value is still applied.
 *
 * Resolved once per composition: `Settings.Global.getFloat` is a ContentResolver query, and the
 * three chart/hero call sites used to run it on every recomposition — i.e. on every animation
 * frame, on the main thread.
 */
@Composable
fun rememberReduceMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember(resolver) {
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

object MotionDuration {
    const val SHORT = 260
    const val MEDIUM = 480
    const val LONG = 900
    const val NUMBER_ROLL = 1050
    const val CHART_DRAW = 1050
}

/** Smooth decelerating curve for rolling numbers and progress meters. */
val NumberRollEasing = CubicBezierEasing(0.18f, 1f, 0.30f, 1f)

/**
 * Calibrated spring specs for tactile, physically grounded transitions across the app:
 * - [snappy]: chips, toggles, calculator keys, press feedback (no wobble).
 * - [gentle]: cards, bottom sheets, expanded sections (smooth settle).
 * - [bouncy]: celebratory pops, badges, milestone checks (subtle overshoot).
 */
object MotionSpring {
    fun <T> snappy(reduceMotion: Boolean = false): SpringSpec<T> =
        if (reduceMotion) spring(stiffness = Spring.StiffnessHigh, dampingRatio = Spring.DampingRatioNoBouncy)
        else spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium)

    fun <T> gentle(reduceMotion: Boolean = false): SpringSpec<T> =
        if (reduceMotion) spring(stiffness = Spring.StiffnessHigh, dampingRatio = Spring.DampingRatioNoBouncy)
        else spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow)

    fun <T> bouncy(reduceMotion: Boolean = false): SpringSpec<T> =
        if (reduceMotion) spring(stiffness = Spring.StiffnessHigh, dampingRatio = Spring.DampingRatioNoBouncy)
        else spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMediumLow)

    /** Press-squish animation spec that snaps instantly when reduced motion is enabled. */
    fun pressScale(reduceMotion: Boolean) =
        if (reduceMotion) snap<Float>() else spring<Float>(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium)
}

/**
 * Balanced ease-in-out curve: accelerates smoothly out of frame 0 (so no jump occurs if an
 * early frame does layout work) and glides evenly into rest without a front-loaded snap.
 */
val MotionEasing = CubicBezierEasing(0.35f, 0f, 0.25f, 1f)

/** [duration], or 0 when the user has asked for reduced motion. */
fun motionDuration(duration: Int, reduceMotion: Boolean): Int = if (reduceMotion) 0 else duration

/**
 * A tactile "squish" for any tappable [InteractionSource]: 1f at rest, [pressedScale] while the
 * pointer is down. Feed this into `Modifier.scale(...)` or `graphicsLayer { scaleX = ... }` on the
 * same element that owns [interactionSource] so clicks read as physical presses everywhere.
 */
@Composable
fun rememberPressScale(interactionSource: InteractionSource, pressedScale: Float = 0.98f): Float {
    val reduceMotion = rememberReduceMotion()
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) pressedScale else 1f,
        animationSpec = MotionSpring.pressScale(reduceMotion),
        label = "press_scale"
    )
    return scale
}
