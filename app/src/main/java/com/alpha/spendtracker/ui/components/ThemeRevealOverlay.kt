package com.alpha.spendtracker.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import com.alpha.spendtracker.ui.theme.MotionDuration
import com.alpha.spendtracker.ui.theme.MotionEasing
import com.alpha.spendtracker.ui.theme.rememberReduceMotion
import kotlinx.coroutines.launch
import kotlin.math.hypot

/**
 * Controller that coordinates a circular theme-reveal transition around a screen capture.
 * Call [trigger] with the optional origin point (for example the theme button) and the
 * state update that switches the theme.
 */
class ThemeRevealState internal constructor(
    private val onRequestReveal: (origin: Offset?, onSwitchTheme: () -> Unit) -> Unit
) {
    fun trigger(origin: Offset? = null, onSwitchTheme: () -> Unit) {
        onRequestReveal(origin, onSwitchTheme)
    }
}

/**
 * Wraps root app content so cycling themes expands cleanly in a circular wave instead of
 * hard-flashing the entire palette. Respects system reduced-motion settings automatically.
 */
@Composable
fun ThemeRevealContainer(
    modifier: Modifier = Modifier,
    content: @Composable (ThemeRevealState) -> Unit
) {
    val reduceMotion = rememberReduceMotion()
    val scope = rememberCoroutineScope()
    val captureLayer = rememberGraphicsLayer()
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var snapshot by remember { mutableStateOf<Bitmap?>(null) }
    var revealOrigin by remember { mutableStateOf<Offset?>(null) }
    val revealProgress = remember { Animatable(0f) }

    val state = remember(reduceMotion) {
        ThemeRevealState { origin, onSwitchTheme ->
            if (reduceMotion || containerSize.width <= 0 || containerSize.height <= 0) {
                onSwitchTheme()
                return@ThemeRevealState
            }
            scope.launch {
                val captured = runCatching { captureLayer.toImageBitmap().asAndroidBitmap() }.getOrNull()
                if (captured == null) {
                    onSwitchTheme()
                    return@launch
                }
                revealOrigin = origin ?: Offset(containerSize.width * 0.88f, containerSize.height * 0.08f)
                snapshot = captured
                revealProgress.snapTo(0f)
                onSwitchTheme()
                revealProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = MotionDuration.MEDIUM, easing = MotionEasing)
                )
                snapshot = null
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    captureLayer.record {
                        this@drawWithContent.drawContent()
                    }
                    drawLayer(captureLayer)
                }
        ) {
            content(state)
        }

        val frozen = snapshot
        if (frozen != null) {
            val origin = revealOrigin ?: Offset(containerSize.width * 0.88f, containerSize.height * 0.08f)
            val maxRadius = maxOf(
                hypot(origin.x, origin.y),
                hypot(containerSize.width - origin.x, origin.y),
                hypot(origin.x, containerSize.height - origin.y),
                hypot(containerSize.width - origin.x, containerSize.height - origin.y)
            )
            val currentRadius = maxRadius * revealProgress.value
            val imageBitmap = remember(frozen) { frozen.asImageBitmap() }

            Canvas(modifier = Modifier.fillMaxSize()) {
                val hole = Path().apply {
                    addOval(
                        Rect(
                            left = origin.x - currentRadius,
                            top = origin.y - currentRadius,
                            right = origin.x + currentRadius,
                            bottom = origin.y + currentRadius
                        )
                    )
                }
                clipPath(hole, clipOp = ClipOp.Difference) {
                    drawImage(image = imageBitmap)
                }
            }
        }
    }
}
