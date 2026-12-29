package com.alpha.spendtracker.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.alpha.spendtracker.ui.theme.BrandAccentMint
import com.alpha.spendtracker.ui.theme.MotionDuration
import com.alpha.spendtracker.ui.theme.rememberReduceMotion
import kotlin.math.cos
import kotlin.math.sin

private data class ParticleSpec(
    val angleRad: Float,
    val distanceFactor: Float,
    val radiusDp: Float,
    val colorIndex: Int
)

/**
 * Lightweight, pointer-transparent micro-celebration burst played after key wins (logging an
 * expense, settling a due, or hitting a budget milestone). Automatically skipped when reduced
 * motion is enabled.
 */
@Composable
fun SaveCelebrationOverlay(
    triggerKey: Int,
    modifier: Modifier = Modifier,
    originFraction: Offset = Offset(0.5f, 0.82f)
) {
    val reduceMotion = rememberReduceMotion()
    if (reduceMotion || triggerKey <= 0) return

    val progress = remember { Animatable(1f) }
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val palette = remember(primary, tertiary) {
        listOf(primary, BrandAccentMint, tertiary, Color(0xFFFF6F7E), primary.copy(alpha = 0.85f))
    }

    val particles = remember {
        val count = 14
        List(count) { i ->
            val angle = ((-160f + (i * (140f / (count - 1)))) * Math.PI / 180.0).toFloat()
            val spread = 0.72f + ((i * 37) % 10) * 0.055f
            val r = 3.0f + (i % 3) * 1.4f
            ParticleSpec(angleRad = angle, distanceFactor = spread, radiusDp = r, colorIndex = i)
        }
    }

    LaunchedEffect(triggerKey) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = MotionDuration.LONG, easing = FastOutSlowInEasing)
        )
    }

    val p = progress.value
    if (p >= 0.99f) return

    Canvas(modifier = modifier.fillMaxSize()) {
        val origin = Offset(size.width * originFraction.x, size.height * originFraction.y)
        val alpha = (1f - p).coerceIn(0f, 1f)

        // Subtle expanding halo ring
        drawCircle(
            color = primary.copy(alpha = alpha * 0.35f),
            radius = (24.dp.toPx() + 68.dp.toPx() * p),
            center = origin,
            style = Stroke(width = 2.dp.toPx() * (1f - p * 0.6f))
        )

        // Arcing micro-confetti dots
        val maxDist = 112.dp.toPx()
        val gravity = 58.dp.toPx()
        particles.forEach { spec ->
            val d = maxDist * spec.distanceFactor * p
            val x = origin.x + cos(spec.angleRad) * d
            val y = origin.y + sin(spec.angleRad) * d + (gravity * p * p)
            drawCircle(
                color = palette[spec.colorIndex % palette.size].copy(alpha = alpha),
                radius = spec.radiusDp.dp.toPx() * (1f - p * 0.35f),
                center = Offset(x, y)
            )
        }
    }
}
