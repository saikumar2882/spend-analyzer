package com.alpha.spendtracker.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alpha.spendtracker.R
import com.alpha.spendtracker.ui.theme.MotionDuration
import com.alpha.spendtracker.ui.theme.Radius
import com.alpha.spendtracker.ui.theme.Sizes
import com.alpha.spendtracker.ui.theme.Spacing
import com.alpha.spendtracker.ui.theme.motionDuration
import com.alpha.spendtracker.ui.theme.rememberPressScale
import com.alpha.spendtracker.ui.theme.rememberReduceMotion
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

enum class NotificationType {
    SUCCESS, ERROR, INFO
}

/** Optional trailing action on the banner, e.g. "Undo" after a delete or save. */
data class NotificationAction(val label: String, val onClick: () -> Unit)

/**
 * What the banner overlay in MainContainer is currently showing. A data class rather than a
 * Pair so an [action] can ride along; the lambda inside it also makes each undo-bearing
 * notification a distinct value, which restarts the auto-dismiss timer for back-to-back deletes.
 */
data class BannerNotification(
    val message: String,
    val type: NotificationType = NotificationType.INFO,
    val action: NotificationAction? = null
)

/** How long an undo-bearing banner ("Deleted · Undo", "Saved · Undo") stays up. */
const val UNDO_WINDOW_MS = 5000L

/** How long a plain confirmation / error banner stays up. */
private const val MESSAGE_WINDOW_MS = 3000L

/** Holds the last banner so the exit animation still has something to draw. Not state on purpose. */
private class LastBanner(var value: BannerNotification? = null)

/**
 * The top-of-screen banner, with everything around it: enter/exit animation, auto-dismiss, and
 * dismissal by the user — a tap, a swipe sideways, or a flick up. The banner used to have no
 * gesture at all, so the only way to get rid of it was to wait out its timer.
 *
 * [onDismiss] receives the banner being dismissed; the caller should only clear its state when
 * that is still the one showing, so a dismissal that finishes late never clears a newer banner.
 * The timer pauses while a finger is on the banner, so it can't vanish mid-swipe or mid-read.
 */
@Composable
fun AppNotificationHost(
    notification: BannerNotification?,
    onDismiss: (BannerNotification) -> Unit,
    modifier: Modifier = Modifier
) {
    val last = remember { LastBanner() }
    if (notification != null) last.value = notification
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    var held by remember { mutableStateOf(false) }

    LaunchedEffect(notification, held) {
        if (notification != null && !held) {
            delay(if (notification.action != null) UNDO_WINDOW_MS else MESSAGE_WINDOW_MS)
            currentOnDismiss(notification)
        }
    }

    val reduceMotion = rememberReduceMotion()
    val duration = motionDuration(MotionDuration.SHORT, reduceMotion)
    AnimatedVisibility(
        visible = notification != null,
        enter = slideInVertically(tween(duration)) { -it } + fadeIn(tween(duration)),
        exit = slideOutVertically(tween(duration)) { -it } + fadeOut(tween(duration)),
        modifier = modifier
    ) {
        last.value?.let { shown ->
            SwipeableBanner(
                notification = shown,
                onHeldChange = { held = it },
                onDismiss = { currentOnDismiss(shown) }
            )
        }
    }
}

