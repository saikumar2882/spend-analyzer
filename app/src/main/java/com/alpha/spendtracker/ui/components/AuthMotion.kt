package com.alpha.spendtracker.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.annotation.RawRes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.airbnb.lottie.LottieComposition
import com.airbnb.lottie.LottieCompositionFactory
import com.airbnb.lottie.LottieProperty
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.LottieDynamicProperties
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import com.airbnb.lottie.compose.rememberLottieDynamicProperties
import com.airbnb.lottie.compose.rememberLottieDynamicProperty
import com.alpha.spendtracker.R
import com.alpha.spendtracker.ui.theme.BrandGradientEnd
import com.alpha.spendtracker.ui.theme.BrandGradientStart
import com.alpha.spendtracker.ui.theme.MotionDuration
import com.alpha.spendtracker.ui.theme.MyApplicationTheme
import com.alpha.spendtracker.ui.theme.Spacing
import com.alpha.spendtracker.ui.theme.ThemePreference
import com.alpha.spendtracker.ui.theme.isAppInDarkTheme
import com.alpha.spendtracker.ui.theme.rememberReduceMotion
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Whether the opening animation of the sign-in / register screens has already run this session.
 *
 * It is hoisted into `MainContainer` (as saveable state) rather than kept in the screens because
 * switching Sign In <-> Register, rotating the phone and signing out all rebuild the auth screens,
 * and replaying the intro each time would turn a greeting into a nag.
 */
@Stable
class AuthIntro(val played: Boolean, val markPlayed: () -> Unit)

val LocalAuthIntro = compositionLocalOf { AuthIntro(played = false, markPlayed = {}) }

@Composable
fun ProvideAuthIntro(played: Boolean, markPlayed: () -> Unit, content: @Composable () -> Unit) {
    val onPlayed by rememberUpdatedState(markPlayed)
    val intro = remember(played) { AuthIntro(played, { onPlayed() }) }
    CompositionLocalProvider(LocalAuthIntro provides intro, content = content)
}

/**
 * Adapts the neutral card surfaces, hairline borders, and orbital tracks inside the Python-generated
 * Lottie assets so they match Light, Dark, OLED, and Wallpaper themes seamlessly.
 */
@Composable
private fun rememberBrandLottieDynamicProperties(): LottieDynamicProperties {
    val isDark = isAppInDarkTheme
    val cardBody = if (isDark) Color(0xFF161A28) else MaterialTheme.colorScheme.surfaceContainerLowest
    val secondaryCard = if (isDark) Color(0xFF1F2336) else MaterialTheme.colorScheme.surfaceContainerHighest
    val cardBorder = if (isDark) Color(0xFF2E3350) else MaterialTheme.colorScheme.outlineVariant
    val track = if (isDark) Color(0xFF3A3F5C) else MaterialTheme.colorScheme.outlineVariant
    return rememberLottieDynamicProperties(
        rememberLottieDynamicProperty(LottieProperty.COLOR, cardBody.toArgb(), "**", "CardBody"),
        rememberLottieDynamicProperty(LottieProperty.COLOR, secondaryCard.toArgb(), "**", "SecondaryCard"),
        rememberLottieDynamicProperty(LottieProperty.COLOR, cardBorder.toArgb(), "**", "CardBorder"),
        rememberLottieDynamicProperty(LottieProperty.COLOR, track.toArgb(), "**", "Track")
    )
}

@Composable
private fun rememberBrandComposition(@RawRes resId: Int): LottieComposition? {
    val isPreview = LocalInspectionMode.current
    if (isPreview) {
        val context = LocalContext.current
        return remember(resId) {
            LottieCompositionFactory.fromRawResSync(context, resId).value
        }
    }
    val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(resId))
    return composition
}

/**
 * Kinetic vector brand reveal (`res/raw/anim_app_launch.json`). Plays once when [playIntro] is true,
 * otherwise rests on its final balanced frame.
 */
