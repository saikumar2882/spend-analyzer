package com.alpha.spendtracker.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import com.alpha.spendtracker.ui.theme.MotionSpring
import com.alpha.spendtracker.ui.theme.rememberReduceMotion
import kotlinx.coroutines.launch

/**
 * Interactive 3D perspective tilt with a soft diagonal foil sheen driven by touch drag,
 * designed for monthly and weekly Wrapped recap cards. Springs smoothly back to flat on release
 * and becomes a no-op when system reduced motion is enabled.
 */
@Composable
fun Modifier.interactiveFoilTilt(maxTiltDegrees: Float = 6.5f): Modifier {
    val reduceMotion = rememberReduceMotion()
    if (reduceMotion) return this

    val scope = rememberCoroutineScope()
    val tiltX = remember { Animatable(0f) }
    val tiltY = remember { Animatable(0f) }
    val sheen = remember { Animatable(0f) }

    return this
        .pointerInput(Unit) {
            detectDragGestures(
                onDragStart = {
                    scope.launch { sheen.animateTo(1f, MotionSpring.snappy(reduceMotion = false)) }
                },
                onDrag = { change, _ ->
                    val nx = ((change.position.x / size.width.coerceAtLeast(1)) * 2f - 1f).coerceIn(-1f, 1f)
                    val ny = ((change.position.y / size.height.coerceAtLeast(1)) * 2f - 1f).coerceIn(-1f, 1f)
                    scope.launch {
                        tiltY.snapTo(nx * maxTiltDegrees)
                        tiltX.snapTo(-ny * maxTiltDegrees)
                    }
                },
                onDragEnd = {
                    scope.launch {
                        launch { tiltX.animateTo(0f, MotionSpring.gentle(reduceMotion = false)) }
                        launch { tiltY.animateTo(0f, MotionSpring.gentle(reduceMotion = false)) }
                        launch { sheen.animateTo(0f, MotionSpring.gentle(reduceMotion = false)) }
                    }
                },
                onDragCancel = {
                    scope.launch {
                        launch { tiltX.animateTo(0f, MotionSpring.gentle(reduceMotion = false)) }
                        launch { tiltY.animateTo(0f, MotionSpring.gentle(reduceMotion = false)) }
                        launch { sheen.animateTo(0f, MotionSpring.gentle(reduceMotion = false)) }
                    }
                }
            )
        }
        .graphicsLayer {
            rotationX = tiltX.value
            rotationY = tiltY.value
            cameraDistance = 14f * density
        }
        .drawWithContent {
            drawContent()
            val s = sheen.value
            if (s > 0.01f) {
                val shiftX = (tiltY.value / maxTiltDegrees) * size.width * 0.45f
                val shiftY = (-tiltX.value / maxTiltDegrees) * size.height * 0.45f
                val center = Offset(size.width * 0.5f + shiftX, size.height * 0.45f + shiftY)
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.14f * s),
                            Color(0xFF9D8BFF).copy(alpha = 0.12f * s),
                            Color(0xFF5EEAD4).copy(alpha = 0.09f * s),
                            Color.Transparent
                        ),
                        start = center - Offset(size.width * 0.55f, size.height * 0.55f),
                        end = center + Offset(size.width * 0.55f, size.height * 0.55f)
                    )
                )
            }
        }
}