@Composable
private fun SwipeableBanner(
    notification: BannerNotification,
    onHeldChange: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val offsetX = remember { Animatable(0f) }
    val offsetY = remember { Animatable(0f) }
    var width by remember { mutableStateOf(1f) }
    var height by remember { mutableStateOf(1f) }

    // A new banner always starts centred, even if the previous one was flung off-screen.
    LaunchedEffect(notification) {
        offsetX.snapTo(0f)
        offsetY.snapTo(0f)
    }

    fun dismiss() {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onDismiss()
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .onSizeChanged {
                    width = it.width.toFloat().coerceAtLeast(1f)
                    height = it.height.toFloat().coerceAtLeast(1f)
                }
                // Outside graphicsLayer, so drag positions are not shifted by the translation.
                .pointerInput(notification) {
                    val tracker = VelocityTracker()
                    detectDragGestures(
                        onDragStart = {
                            tracker.resetTracking()
                            onHeldChange(true)
                        },
                        onDragEnd = {
                            onHeldChange(false)
                            val velocity = tracker.calculateVelocity()
                            scope.launch {
                                val x = offsetX.value
                                val y = offsetY.value
                                val sideways = abs(x) > width * 0.35f || abs(velocity.x) > 1200f
                                val upwards = y < -height * 0.5f || velocity.y < -900f
                                when {
                                    sideways && abs(x) >= abs(y) -> {
                                        val target = if (x + velocity.x * 0.05f >= 0f) width * 1.3f else -width * 1.3f
                                        offsetX.animateTo(target, tween(150))
                                        dismiss()
                                    }
                                    upwards -> {
                                        offsetY.animateTo(-height * 2f, tween(150))
                                        dismiss()
                                    }
                                    else -> coroutineScope {
                                        launch { offsetX.animateTo(0f, spring()) }
                                        launch { offsetY.animateTo(0f, spring()) }
                                    }
                                }
                            }
                        },
                        onDragCancel = {
                            onHeldChange(false)
                            scope.launch {
                                launch { offsetX.animateTo(0f, spring()) }
                                launch { offsetY.animateTo(0f, spring()) }
                            }
                        },
                        onDrag = { change, drag ->
                            change.consume()
                            tracker.addPosition(change.uptimeMillis, change.position)
                            scope.launch {
                                offsetX.snapTo(offsetX.value + drag.x)
                                // Up is a dismiss direction; down only gives a little.
                                offsetY.snapTo((offsetY.value + drag.y).coerceIn(-height * 3f, height * 0.15f))
                            }
                        }
                    )
                }
                .graphicsLayer {
                    translationX = offsetX.value
                    translationY = offsetY.value
                    val progress = maxOf(abs(offsetX.value) / width, -offsetY.value / height)
                    alpha = (1f - progress.coerceIn(0f, 1f) * 0.85f)
                }
        ) {
            AppNotification(
                message = notification.message,
                type = notification.type,
                action = notification.action,
                onClick = ::dismiss
            )
        }
    }
}

/**
 * The banner itself: one compact pill — a small tinted icon, the message, and an optional action.
 * No border and no icon chip; the shadow alone lifts it off the screen. Tapping it dismisses it.
 */
@Composable
fun AppNotification(
    message: String,
    type: NotificationType = NotificationType.INFO,
    action: NotificationAction? = null,
    onClick: () -> Unit = {}
) {
    val accent = when (type) {
        NotificationType.SUCCESS -> MaterialTheme.colorScheme.primary
        NotificationType.ERROR -> MaterialTheme.colorScheme.error
        NotificationType.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val icon = when (type) {
        NotificationType.SUCCESS -> Icons.Rounded.CheckCircle
        NotificationType.ERROR -> Icons.Rounded.ErrorOutline
        NotificationType.INFO -> Icons.Rounded.Info
    }
    val dismissLabel = stringResource(R.string.notification_dismiss)
    val interactionSource = remember { MutableInteractionSource() }
    val pressScale = rememberPressScale(interactionSource)

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = Modifier
            .scale(pressScale)
            .semantics {
                liveRegion = LiveRegionMode.Polite
                customActions = listOf(CustomAccessibilityAction(dismissLabel) { onClick(); true })
            },
        shape = RoundedCornerShape(Radius.xl),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 6.dp
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = Sizes.minTouchTarget)
                .padding(
                    start = Spacing.lg,
                    end = if (action != null) Spacing.xs else Spacing.lg,
                    top = Spacing.xs,
                    bottom = Spacing.xs
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (action != null) {
                TextButton(
                    onClick = action.onClick,
                    contentPadding = PaddingValues(horizontal = Spacing.md),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text(
                        text = action.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