@Composable
fun BrandMark(
    playIntro: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 180.dp,
    speed: Float = 1.1f,
    previewProgress: Float? = null
) {
    val reduceMotion = rememberReduceMotion()
    val shouldAnimate = playIntro && !reduceMotion && previewProgress == null
    val composition = rememberBrandComposition(R.raw.anim_app_launch)
    val dynamicProperties = rememberBrandLottieDynamicProperties()
    val progress by animateLottieCompositionAsState(
        composition = composition,
        isPlaying = shouldAnimate,
        iterations = 1,
        speed = speed
    )
    val resolvedProgress = previewProgress ?: if (shouldAnimate) progress else 1f

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        LottieAnimation(
            composition = composition,
            progress = { resolvedProgress },
            dynamicProperties = dynamicProperties,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
    }
}

/**
 * Explicit status shown inside the auth action area while a sign-in, sign-up, Google sign-in,
 * or email verification check is running.
 */
@Immutable
sealed interface AuthStatus {
    data object Idle : AuthStatus
    data class Working(val title: String, val subtitle: String) : AuthStatus
    data class Success(val title: String, val subtitle: String) : AuthStatus

    val isBusy: Boolean
        get() = this !is Idle
}

/**
 * Living fintech hero graphic for the Sign In and Register screens (`res/raw/anim_auth_hero.json`).
 * Replaces the static app icon with a layered floating card, rhythmic telemetry bars, shimmering
 * curve, orbiting depth nodes, floating coin, and trust badge. Reacts gently when switching between
 * Sign In and Sign Up ([isRegister]) and breathes with an ambient glow while verifying ([isBusy]).
 */
@Composable
fun AuthHeroGraphic(
    playIntro: Boolean,
    modifier: Modifier = Modifier,
    width: Dp = 280.dp,
    height: Dp = 200.dp,
    isRegister: Boolean = false,
    isBusy: Boolean = false,
    previewProgress: Float? = null
) {
    val reduceMotion = rememberReduceMotion()
    val animateEntrance = playIntro && !reduceMotion && previewProgress == null
    val composition = rememberBrandComposition(R.raw.anim_auth_hero)
    val dynamicProperties = rememberBrandLottieDynamicProperties()
    val loopProgress by animateLottieCompositionAsState(
        composition = composition,
        isPlaying = !reduceMotion && previewProgress == null,
        iterations = LottieConstants.IterateForever,
        speed = if (isBusy) 1.35f else 1f
    )

    val entrance = remember { Animatable(if (animateEntrance) 0f else 1f) }
    LaunchedEffect(animateEntrance) {
        if (!animateEntrance) return@LaunchedEffect
        entrance.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessLow)
        )
    }

    // Gentle eased pulse & tilt when switching between Sign In and Sign Up so the persistent hero
    // drifts smoothly with the form transition below without ever snapping or resetting its Lottie.
    val modePulse = remember { Animatable(0f) }
    val modeTilt = remember { Animatable(0f) }
    val firstModeRender = remember { booleanArrayOf(true) }
    LaunchedEffect(isRegister, reduceMotion) {
        if (firstModeRender[0]) {
            firstModeRender[0] = false
            return@LaunchedEffect
        }
        if (reduceMotion) return@LaunchedEffect
        val settleEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
        val tiltTarget = if (isRegister) 1.5f else -1.5f
        coroutineScope {
            launch {
                modePulse.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
                modePulse.animateTo(0f, tween(520, easing = settleEasing))
            }
            launch {
                modeTilt.animateTo(tiltTarget, tween(240, easing = FastOutSlowInEasing))
                modeTilt.animateTo(0f, tween(560, easing = settleEasing))
            }
        }
    }

    // Ambient breathing halo while signing in / verifying credentials.
    val infinite = rememberInfiniteTransition(label = "hero_busy_pulse")
    val busyBreath by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hero_breath"
    )
    val busyScale by animateFloatAsState(
        targetValue = if (isBusy && !reduceMotion) 1.04f + 0.02f * busyBreath else 1f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessLow),
        label = "hero_busy_scale"
    )
    val glowColor by animateColorAsState(
        targetValue = if (isRegister) BrandGradientEnd else MaterialTheme.colorScheme.primary,
        animationSpec = tween(if (reduceMotion) 0 else 700, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)),
        label = "hero_glow_color"
    )
    val glowAlpha by animateFloatAsState(
        targetValue = when {
            isBusy && !reduceMotion -> 0.22f + 0.10f * busyBreath
            isBusy -> 0.22f
            isAppInDarkTheme -> 0.14f
            else -> 0.09f
        },
        animationSpec = tween(if (reduceMotion) 0 else MotionDuration.SHORT),
        label = "hero_glow_alpha"
    )

    val resolvedProgress = previewProgress ?: if (reduceMotion) 0.35f else loopProgress

    Box(
        modifier = modifier
            .size(width = width, height = height)
            .drawBehind {
                val radius = size.minDimension * if (isBusy) 0.88f else 0.76f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            glowColor.copy(alpha = glowAlpha),
                            glowColor.copy(alpha = glowAlpha * 0.35f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = radius
                    ),
                    radius = radius,
                    center = center
                )
            }
            .graphicsLayer {
                val p = entrance.value
                val pulseShrink = 1f - 0.035f * modePulse.value
                val scale = (0.86f + 0.14f * p) * pulseShrink * busyScale
                scaleX = scale
                scaleY = scale
                rotationZ = modeTilt.value
                alpha = (p * 1.4f).coerceIn(0f, 1f)
                translationY = (1f - p) * 18.dp.toPx() - (if (isBusy && !reduceMotion) 3.dp.toPx() else 0f)
            },
        contentAlignment = Alignment.Center
    ) {
        LottieAnimation(
            composition = composition,
            progress = { resolvedProgress },
            dynamicProperties = dynamicProperties,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
    }
}

