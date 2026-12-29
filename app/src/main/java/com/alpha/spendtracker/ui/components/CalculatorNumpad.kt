package com.alpha.spendtracker.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.alpha.spendtracker.ui.theme.MotionSpring
import com.alpha.spendtracker.ui.theme.Radius
import com.alpha.spendtracker.ui.theme.Spacing
import com.alpha.spendtracker.ui.theme.asMoney
import com.alpha.spendtracker.ui.theme.rememberAppHaptics
import com.alpha.spendtracker.ui.theme.rememberPressScale
import com.alpha.spendtracker.ui.theme.rememberReduceMotion
import java.util.Locale

/**
 * Evaluates a simple inline arithmetic expression supporting `+`, `-`, `×`/`*`, and decimals.
 * Returns `null` when the expression is blank or invalid. Respects standard multiplication
 * precedence so `100+2×50` evaluates to `200.0`.
 */
fun evaluateAmountExpression(raw: String): Double? {
    val expr = raw.replace(",", "").replace("×", "*").replace("−", "-").replace(" ", "")
    if (expr.isEmpty()) return null
    var index = 0

    fun parseNumber(): Double? {
        val start = index
        var seenDot = false
        while (index < expr.length) {
            val c = expr[index]
            when {
                c.isDigit() -> index++
                c == '.' && !seenDot -> {
                    seenDot = true
                    index++
                }
                else -> break
            }
        }
        return if (index == start) null else expr.substring(start, index).toDoubleOrNull()
    }

    fun parseTerm(): Double? {
        var acc = parseNumber() ?: return null
        while (index < expr.length && expr[index] == '*') {
            index++
            val rhs = parseNumber() ?: return acc
            acc *= rhs
        }
        return acc
    }

    if (expr.startsWith('-')) {
        index++
        var acc = -(parseTerm() ?: return null)
        while (index < expr.length && (expr[index] == '+' || expr[index] == '-')) {
            val op = expr[index++]
            val rhs = parseTerm() ?: return acc
            acc = if (op == '+') acc + rhs else acc - rhs
        }
        return if (index == expr.length && acc.isFinite()) acc else null
    }

    var acc = parseTerm() ?: return null
    while (index < expr.length && (expr[index] == '+' || expr[index] == '-')) {
        val op = expr[index++]
        val rhs = parseTerm() ?: return acc
        acc = if (op == '+') acc + rhs else acc - rhs
    }
    return if (index == expr.length && acc.isFinite()) acc else null
}

fun formatExpressionResult(value: Double): String {
    val clamped = value.coerceAtLeast(0.0)
    return if (clamped % 1.0 == 0.0) {
        String.format(Locale.US, "%.0f", clamped)
    } else {
        String.format(Locale.US, "%.2f", clamped).trimEnd('0').trimEnd('.')
    }
}

/**
 * Compact inline calculator keypad for expense entry. Keeps the real `OutlinedTextField` editable
 * via hardware keyboard / IME flow while offering quick `+100` / `+500` / `+1000` bumps and inline
 * `+`, `−`, `×` expression math with calibrated spring press feedback and haptics.
 */
@Composable
fun CalculatorNumpad(
    visible: Boolean,
    expression: String,
    currency: String = "₹",
    onExpressionChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val reduceMotion = rememberReduceMotion()
    val appHaptics = rememberAppHaptics()

    val hasOperator = remember(expression) {
        expression.drop(1).any { it == '+' || it == '-' || it == '−' || it == '×' || it == '*' }
    }
    val previewResult = remember(expression, hasOperator) {
        if (hasOperator) evaluateAmountExpression(expression) else null
    }

    fun appendToken(token: String) {
        val ops = setOf('+', '-', '−', '×', '*')
        val updated = when {
            token == "." -> {
                val tail = expression.takeLastWhile { it !in ops }
                if (tail.contains('.')) expression else if (tail.isEmpty()) "${expression}0." else "$expression."
            }
            token.length == 1 && token[0] in ops -> {
                when {
                    expression.isEmpty() -> expression
                    expression.last() in ops -> expression.dropLast(1) + token
                    else -> expression + token
                }
            }
            else -> expression + token
        }
        if (updated != expression) {
            appHaptics.tick()
            onExpressionChange(updated)
        }
    }

    fun bump(delta: Int) {
        val current = evaluateAmountExpression(expression) ?: 0.0
        appHaptics.segmentTick()
        onExpressionChange(formatExpressionResult(current + delta))
    }

    fun backspace() {
        if (expression.isNotEmpty()) {
            appHaptics.tick()
            onExpressionChange(expression.dropLast(1))
        }
    }

    fun evaluate() {
        val result = evaluateAmountExpression(expression)
        if (result != null && result >= 0.0) {
            appHaptics.confirm()
            onExpressionChange(formatExpressionResult(result))
        } else {
            appHaptics.reject()
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + expandVertically(MotionSpring.gentle(reduceMotion)),
        exit = fadeOut() + shrinkVertically(MotionSpring.snappy(reduceMotion)),
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(Radius.lg),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Spacing.xs)
        ) {
            Column(
                modifier = Modifier.padding(Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Quick amount bump pills + live expression result preview
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(100, 500, 1000).forEach { delta ->
                        QuickBumpPill(
                            label = "+$currency$delta",
                            onClick = { bump(delta) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (previewResult != null) {
                        Surface(
                            onClick = ::evaluate,
                            shape = RoundedCornerShape(Radius.sm),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "= $currency${formatExpressionResult(previewResult)}",
                                style = MaterialTheme.typography.labelMedium.asMoney(),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = Spacing.sm, vertical = 6.dp)
                            )
                        }
                    }
                }

                // 4x4 tactile calculator pad
                val rows = listOf(
                    listOf("7", "8", "9", "×"),
                    listOf("4", "5", "6", "−"),
                    listOf("1", "2", "3", "+"),
                    listOf(".", "0", "⌫", "=")
                )
                rows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        row.forEach { key ->
                            val isOperator = key in setOf("×", "−", "+")
                            val isEquals = key == "="
                            val isBackspace = key == "⌫"
                            NumpadKey(
                                label = key,
                                isOperator = isOperator,
                                isPrimary = isEquals,
                                isBackspace = isBackspace,
                                onClick = {
                                    when {
                                        isEquals -> evaluate()
                                        isBackspace -> backspace()
                                        else -> appendToken(key)
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickBumpPill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, pressedScale = 0.94f)
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(Radius.sm),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = modifier
            .height(34.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun NumpadKey(
    label: String,
    isOperator: Boolean,
    isPrimary: Boolean,
    isBackspace: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, pressedScale = 0.92f)
    val bg: Color = when {
        isPrimary -> MaterialTheme.colorScheme.primary
        isOperator -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
        else -> MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.9f)
    }
    val fg: Color = when {
        isPrimary -> MaterialTheme.colorScheme.onPrimary
        isOperator -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(Radius.md),
        color = bg,
        modifier = modifier
            .height(44.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (isBackspace) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Backspace,
                    contentDescription = "Backspace",
                    tint = fg,
                    modifier = Modifier.size(18.dp)
                )
            } else {
                Text(
                    text = label,
                    style = if (isOperator || isPrimary) {
                        MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    } else {
                        MaterialTheme.typography.titleMedium.asMoney()
                    },
                    color = fg
                )
            }
        }
    }
}
