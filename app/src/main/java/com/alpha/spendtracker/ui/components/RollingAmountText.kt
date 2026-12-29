package com.alpha.spendtracker.ui.components

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alpha.spendtracker.ui.theme.MotionDuration
import com.alpha.spendtracker.ui.theme.MotionEasing
import com.alpha.spendtracker.ui.theme.motionDuration
import com.alpha.spendtracker.ui.theme.rememberReduceMotion
import kotlin.math.abs

/**
 * Discreet / privacy mode flag propagated from the root composition.
 * When `true`, monetary amounts across the app mask or softly blur themselves so totals stay
 * private when opening the app in public.
 */
val LocalPrivacyMode = staticCompositionLocalOf { false }

@Composable
fun ProvidePrivacyMode(enabled: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalPrivacyMode provides enabled, content = content)
}

/**
 * Blurs sensitive content on API 31+ when privacy mode is active; callers that need strict
 * obfuscation on older Android versions should prefer masking text with [maskAmountText].
 */
fun Modifier.privacyBlur(enabled: Boolean): Modifier =
    if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        this.blur(10.dp)
    } else {
        this
    }

/** Replaces every digit with a bullet while keeping the currency symbol and separators intact. */
fun maskAmountText(text: String): String = buildString(text.length) {
    var seenDigit = false
    for (ch in text) {
        if (ch.isDigit()) {
            append('•')
            seenDigit = true
        } else if (seenDigit && (ch == ',' || ch == '.')) {
            // Keep hidden length ambiguous rather than leaking digit magnitude.
        } else {
            append(ch)
        }
    }
}.let { masked ->
    // Collapse consecutive bullets to a fixed 4 dots so magnitude isn't leaked by width.
    masked.replace(Regex("•+"), "••••")
}

/**
 * Currency text with a smooth numeric count-up transition (no per-digit odometer wheel) and
 * automatic discreet-mode masking when [LocalPrivacyMode] is enabled.
 */
@Composable
fun RollingAmountText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    privacyHidden: Boolean = LocalPrivacyMode.current,
    numericValue: Double? = null,
    durationMillis: Int = MotionDuration.LONG,
    maxLines: Int = 1,
    overflow: TextOverflow = TextOverflow.Ellipsis
) {
    val reduceMotion = rememberReduceMotion()
    val prefix = remember(text) {
        text.takeWhile { !it.isDigit() }
    }
    val targetFloat = numericValue?.toFloat() ?: 0f
    val animatedFloat by animateFloatAsState(
        targetValue = targetFloat,
        animationSpec = tween(motionDuration(durationMillis, reduceMotion)),
        label = "amount_countup"
    )

    val displayText = when {
        privacyHidden -> maskAmountText(text)
        reduceMotion || numericValue == null -> text
        abs(animatedFloat - targetFloat) < 0.5f -> text
        else -> "$prefix${formatCurrencyRounded(animatedFloat.toDouble())}"
    }

    if (privacyHidden) {
        AnimatedContent(
            targetState = displayText,
            transitionSpec = {
                fadeIn(tween(motionDuration(MotionDuration.SHORT, reduceMotion), easing = MotionEasing)) togetherWith
                    fadeOut(tween(motionDuration(MotionDuration.SHORT, reduceMotion), easing = MotionEasing))
            },
            label = "amount_privacy_swap",
            modifier = modifier.semantics { contentDescription = "Hidden amount" }
        ) { target ->
            Text(
                text = target,
                style = style,
                color = color,
                maxLines = maxLines,
                overflow = overflow
            )
        }
    } else {
        Text(
            text = displayText,
            modifier = modifier,
            style = style,
            color = color,
            maxLines = maxLines,
            overflow = overflow
        )
    }
}