/**
 * Animated progress capsule shown from the moment the user taps Sign In, Sign Up, or Continue with
 * Google until verification finishes. Displays a sweeping sheen, morphing spinner/check badge, and
 * vertically rolling phase labels.
 */
@Composable
fun AuthProgressCapsule(
    status: AuthStatus,
    modifier: Modifier = Modifier
) {
    val reduceMotion = rememberReduceMotion()
    val isSuccess = status is AuthStatus.Success
    val title = when (status) {
        is AuthStatus.Working -> status.title
        is AuthStatus.Success -> status.title
        AuthStatus.Idle -> ""
    }
    val subtitle = when (status) {
        is AuthStatus.Working -> status.subtitle
        is AuthStatus.Success -> status.subtitle
        AuthStatus.Idle -> ""
    }

    val infinite = rememberInfiniteTransition(label = "auth_capsule_shimmer")
    val shimmerX by infinite.animateFloat(
        initialValue = -0.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "auth_shimmer_x"
    )
    val accentColor by animateColorAsState(
        targetValue = if (isSuccess) Color(0xFF10B981) else MaterialTheme.colorScheme.primary,
        animationSpec = tween(if (reduceMotion) 0 else 280),
        label = "auth_capsule_accent"
    )
    val containerColor by animateColorAsState(
        targetValue = accentColor.copy(alpha = if (isAppInDarkTheme) 0.16f else 0.10f),
        animationSpec = tween(if (reduceMotion) 0 else 280),
        label = "auth_capsule_bg"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 66.dp),
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    if (!reduceMotion && !isSuccess) {
                        val bandWidth = size.width * 0.45f
                        val startX = shimmerX * size.width - bandWidth / 2f
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    accentColor.copy(alpha = 0.12f),
                                    Color.Transparent
                                ),
                                startX = startX,
                                endX = startX + bandWidth
                            )
                        )
                    }
                }
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedContent(
                            targetState = isSuccess,
                            transitionSpec = {
                                (fadeIn(tween(200)) + scaleIn(
                                    initialScale = 0.6f,
                                    animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium)
                                )) togetherWith fadeOut(tween(120))
                            },
                            label = "auth_badge_morph"
                        ) { done ->
                            if (done) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(22.dp)
                                )
                            } else {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.4.dp,
                                    color = accentColor
                                )
                            }
                        }
                    }

                    AnimatedContent(
                        targetState = title to subtitle,
                        transitionSpec = {
                            if (reduceMotion) {
                                fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                            } else {
                                (slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it / 2 } +
                                    fadeIn(tween(220))) togetherWith
                                    (slideOutVertically(tween(180, easing = FastOutSlowInEasing)) { -it / 2 } +
                                        fadeOut(tween(150)))
                            }
                        },
                        label = "auth_status_text",
                        modifier = Modifier.weight(1f)
                    ) { (t, s) ->
                        Column {
                            Text(
                                text = t,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            if (s.isNotBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = s,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Bottom progress sheen bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(accentColor.copy(alpha = 0.14f))
                        .drawBehind {
                            if (isSuccess || reduceMotion) {
                                drawRect(color = accentColor)
                            } else {
                                val seg = size.width * 0.36f
                                val start = shimmerX * size.width - seg / 2f
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(Color.Transparent, accentColor, Color.Transparent),
                                        startX = start,
                                        endX = start + seg
                                    )
                                )
                            }
                        }
                )
            }
        }
    }
}

