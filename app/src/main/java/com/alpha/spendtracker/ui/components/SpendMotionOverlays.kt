package com.alpha.spendtracker.ui.components

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import androidx.annotation.RawRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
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
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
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
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieAnimatable
import com.airbnb.lottie.compose.rememberLottieComposition
import com.airbnb.lottie.compose.rememberLottieDynamicProperties
import com.airbnb.lottie.compose.rememberLottieDynamicProperty
import com.alpha.spendtracker.R
import com.alpha.spendtracker.ui.theme.MyApplicationTheme
import com.alpha.spendtracker.ui.theme.Spacing
import com.alpha.spendtracker.ui.theme.ThemePreference
import com.alpha.spendtracker.ui.theme.isAppInDarkTheme
import com.alpha.spendtracker.ui.theme.rememberReduceMotion
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.time.Duration.Companion.milliseconds

/**
 * Payload for the GPay / Paytm-style confirmation overlay shown after logging a spend,
 * confirming an AI batch, or marking a recurring bill paid.
 */
@Immutable
data class SpendSavedEvent(
    val id: Long,
    val title: String,
    val amountText: String? = null,
    val subtitle: String? = null,
    val onUndo: (() -> Unit)? = null
)

/**
 * Low-latency sound player for the spend confirmation chime (`res/raw/sound_spend_saved.wav`).
 * Automatically stays silent when the device ringer is in silent or vibrate mode.
 */