/**
 * Animated inline status pill shown inside [EmailVerificationDialog] while checking verification
 * status or resending the verification link.
 */
@Composable
fun AuthVerificationStatusPill(
    message: String,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = accent.copy(alpha = if (isAppInDarkTheme) 0.18f else 0.10f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = accent
            )
            Text(
                text = message,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/**
 * Triggers a crisp damped horizontal shake whenever [trigger] increments above 0 (used for
 * validation and sign-in errors). Collapses cleanly when reduced motion is enabled.
 */
fun Modifier.authShakeOnError(trigger: Int): Modifier = composed {
    val reduceMotion = rememberReduceMotion()
    val density = LocalDensity.current
    val offsetX = remember { Animatable(0f) }

    LaunchedEffect(trigger, reduceMotion) {
        if (trigger <= 0 || reduceMotion) {
            offsetX.snapTo(0f)
            return@LaunchedEffect
        }
        val amp = with(density) { 10.dp.toPx() }
        val steps = listOf(-1f, 1f, -0.7f, 0.7f, -0.35f, 0.35f, 0f)
        for (factor in steps) {
            offsetX.animateTo(
                targetValue = factor * amp,
                animationSpec = tween(durationMillis = 46, easing = FastOutSlowInEasing)
            )
        }
    }

    graphicsLayer { translationX = offsetX.value }
}

/**
 * Full-screen kinetic opening shown once on cold app start. Plays the Spendly launch animation
 * alongside the wordmark, then lifts smoothly away. Tapping anywhere skips immediately, and when
 * reduced motion is enabled nothing is drawn and [onFinished] fires right away.
 */
@Composable
fun AppLaunchReveal(onFinished: () -> Unit) {
    val reduceMotion = rememberReduceMotion()
    val onDone by rememberUpdatedState(onFinished)
    if (reduceMotion) {
        LaunchedEffect(Unit) { onDone() }
        return
    }

    val isDark = isAppInDarkTheme
    val textEnter = remember { Animatable(0f) }
    val exit = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        delay(280)
        textEnter.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
        delay(680)
        exit.animateTo(1f, tween(340, easing = FastOutSlowInEasing))
        onDone()
    }

    val bg = MaterialTheme.colorScheme.background
    val glowAlpha = if (isDark) 0.18f else 0.10f
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = 1f - exit.value }
            .background(bg)
            .drawBehind {
                val center = Offset(size.width / 2f, size.height * 0.44f)
                val radius = size.minDimension * 0.72f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            BrandGradientStart.copy(alpha = glowAlpha),
                            BrandGradientEnd.copy(alpha = glowAlpha * 0.4f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = radius
                    ),
                    radius = radius,
                    center = center
                )
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { onDone() }
            )
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                val lift = 1f + 0.05f * exit.value
                scaleX = lift
                scaleY = lift
                translationY = -exit.value * 14.dp.toPx()
            }
        ) {
            BrandMark(playIntro = true, size = 216.dp, speed = 1.15f)
            Spacer(Modifier.height(Spacing.sm))
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.displaySmall.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp
                ),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.graphicsLayer {
                    val p = textEnter.value
                    alpha = p
                    translationY = (1f - p) * 16.dp.toPx()
                }
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Track. Save. Thrive.",
                style = MaterialTheme.typography.bodyMedium.copy(letterSpacing = 0.8.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.graphicsLayer {
                    val p = textEnter.value
                    alpha = p
                    translationY = (1f - p) * 12.dp.toPx()
                }
            )
        }
    }
}

/**
 * Fades and lifts [content] into place [step] beats after the screen appears (one beat = 70 ms).
 * With [play] false it is a plain pass-through column, so it costs nothing on later visits.
 */
@Composable
fun CascadeIn(
    step: Int,
    play: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val reduceMotion = rememberReduceMotion()
    val animate = play && !reduceMotion
    val progress = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(animate) {
        if (!animate) return@LaunchedEffect
        delay(step * 70L)
        progress.animateTo(1f, tween(MotionDuration.MEDIUM, easing = FastOutSlowInEasing))
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                val p = progress.value
                alpha = p
                translationY = (1f - p) * 16.dp.toPx()
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content
    )
}

/**
 * The moment right after signing in or verifying email: plays the celebratory Lottie checkmark
 * burst (`res/raw/anim_verify_success.json`) over the greeting, then fades away onto the
 * dashboard. Fires [onFinished] immediately when animations are off.
 *
 * It opens with the greeting already in place, because [WelcomeGreetingLead] has faded it in
 * during the auth screen's exit. Composing the Dashboard behind this overlay stalls the main thread
 * for a few hundred ms on slower phones; that way the stall freezes on the greeting instead of an
 * empty screen.
 */
@Composable
fun WelcomeReveal(name: String?, onFinished: () -> Unit) {
    val reduceMotion = rememberReduceMotion()
    val onDone by rememberUpdatedState(onFinished)
    if (reduceMotion) {
        LaunchedEffect(Unit) { onDone() }
        return
    }

    val exit = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(WELCOME_HOLD_MS)
        exit.animateTo(1f, tween(340, easing = LinearEasing))
        onDone()
    }

    WelcomeLayout(
        name = name,
        modifier = Modifier
            .graphicsLayer { alpha = 1f - exit.value }
            .background(MaterialTheme.colorScheme.background),
        contentModifier = Modifier.graphicsLayer {
            val grow = 1f + 0.06f * exit.value
            scaleX = grow
            scaleY = grow
        },
        mark = { VerifySuccessMark(size = WELCOME_MARK_SIZE) }
    )
}

/**
 * The greeting fading and rising in while the auth screen zooms away, at exactly the spot
 * [WelcomeReveal] draws it, so the hand-off between the two is invisible. [progress] is the auth
 * exit's progress (0 to 1); the greeting arrives over its second half.
 */
@Composable
fun WelcomeGreetingLead(name: String?, progress: () -> Float) {
    WelcomeLayout(
        name = name,
        modifier = Modifier,
        textModifier = Modifier.graphicsLayer {
            val p = ((progress() - 0.4f) / 0.6f).coerceIn(0f, 1f)
            alpha = p
            translationY = (1f - p) * 14.dp.toPx()
        },
        mark = { Spacer(Modifier.size(WELCOME_MARK_SIZE)) }
    )
}

@Composable
private fun WelcomeLayout(
    name: String?,
    modifier: Modifier,
    contentModifier: Modifier = Modifier,
    textModifier: Modifier = Modifier,
    mark: @Composable () -> Unit
) {
    val greeting = if (name.isNullOrBlank()) {
        stringResource(R.string.auth_welcome)
    } else {
        stringResource(R.string.auth_welcome_named, name)
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = contentModifier) {
            mark()
            Spacer(Modifier.height(Spacing.md))
            Text(
                text = greeting,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = textModifier
            )
        }
    }
}

private val WELCOME_MARK_SIZE = 168.dp
private const val WELCOME_HOLD_MS = 1280L

/**
 * Celebratory one-shot checkmark burst (`res/raw/anim_verify_success.json`).
 */
@Composable
fun VerifySuccessMark(
    modifier: Modifier = Modifier,
    size: Dp = 132.dp,
    previewProgress: Float? = null
) {
    val reduceMotion = rememberReduceMotion()
    val composition = rememberBrandComposition(R.raw.anim_verify_success)
    val progress by animateLottieCompositionAsState(
        composition = composition,
        isPlaying = !reduceMotion && previewProgress == null,
        iterations = 1,
        speed = 1.05f
    )
    val resolvedProgress = previewProgress ?: if (reduceMotion) 1f else progress

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        LottieAnimation(
            composition = composition,
            progress = { resolvedProgress },
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
    }
}