class SpendSoundPlayer internal constructor(
    context: Context,
    enabled: Boolean = true
) {
    private val audioManager = if (enabled) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    } else {
        null
    }
    private val soundPool: SoundPool? = if (enabled) {
        runCatching {
            SoundPool.Builder()
                .setMaxStreams(2)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .build()
        }.getOrNull()
    } else {
        null
    }

    @Volatile
    private var loaded = false
    @Volatile
    private var pendingPlay = false
    private val soundId: Int = soundPool?.let { pool ->
        pool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0 && sampleId != 0) {
                loaded = true
                if (pendingPlay) {
                    pendingPlay = false
                    playInternal(pool, sampleId)
                }
            }
        }
        runCatching { pool.load(context, R.raw.sound_spend_saved, 1) }.getOrDefault(0)
    } ?: 0

    fun playSpendSaved() {
        val pool = soundPool ?: return
        if (soundId == 0) return
        if (audioManager?.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        if (!loaded) {
            pendingPlay = true
            return
        }
        playInternal(pool, soundId)
    }

    private fun playInternal(pool: SoundPool, id: Int) {
        if (audioManager?.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        runCatching {
            pool.play(id, 0.88f, 0.88f, 1, 0, 1f)
        }
    }

    fun release() {
        pendingPlay = false
        runCatching { soundPool?.release() }
    }
}

@Composable
fun rememberSpendSoundPlayer(): SpendSoundPlayer {
    val context = LocalContext.current.applicationContext
    val isPreview = LocalInspectionMode.current
    val player = remember(context, isPreview) {
        SpendSoundPlayer(context = context, enabled = !isPreview)
    }
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    return player
}

@Composable
private fun rememberMotionComposition(@RawRes resId: Int): LottieComposition? {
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
 * Celebratory GPay / Paytm-style full-screen confirmation card backed by
 * `res/raw/anim_spend_saved.json`. Tap anywhere to dismiss early; auto-dismisses once the
 * moment settles while preserving the Undo affordance right inside the card.
 */
@Composable
fun SpendSavedOverlay(
    event: SpendSavedEvent?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    previewProgress: Float? = null
) {
    val reduceMotion = rememberReduceMotion()
    val onDone by rememberUpdatedState(onDismiss)

    // Preload the Lottie composition above AnimatedVisibility so frame 0 renders instantly
    // with zero blank flash on the very first spend save.
    val preloadedComposition = rememberMotionComposition(R.raw.anim_spend_saved)
    val lottieAnimatable = rememberLottieAnimatable()

    // Keep the last event around while the overlay fades out so text never blinks blank on exit.
    var displayedEvent by remember { mutableStateOf(event) }
    if (event != null) {
        displayedEvent = event
    }

    LaunchedEffect(event?.id, preloadedComposition) {
        if (event == null || previewProgress != null) return@LaunchedEffect
        val comp = preloadedComposition ?: return@LaunchedEffect
        lottieAnimatable.snapTo(comp, 0f)
        lottieAnimatable.animate(
            composition = comp,
            iterations = 1,
            speed = SPEND_SAVED_LOTTIE_SPEED,
            continueFromPreviousAnimate = false
        )
    }

    LaunchedEffect(event?.id) {
        if (event == null || previewProgress != null) return@LaunchedEffect
        delay((if (event.onUndo != null) SPEND_SAVED_HOLD_UNDO_MS else SPEND_SAVED_HOLD_MS).milliseconds)
        onDone()
    }

    AnimatedVisibility(
        visible = event != null && !reduceMotion,
        enter = fadeIn(tween(280, easing = FastOutSlowInEasing)),
        exit = fadeOut(tween(320, easing = FastOutSlowInEasing)),
        modifier = modifier.fillMaxSize()
    ) {
        val activeEvent = displayedEvent ?: return@AnimatedVisibility
        val isDark = isAppInDarkTheme
        val scrimAlpha = if (isDark) 0.58f else 0.36f
        val privacyHidden = LocalPrivacyMode.current
        val displayAmount = activeEvent.amountText?.let {
            if (privacyHidden) maskAmountText(it) else it
        }

        val resolvedProgress = previewProgress ?: lottieAnimatable.progress

        val textEnter = remember(activeEvent.id) {
            Animatable(if (previewProgress != null) 1f else 0f)
        }
        LaunchedEffect(activeEvent.id) {
            if (previewProgress != null) return@LaunchedEffect
            delay(160.milliseconds)
            textEnter.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
            )
        }

        val primary = MaterialTheme.colorScheme.primary
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = scrimAlpha))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { onDone() }
                ),
            contentAlignment = Alignment.Center
        ) {
            val cardShape = RoundedCornerShape(28.dp)
            Surface(
                modifier = Modifier
                    .padding(horizontal = Spacing.xl)
                    .widthIn(min = 264.dp, max = 336.dp)
                    .animateEnterExit(
                        enter = scaleIn(
                            initialScale = 0.86f,
                            animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
                        ),
                        exit = scaleOut(
                            targetScale = 0.95f,
                            animationSpec = tween(260, easing = FastOutSlowInEasing)
                        )
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onDone() }
                    ),
                shape = cardShape,
                color = if (isDark) Color(0xFF151926) else MaterialTheme.colorScheme.surfaceContainerLowest,
                tonalElevation = 8.dp,
                shadowElevation = 20.dp,
                border = BorderStroke(
                    1.dp,
                    if (isDark) Color.White.copy(alpha = 0.08f)
                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .drawBehind {
                            val center = Offset(size.width / 2f, size.height * 0.30f)
                            val radius = size.minDimension * 0.62f
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        primary.copy(alpha = if (isDark) 0.10f else 0.06f),
                                        Color.Transparent
                                    ),
                                    center = center,
                                    radius = radius
                                ),
                                radius = radius,
                                center = center
                            )
                        }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.lg, vertical = Spacing.lg),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        LottieAnimation(
                            composition = preloadedComposition,
                            progress = { resolvedProgress },
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(168.dp)
                        )

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.graphicsLayer {
                                val p = textEnter.value
                                alpha = p.coerceIn(0f, 1f)
                                translationY = (1f - p) * 14.dp.toPx()
                            }
                        ) {
                            if (!displayAmount.isNullOrBlank()) {
                                Text(
                                    text = displayAmount,
                                    style = MaterialTheme.typography.headlineLarge.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = (-0.5).sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                            }

                            Text(
                                text = activeEvent.title,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )

                            if (!activeEvent.subtitle.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = activeEvent.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }

                            if (activeEvent.onUndo != null) {
                                Spacer(modifier = Modifier.height(Spacing.sm))
                                TextButton(
                                    onClick = {
                                        val undo = activeEvent.onUndo
                                        onDone()
                                        undo.invoke()
                                    }
                                ) {
                                    Text(
                                        text = stringResource(R.string.undo),
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Signature looping orbital loading indicator (`res/raw/anim_loading.json`) with theme-aware
 * track tinting and optional helper label.
 */
@Composable
fun BrandLoadingIndicator(
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    label: String? = null,
    previewProgress: Float? = null
) {
    val reduceMotion = rememberReduceMotion()
    val isDark = isAppInDarkTheme
    val trackColor = if (isDark) Color(0xFF3A3F5C) else MaterialTheme.colorScheme.outlineVariant
    val dynamicProperties = rememberLottieDynamicProperties(
        rememberLottieDynamicProperty(LottieProperty.COLOR, trackColor.toArgb(), "**", "Track")
    )
    val composition = rememberMotionComposition(R.raw.anim_loading)
    val loopProgress by animateLottieCompositionAsState(
        composition = composition,
        isPlaying = !reduceMotion && previewProgress == null,
        iterations = LottieConstants.IterateForever
    )
    val resolvedProgress = previewProgress ?: if (reduceMotion) 0.28f else loopProgress

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        LottieAnimation(
            composition = composition,
            progress = { resolvedProgress },
            dynamicProperties = dynamicProperties,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(size)
        )
        if (!label.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(Spacing.sm))
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * Google Assistant / Gemini-style multi-layered harmonic wave.
 *
 * - Pass a live microphone [amplitude] (`0f..1f`) and optional [pitch] (`0f..1f`) while recording
 *   speech: silence settles to a completely still flat hairline (zero fake waves), volume drives
 *   wave height and glow, and pitch modulates wave frequency and ripple speed.
 * - Pass `amplitude = null` while AI is analyzing for a calm autonomous thinking wave.
 * - Set [isActive] to `false` to settle smoothly into a quiet hairline baseline.
 */
@Composable
fun VoiceFluidWave(
    modifier: Modifier = Modifier,
    isActive: Boolean = true,
    amplitude: Float? = null,
    pitch: Float? = null,
    height: Dp = 52.dp,
    previewPhase: Float? = null
) {
    val reduceMotion = rememberReduceMotion()
    val isLiveMode = amplitude != null
    val animate = isActive && !reduceMotion && previewPhase == null

    // Autonomous AI-analyzing phase & breathing (only active when amplitude == null).
    val autoPhase: Float
    val autoBreath: Float
    if (!isLiveMode && animate) {
        val infinite = rememberInfiniteTransition(label = "voice_fluid_wave")
        val p by infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "wave_phase"
        )
        val b by infinite.animateFloat(
            initialValue = 0.42f,
            targetValue = 0.84f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1150, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "wave_auto_breath"
        )
        autoPhase = p
        autoBreath = b
    } else {
        autoPhase = 0.75f
        autoBreath = 0.72f
    }

    val targetAmp = when {
        !isActive -> 0f
        previewPhase != null -> (amplitude ?: 0.72f).coerceIn(0f, 1f)
        reduceMotion -> if (isLiveMode) (amplitude.coerceIn(0f, 1f) * 0.65f) else 0.28f
        isLiveMode -> amplitude.coerceIn(0f, 1f)
        else -> autoBreath
    }
    val smoothAmp by animateFloatAsState(
        targetValue = targetAmp,
        animationSpec = tween(
            durationMillis = if (targetAmp > 0.02f) 75 else 180,
            easing = FastOutSlowInEasing
        ),
        label = "wave_amp"
    )

    val targetPitch = when {
        !isActive || targetAmp <= 0.01f -> 0f
        isLiveMode -> (pitch ?: amplitude).coerceIn(0f, 1f)
        else -> 0.45f
    }
    val smoothPitch by animateFloatAsState(
        targetValue = targetPitch,
        animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
        label = "wave_pitch"
    )

    // Live frame-integrated phase: completely stationary during silence, and smoothly accelerates
    // with pitch and volume while speaking without phase jumps when pitch shifts.
    var livePhase by remember { mutableFloatStateOf(0f) }
    val latestAmp by rememberUpdatedState(smoothAmp)
    val latestPitch by rememberUpdatedState(smoothPitch)
    LaunchedEffect(isLiveMode, animate) {
        if (!isLiveMode || !animate) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    val a = latestAmp
                    if (a > 0.015f) {
                        val speedRadPerSec = 1.6f + latestPitch * 4.6f + a * 1.8f
                        livePhase += dt * speedRadPerSec
                    }
                }
                lastNanos = frameNanos
            }
        }
    }

    val phase = previewPhase ?: if (isLiveMode) livePhase else autoPhase
    val accent = MaterialTheme.colorScheme.primary
    val waveColors = remember(accent) {
        listOf(
            accent.copy(alpha = 0.25f),
            accent.copy(alpha = 0.85f),
            accent,
            accent.copy(alpha = 0.85f),
            accent.copy(alpha = 0.25f)
        )
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val w = size.width
        val h = size.height
        val cy = h / 2f
        val maxPeak = h * 0.44f
        val steps = 120
        val brush = Brush.horizontalGradient(colors = waveColors, startX = 0f, endX = w)

        // Quiet hairline baseline visible when silent / not speaking.
        val baselineAlpha = when {
            !isActive -> 0.22f
            smoothAmp <= 0.015f -> 0.36f
            else -> (1f - (smoothAmp / 0.14f)).coerceIn(0f, 1f) * 0.36f
        }
        if (baselineAlpha > 0.01f) {
            drawLine(
                brush = brush,
                start = Offset(w * 0.06f, cy),
                end = Offset(w * 0.94f, cy),
                strokeWidth = 1.8.dp.toPx(),
                alpha = baselineAlpha,
                cap = StrokeCap.Round
            )
        }

        // Completely flat during silence — no ribbons or undulating motion without speech.
        if (smoothAmp <= 0.015f) return@Canvas

        // Pitch drives spatial wave density (broad rolls for low pitch, crisp ripples for high pitch).
        val baseCycles = 1.7 + smoothPitch * 1.9
        val glowBrush = Brush.horizontalGradient(
            colors = listOf(
                Color.Transparent,
                accent.copy(alpha = 0.04f + 0.10f * smoothAmp),
                accent.copy(alpha = 0.06f + 0.12f * smoothAmp),
                accent.copy(alpha = 0.04f + 0.10f * smoothAmp),
                Color.Transparent
            ),
            startX = 0f,
            endX = w
        )

        // Subtle center ribbon glow scaled strictly by loudness
        if (smoothAmp > 0.05f) {
            val fillPath = Path()
            for (i in 0..steps) {
                val u = i.toFloat() / steps
                val x = u * w
                val env = (0.5f - 0.5f * cos(2.0 * PI * u)).toFloat()
                val yOff = sin(u * (baseCycles * 1.25) * 2.0 * PI - phase).toFloat() *
                    maxPeak * smoothAmp * env * 0.92f
                val y = cy - kotlin.math.abs(yOff)
                if (i == 0) fillPath.moveTo(x, y) else fillPath.lineTo(x, y)
            }
            for (i in steps downTo 0) {
                val u = i.toFloat() / steps
                val x = u * w
                val env = (0.5f - 0.5f * cos(2.0 * PI * u)).toFloat()
                val yOff = sin(u * (baseCycles * 1.25) * 2.0 * PI - phase + 0.9f).toFloat() *
                    maxPeak * smoothAmp * env * 0.78f
                val y = cy + kotlin.math.abs(yOff)
                fillPath.lineTo(x, y)
            }
            fillPath.close()
            drawPath(path = fillPath, brush = glowBrush)
        }

        // Three layered harmonic sine strokes scaled by volume and pitched in frequency
        val layers = listOf(
            Triple(baseCycles * 0.90, 1.0f, 0.56f to (0.34f + 0.14f * smoothAmp)),
            Triple(baseCycles * 1.32, -0.78f, 0.84f to (0.58f + 0.18f * smoothAmp)),
            Triple(baseCycles * 1.78, 1.35f, 1.00f to (0.82f + 0.18f * smoothAmp))
        )
        layers.forEachIndexed { idx, (cycles, pMult, scaleAlpha) ->
            val (ampScale, alpha) = scaleAlpha
            val path = Path()
            for (i in 0..steps) {
                val u = i.toFloat() / steps
                val x = u * w
                val env = (0.5f - 0.5f * cos(2.0 * PI * u)).toFloat()
                val angle = u * cycles * 2.0 * PI + phase * pMult + idx * 1.15
                val y = cy + sin(angle).toFloat() * maxPeak * smoothAmp * ampScale * env
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            val baseStroke = when (idx) {
                2 -> 1.8f + 1.5f * smoothAmp
                1 -> 1.4f + 1.1f * smoothAmp
                else -> 1.2f + 0.8f * smoothAmp
            }
            drawPath(
                path = path,
                brush = brush,
                alpha = alpha.coerceIn(0f, 1f),
                style = Stroke(
                    width = baseStroke.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }
    }
}

/**
 * Compact rounded equalizer bars in the Neon Counter gradient, ideal for inline AI-analyzing
 * status pills or live voice strips.
 */
@Composable
fun VoiceWaveBars(
    modifier: Modifier = Modifier,
    isActive: Boolean = true,
    amplitude: Float? = null,
    pitch: Float? = null,
    barCount: Int = 7,
    height: Dp = 20.dp,
    barWidth: Dp = 3.dp,
    barGap: Dp = 3.dp,
    previewPhase: Float? = null
) {
    val reduceMotion = rememberReduceMotion()
    val isLiveMode = amplitude != null
    val animate = isActive && !reduceMotion && previewPhase == null

    val autoPhase: Float
    if (!isLiveMode && animate) {
        val infinite = rememberInfiniteTransition(label = "voice_wave_bars")
        val p by infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1100, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "bars_phase"
        )
        autoPhase = p
    } else {
        autoPhase = 1.1f
    }

    val targetAmp = when {
        !isActive -> 0f
        previewPhase != null -> (amplitude ?: 0.8f).coerceIn(0f, 1f)
        reduceMotion -> if (isLiveMode) (amplitude.coerceIn(0f, 1f) * 0.65f) else 0.55f
        isLiveMode -> amplitude.coerceIn(0f, 1f)
        else -> 0.90f
    }
    val smoothAmp by animateFloatAsState(
        targetValue = targetAmp,
        animationSpec = tween(
            durationMillis = if (targetAmp > 0.02f) 75 else 180,
            easing = FastOutSlowInEasing
        ),
        label = "bars_amp"
    )
    val smoothPitch by animateFloatAsState(
        targetValue = if (isLiveMode && targetAmp > 0.01f) (pitch ?: amplitude).coerceIn(0f, 1f) else 0.45f,
        animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
        label = "bars_pitch"
    )

    var livePhase by remember { mutableFloatStateOf(0f) }
    val latestAmp by rememberUpdatedState(smoothAmp)
    val latestPitch by rememberUpdatedState(smoothPitch)
    LaunchedEffect(isLiveMode, animate) {
        if (!isLiveMode || !animate) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    val a = latestAmp
                    if (a > 0.015f) {
                        livePhase += dt * (2.6f + latestPitch * 5.2f)
                    }
                }
                lastNanos = frameNanos
            }
        }
    }

    val phase = previewPhase ?: if (isLiveMode) livePhase else autoPhase
    val accent = MaterialTheme.colorScheme.primary
    val colors = remember(accent) {
        listOf(accent.copy(alpha = 0.45f), accent, accent.copy(alpha = 0.45f))
    }
    val totalWidth = (barWidth * barCount) + (barGap * (barCount - 1))

    Canvas(modifier = modifier.size(width = totalWidth, height = height)) {
        val bw = barWidth.toPx()
        val gap = barGap.toPx()
        val maxH = size.height
        val minH = bw.coerceAtMost(maxH)
        val radius = CornerRadius(bw / 2f, bw / 2f)
        val brush = Brush.horizontalGradient(colors = colors, startX = 0f, endX = size.width)
        val centerIdx = (barCount - 1) / 2f
        val barFreqSpread = 0.65f + smoothPitch * 0.65f

        for (i in 0 until barCount) {
            val normDist = if (centerIdx > 0f) kotlin.math.abs(i - centerIdx) / centerIdx else 0f
            val bell = 1f - 0.35f * normDist * normDist
            val wave = if (smoothAmp > 0.015f && isActive && !reduceMotion) {
                0.35f + 0.65f * (0.5f + 0.5f * sin(phase + i * barFreqSpread))
            } else {
                0f
            }
            val frac = (wave * smoothAmp * bell).coerceIn(0f, 1f)
            val bh = minH + (maxH - minH) * frac
            val x = i * (bw + gap)
            val y = (maxH - bh) / 2f
            drawRoundRect(
                brush = brush,
                topLeft = Offset(x, y),
                size = Size(bw, bh),
                cornerRadius = radius,
                alpha = if (smoothAmp <= 0.015f) 0.42f else 1f
            )
        }
    }
}

/**
 * Gemini-style AI thinking orb: a crisp 4-point sparkle rotating gently inside a sweeping
 * gradient orbital ring with two twinkling micro-sparks. Used for AI analysis states instead of
 * voice waveforms.
 */
@Composable
fun AiThinkingOrb(
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    previewPhase: Float? = null
) {
    val reduceMotion = rememberReduceMotion()
    val animate = !reduceMotion && previewPhase == null

    val phase: Float
    if (animate) {
        val infinite = rememberInfiniteTransition(label = "ai_thinking_orb")
        val p by infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "orb_phase"
        )
        phase = p
    } else {
        phase = previewPhase ?: 0.85f
    }

    val accent = MaterialTheme.colorScheme.primary
    val ringColors = remember(accent) {
        listOf(
            Color.Transparent,
            accent.copy(alpha = 0.18f),
            accent.copy(alpha = 0.65f),
            accent,
            Color.Transparent
        )
    }
    val starColor = accent

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val minDim = minOf(w, h)
        val cx = w / 2f
        val cy = h / 2f
        val center = Offset(cx, cy)
        val compact = minDim < 28.dp.toPx()

        val breath = 0.5f + 0.5f * sin(phase * 2.0).toFloat()
        val ringRadius = minDim * 0.42f
        val strokeWidth = (minDim * 0.072f).coerceIn(1.6.dp.toPx(), 3.2.dp.toPx())

        // Whisper-soft single-tone ambient halo
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    accent.copy(alpha = 0.08f + 0.06f * breath),
                    Color.Transparent
                ),
                center = center,
                radius = minDim * 0.50f
            ),
            radius = minDim * 0.50f,
            center = center
        )

        // Subtle base orbital track
        drawCircle(
            color = accent.copy(alpha = 0.12f),
            radius = ringRadius,
            center = center,
            style = Stroke(width = strokeWidth * 0.7f)
        )

        // Sweeping single-accent arc orbiting around the core
        val arcDeg = (phase * 180.0 / PI).toFloat()
        rotate(degrees = arcDeg, pivot = center) {
            drawArc(
                brush = Brush.sweepGradient(colors = ringColors, center = center),
                startAngle = 0f,
                sweepAngle = 195f,
                useCenter = false,
                topLeft = Offset(cx - ringRadius, cy - ringRadius),
                size = Size(ringRadius * 2f, ringRadius * 2f),
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }

        // Crisp monochrome 4-point AI sparkle star in the center
        val starOuter = minDim * (0.23f + 0.035f * breath)
        val starInner = starOuter * 0.28f
        val starAngleDeg = sin(phase) * 8f
        rotate(degrees = starAngleDeg, pivot = center) {
            val starPath = Path().apply {
                moveTo(cx, cy - starOuter)
                quadraticTo(cx + starInner * 0.45f, cy - starInner * 0.45f, cx + starOuter, cy)
                quadraticTo(cx + starInner * 0.45f, cy + starInner * 0.45f, cx, cy + starOuter)
                quadraticTo(cx - starInner * 0.45f, cy + starInner * 0.45f, cx - starOuter, cy)
                quadraticTo(cx - starInner * 0.45f, cy - starInner * 0.45f, cx, cy - starOuter)
                close()
            }
            drawPath(path = starPath, color = starColor)
        }

        // One delicate orbiting dot on larger sizes
        if (!compact) {
            val sparkAngle = -phase + 0.6f
            val sparkPos = Offset(
                cx + cos(sparkAngle) * ringRadius,
                cy + sin(sparkAngle) * ringRadius
            )
            val sparkScale = 0.65f + 0.35f * (0.5f + 0.5f * sin(phase * 3.0).toFloat())
            drawCircle(
                color = accent.copy(alpha = 0.72f * sparkScale),
                radius = minDim * 0.038f * sparkScale,
                center = sparkPos
            )
        }
    }
}

/**
 * Minimal horizontal beam paired with [AiThinkingOrb] while AI parses text.
 */
@Composable
fun AiShimmerBar(
    modifier: Modifier = Modifier,
    height: Dp = 3.dp,
    previewOffset: Float? = null
) {
    val reduceMotion = rememberReduceMotion()
    val animate = !reduceMotion && previewOffset == null

    val offset: Float
    if (animate) {
        val infinite = rememberInfiniteTransition(label = "ai_shimmer_bar")
        val t by infinite.animateFloat(
            initialValue = -0.35f,
            targetValue = 1.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "shimmer_offset"
        )
        offset = t
    } else {
        offset = previewOffset ?: 0.5f
    }

    val isDark = isAppInDarkTheme
    val accent = MaterialTheme.colorScheme.primary
    val trackColor = if (isDark) Color.White.copy(alpha = 0.08f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val beamColors = remember(accent) {
        listOf(
            Color.Transparent,
            accent.copy(alpha = 0.42f),
            accent,
            accent.copy(alpha = 0.42f),
            Color.Transparent
        )
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val w = size.width
        val h = size.height
        val radius = CornerRadius(h / 2f, h / 2f)
        drawRoundRect(color = trackColor, size = size, cornerRadius = radius)

        val beamW = w * 0.46f
        val beamStart = (offset * w) - beamW / 2f
        drawRoundRect(
            brush = Brush.horizontalGradient(
                colors = beamColors,
                startX = beamStart,
                endX = beamStart + beamW
            ),
            size = size,
            cornerRadius = radius
        )
    }
}

/**
 * Floating translucent card displayed while AI is analyzing a submitted transcript
 * (or background parse) outside the text input sheet.
 */
@Composable
fun AiAnalyzingOverlay(
    visible: Boolean,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    previewPhase: Float? = null
) {
    val resolvedLabel = label ?: stringResource(R.string.ai_analyzing_label)
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(260, easing = FastOutSlowInEasing)),
        exit = fadeOut(tween(260, easing = FastOutSlowInEasing)),
        modifier = modifier.fillMaxSize()
    ) {
        val isDark = isAppInDarkTheme
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (isDark) 0.48f else 0.28f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .padding(horizontal = Spacing.xl)
                    .widthIn(min = 264.dp, max = 336.dp)
                    .animateEnterExit(
                        enter = scaleIn(
                            initialScale = 0.88f,
                            animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMediumLow)
                        ),
                        exit = scaleOut(targetScale = 0.95f, animationSpec = tween(220, easing = FastOutSlowInEasing))
                    ),
                shape = RoundedCornerShape(28.dp),
                color = if (isDark) Color(0xFF151926) else MaterialTheme.colorScheme.surfaceContainerLowest,
                tonalElevation = 8.dp,
                shadowElevation = 20.dp,
                border = BorderStroke(
                    1.dp,
                    if (isDark) Color.White.copy(alpha = 0.08f)
                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.lg, vertical = Spacing.lg),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AiThinkingOrb(
                        size = 76.dp,
                        previewPhase = previewPhase
                    )
                    Spacer(modifier = Modifier.height(Spacing.md))
                    Text(
                        text = resolvedLabel,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(Spacing.sm))
                    AiShimmerBar(
                        modifier = Modifier
                            .fillMaxWidth(0.76f),
                        height = 3.5.dp,
                        previewOffset = if (previewPhase != null) 0.52f else null
                    )
                    Spacer(modifier = Modifier.height(Spacing.sm))
                    TextButton(onClick = onCancel) {
                        Text(
                            text = stringResource(R.string.cancel),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

private const val SPEND_SAVED_LOTTIE_SPEED = 0.85f
private const val SPEND_SAVED_HOLD_MS = 3000L
private const val SPEND_SAVED_HOLD_UNDO_MS = 3800L

// ============================================================================
// Previews
// ============================================================================

@Preview(name = "Spend Saved Overlay (Dark)")
@Composable
private fun SpendSavedOverlayDarkPreview() {
    MyApplicationTheme(themePreference = ThemePreference.DARK) {
        Box(modifier = Modifier.size(width = 360.dp, height = 460.dp)) {
            SpendSavedOverlay(
                event = SpendSavedEvent(
                    id = 1L,
                    title = "Expense logged",
                    amountText = "₹450",
                    subtitle = "Google Pay · Food & Dining",
                    onUndo = {}
                ),
                onDismiss = {},
                previewProgress = 0.62f
            )
        }
    }
}

@Preview(name = "Spend Saved Overlay (Light)")
@Composable
private fun SpendSavedOverlayLightPreview() {
    MyApplicationTheme(themePreference = ThemePreference.LIGHT) {
        Box(modifier = Modifier.size(width = 360.dp, height = 460.dp)) {
            SpendSavedOverlay(
                event = SpendSavedEvent(
                    id = 2L,
                    title = "Expense logged",
                    amountText = "₹1,250",
                    subtitle = "PhonePe · Groceries",
                    onUndo = {}
                ),
                onDismiss = {},
                previewProgress = 0.62f
            )
        }
    }
}

@Preview(name = "Brand Loading (Dark)")
@Composable
private fun BrandLoadingDarkPreview() {
    MyApplicationTheme(themePreference = ThemePreference.DARK) {
        Box(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.background)
                .size(160.dp),
            contentAlignment = Alignment.Center
        ) {
            BrandLoadingIndicator(size = 84.dp, label = "Analyzing...", previewProgress = 0.35f)
        }
    }
}

@Preview(name = "Brand Loading (Light)")
@Composable
private fun BrandLoadingLightPreview() {
    MyApplicationTheme(themePreference = ThemePreference.LIGHT) {
        Box(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.background)
                .size(160.dp),
            contentAlignment = Alignment.Center
        ) {
            BrandLoadingIndicator(size = 84.dp, label = "Analyzing...", previewProgress = 0.35f)
        }
    }
}