/**
 * Animated header graphic for the "Verify your email" dialog. Loops the bespoke envelope / rising
 * letter / paper-plane / radar animation (`res/raw/anim_email_verify.json`) while waiting, and
 * cross-fades cleanly into [VerifySuccessMark] once [verified] becomes true.
 */
@Composable
fun WaitingMailMark(
    modifier: Modifier = Modifier,
    verified: Boolean = false,
    size: Dp = 132.dp,
    previewProgress: Float? = null
) {
    val reduceMotion = rememberReduceMotion()
    val dynamicProperties = rememberBrandLottieDynamicProperties()

    AnimatedContent(
        targetState = verified,
        transitionSpec = {
            (fadeIn(tween(240)) + scaleIn(initialScale = 0.8f, animationSpec = tween(280))) togetherWith
                fadeOut(tween(160))
        },
        label = "verify_mark_switch",
        modifier = modifier.size(size)
    ) { isVerified ->
        if (isVerified) {
            VerifySuccessMark(size = size, previewProgress = previewProgress)
        } else {
            val composition = rememberBrandComposition(R.raw.anim_email_verify)
            val progress by animateLottieCompositionAsState(
                composition = composition,
                isPlaying = !reduceMotion && previewProgress == null,
                iterations = LottieConstants.IterateForever
            )
            val resolvedProgress = previewProgress ?: if (reduceMotion) 0.45f else progress
            LottieAnimation(
                composition = composition,
                progress = { resolvedProgress },
                dynamicProperties = dynamicProperties,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

// ============================================================================
// Previews (static frame snapshots for visual verification)
// ============================================================================

@Preview(name = "Launch Reveal (Dark)")
@Composable
private fun BrandMarkDarkPreview() {
    MyApplicationTheme(themePreference = ThemePreference.DARK) {
        Box(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.background)
                .size(260.dp),
            contentAlignment = Alignment.Center
        ) {
            BrandMark(playIntro = false, size = 220.dp, previewProgress = 0.56f)
        }
    }
}

@Preview(name = "Launch Reveal (Light)")
@Composable
private fun BrandMarkLightPreview() {
    MyApplicationTheme(themePreference = ThemePreference.LIGHT) {
        Box(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.background)
                .size(260.dp),
            contentAlignment = Alignment.Center
        ) {
            BrandMark(playIntro = false, size = 220.dp, previewProgress = 0.56f)
        }
    }
}

@Preview(name = "Auth Hero (Dark)")
@Composable
private fun AuthHeroDarkPreview() {
    MyApplicationTheme(themePreference = ThemePreference.DARK) {
        Box(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.background)
                .size(width = 320.dp, height = 220.dp),
            contentAlignment = Alignment.Center
        ) {
            AuthHeroGraphic(playIntro = false, previewProgress = 0.35f)
        }
    }
}

@Preview(name = "Auth Hero (Light)")
@Composable
private fun AuthHeroLightPreview() {
    MyApplicationTheme(themePreference = ThemePreference.LIGHT) {
        Box(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.background)
                .size(width = 320.dp, height = 220.dp),
            contentAlignment = Alignment.Center
        ) {
            AuthHeroGraphic(playIntro = false, previewProgress = 0.35f)
        }
    }
}

@Preview(name = "Email Verify (Dark)")
@Composable
private fun WaitingMailDarkPreview() {
    MyApplicationTheme(themePreference = ThemePreference.DARK) {
        Box(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .size(160.dp),
            contentAlignment = Alignment.Center
        ) {
            WaitingMailMark(verified = false, previewProgress = 0.42f)
        }
    }
}

@Preview(name = "Verify Success (Dark)")
@Composable
private fun VerifySuccessDarkPreview() {
    MyApplicationTheme(themePreference = ThemePreference.DARK) {
        Box(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .size(160.dp),
            contentAlignment = Alignment.Center
        ) {
            WaitingMailMark(verified = true, previewProgress = 0.48f)
        }
    }
}