@Preview(name = "Voice Wave (Dark)")
@Composable
private fun VoiceWaveDarkPreview() {
    MyApplicationTheme(themePreference = ThemePreference.DARK) {
        Column(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.background)
                .padding(20.dp)
                .size(width = 320.dp, height = 110.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
        ) {
            VoiceFluidWave(isActive = true, amplitude = 0.78f, pitch = 0.72f, height = 56.dp, previewPhase = 1.4f)
            VoiceWaveBars(isActive = true, amplitude = 0.8f, pitch = 0.72f, previewPhase = 1.4f)
        }
    }
}

@Preview(name = "Voice Wave Silence (Dark)")
@Composable
private fun VoiceWaveSilenceDarkPreview() {
    MyApplicationTheme(themePreference = ThemePreference.DARK) {
        Column(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.background)
                .padding(20.dp)
                .size(width = 320.dp, height = 110.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
        ) {
            VoiceFluidWave(isActive = true, amplitude = 0f, pitch = 0f, height = 56.dp)
            VoiceWaveBars(isActive = true, amplitude = 0f, pitch = 0f)
        }
    }
}

@Preview(name = "Voice Wave (Light)")
@Composable
private fun VoiceWaveLightPreview() {
    MyApplicationTheme(themePreference = ThemePreference.LIGHT) {
        Column(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.background)
                .padding(20.dp)
                .size(width = 320.dp, height = 110.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
        ) {
            VoiceFluidWave(isActive = true, amplitude = 0.78f, pitch = 0.72f, height = 56.dp, previewPhase = 1.4f)
            VoiceWaveBars(isActive = true, amplitude = 0.8f, pitch = 0.72f, previewPhase = 1.4f)
        }
    }
}

@Preview(name = "AI Analyzing Overlay (Dark)")
@Composable
private fun AiAnalyzingOverlayDarkPreview() {
    MyApplicationTheme(themePreference = ThemePreference.DARK) {
        Box(modifier = Modifier.size(width = 360.dp, height = 340.dp)) {
            AiAnalyzingOverlay(
                visible = true,
                onCancel = {},
                previewPhase = 1.6f
            )
        }
    }
}
