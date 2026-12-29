/**
 * Standardized reusable card components for displaying transaction items across
 * Dashboard, History, and Dues screens.
 * Features uniform icon containers, crisp typography hierarchy, high-contrast subtext,
 * and semantic currency styling.
 */
package com.alpha.spendtracker.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import com.alpha.spendtracker.ui.theme.MotionDuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import com.alpha.spendtracker.R
import com.alpha.spendtracker.ui.theme.motionDuration
import com.alpha.spendtracker.ui.theme.rememberReduceMotion
import kotlinx.coroutines.flow.drop
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.alpha.spendtracker.ui.theme.isAppInDarkTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alpha.spendtracker.util.rememberTranslatedText
import com.alpha.spendtracker.data.Spend
import com.alpha.spendtracker.ui.icons.AppIcons
import com.alpha.spendtracker.ui.theme.Radius
import com.alpha.spendtracker.ui.theme.Sizes
import com.alpha.spendtracker.ui.theme.Spacing
import com.alpha.spendtracker.ui.theme.asMoney
import com.alpha.spendtracker.ui.theme.rememberPressScale
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** Inverse of [parseLendBorrowNotes]: "Rahul - Lunch", or just "Rahul" / "Lunch". */
fun buildLendBorrowNotes(personName: String, notes: String): String {
    val person = personName.trim()
    val detail = notes.trim()
    return when {
        person.isBlank() -> detail
        detail.isBlank() -> person
        else -> "$person - $detail"
    }
}

fun parseLendBorrowNotes(rawNotes: String, appName: String): Pair<String, String> {
    val trimmed = rawNotes.trim()
    if (trimmed.contains(" - ")) {
        val parts = trimmed.split(" - ", limit = 2)
        return parts[0].trim() to parts[1].trim()
    }
    if (trimmed.isNotBlank()) {
        val appNameLower = appName.trim().lowercase()
        val isPaymentApp = appNameLower in setOf(
            "google pay", "google_pay", "gpay", "phonepe", "phone_pe", "paytm", "cred",
            "swiggy", "zomato", "zepto", "blinkit", "cash", "other platform", "other", "banking & cards"
        ) || appNameLower.contains("pay") || appNameLower.contains("cash") || appNameLower.contains("cred")
        
        if (isPaymentApp || appName.isBlank()) {
            return trimmed to ""
        }
    }
    if (appName.isNotBlank()) {
        return appName.trim() to trimmed
    }
    return trimmed to ""
}

fun resolveTitleAndSubtitle(spend: Spend): Pair<String, String> {
    val isLendBorrow = spend.purpose == "Lending" || spend.purpose == "Borrowing"
    val localizedApp = getLocalizedPresetName(spend.appName)
    val localizedPurpose = getLocalizedPresetName(spend.purpose)
    if (isLendBorrow) {
        val (personName, notes) = parseLendBorrowNotes(spend.notes, spend.appName)
        val title = personName.ifBlank { "Unknown Person" }
        val subtitle = notes.ifBlank {
            if (spend.appName.isNotBlank() && spend.appName != "Other" && spend.appName != "Cash") localizedApp else ""
        }
        return title to subtitle
    }

    return localizedApp to spend.notes.ifBlank { localizedPurpose }
}

/**
 * Category/Purpose accent color resolver.
 */
@Composable
fun getCategoryAccentColor(purpose: String, category: String): Color {
    val isDark = isAppInDarkTheme
    val key = purpose.ifBlank { category }
    if (key.isBlank()) return MaterialTheme.colorScheme.primary
    val purposeMap = getPurposeColors()
    val categoryMap = getCategoryColors()
    purposeMap[key]?.let { return it }
    categoryMap[key]?.let { return it }
    return resolveCategoryColor(key, isDark)
}

/**
 * Standardized Recent Activity Transaction Item Row.
 * Uniform 40.dp circular category icon container, crisp title, high contrast subtext,
 * and right-aligned tabular currency figures with semantic color indicators.
 */
@Composable
fun RecentSpendRow(
    spend: Spend,
    onClick: () -> Unit = {}
) {
    val (title, subtitle) = resolveTitleAndSubtitle(spend)
    val categoryAccent = getCategoryAccentColor(spend.purpose, spend.category)
    val appAccent = APP_COLOR_BY_NAME[spend.appName]
        ?: APP_PRESETS.find { it.displayName.equals(spend.appName, ignoreCase = true) }?.color
        ?: categoryAccent

    val interactionSource = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interactionSource)

    val isLending = spend.purpose.equals("Lending", ignoreCase = true)
    val isBorrowing = spend.purpose.equals("Borrowing", ignoreCase = true)

    val amountColor = when {
        isLending -> MaterialTheme.colorScheme.onSurface
        isBorrowing -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale),
        shape = RoundedCornerShape(Radius.md),
        color = Color.Transparent,
        border = null
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = Spacing.md, vertical = Spacing.md)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. Left-Side Date Badge Block
            DateBadge(timestamp = spend.timestamp, size = 44.dp)

            Spacer(modifier = Modifier.width(Spacing.md))

            // 2. Middle Content Column
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isLending || isBorrowing) {
                            PersonInitialAvatar(
                                personName = title,
                                backgroundColor = amountColor,
                                modifier = Modifier.size(20.dp)
                            )
                        } else {
                            AppIconImage(
                                appName = spend.appName,
                                fallbackColor = appAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        val displayTitle by rememberTranslatedText(title)
                        Text(
                            text = displayTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    val displaySubtitle by rememberTranslatedText(subtitle)
                    if (displaySubtitle.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = displaySubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 28.dp) // Align under text, past icon
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(Spacing.sm))

            // 3. Right-Side Financial & Navigation Column
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                val rawAmount = "₹${formatCurrency(spend.amount)}"
                Text(
                    text = if (LocalPrivacyMode.current) maskAmountText(rawAmount) else rawAmount,
                    style = MaterialTheme.typography.titleMedium.asMoney(),
                    color = amountColor,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.width(Spacing.xs))
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun DateBadgeCompactText(timestamp: Long) {
    val locale = LocalConfiguration.current.locales[0]
    val sdf = remember(timestamp, locale) { SimpleDateFormat("d MMM", locale) }
    Text(
        text = sdf.format(timestamp),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/**
 * Standardized History Transaction Item Card.
 */
@Composable
fun HistorySpendCard(
    spend: Spend,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    // The search the list was filtered by; its matches are marked in the title and subtitle.
    highlightQuery: String = ""
) {
    val (title, subtitle) = resolveTitleAndSubtitle(spend)
    val displayTitle by rememberTranslatedText(title)
    val displaySubtitle by rememberTranslatedText(subtitle)
    val highlightedTitle = rememberSearchHighlight(displayTitle, highlightQuery)
    val highlightedSubtitle = rememberSearchHighlight(displaySubtitle, highlightQuery)
    val isNoteLinked = spend.noteUuid.isNotBlank()
    val categoryAccent = getCategoryAccentColor(spend.purpose, spend.category)
    val appAccent = APP_COLOR_BY_NAME[spend.appName]
        ?: APP_PRESETS.find { it.displayName.equals(spend.appName, ignoreCase = true) }?.color
        ?: categoryAccent

    val isLending = spend.purpose.equals("Lending", ignoreCase = true)
    val isBorrowing = spend.purpose.equals("Borrowing", ignoreCase = true)

    val amountColor = when {
        isLending -> MaterialTheme.colorScheme.onSurface
        isBorrowing -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }

    val interactionSource = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interactionSource)

    Surface(
        onClick = onClick ?: onEdit,
        interactionSource = interactionSource,
        modifier = modifier
            .fillMaxWidth()
            .scale(scale),
        shape = RoundedCornerShape(Radius.md),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) else Color.Transparent,
        border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)) else null
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = Spacing.md, vertical = Spacing.md)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. Left-Side Date Badge Block
            DateBadge(timestamp = spend.timestamp, size = 44.dp)

            Spacer(modifier = Modifier.width(Spacing.md))

            // 2. Middle Content Column
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isLending || isBorrowing) {
                            PersonInitialAvatar(
                                personName = displayTitle,
                                backgroundColor = amountColor,
                                modifier = Modifier.size(20.dp)
                            )
                        } else {
                            AppIconImage(
                                appName = spend.appName,
                                fallbackColor = appAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = highlightedTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isNoteLinked) {
                            Icon(imageVector = AppIcons.Notes, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                        }
                    }
                    if (displaySubtitle.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = highlightedSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 28.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(Spacing.sm))

            // 3. Right-Side Financial Column
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                val rawAmount = "₹${formatCurrency(spend.amount)}"
                Text(
                    text = if (LocalPrivacyMode.current) maskAmountText(rawAmount) else rawAmount,
                    style = MaterialTheme.typography.titleMedium.asMoney(),
                    color = amountColor,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.width(Spacing.xs))
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun DateBadge(
    timestamp: Long,
    size: Dp = Sizes.dateBadge
) {
    val calendar = remember(timestamp) {
        Calendar.getInstance().apply { timeInMillis = timestamp }
    }
    val day = calendar.get(Calendar.DAY_OF_MONTH).toString()
    val month = remember(timestamp) {
        SimpleDateFormat("MMM", Locale.getDefault()).format(timestamp)
    }

    Surface(
        modifier = Modifier.sizeIn(minWidth = size, minHeight = size),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        border = null
    ) {
        Column(
            modifier = Modifier.padding(horizontal = Spacing.xs, vertical = 2.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = day,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = month,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
fun PresetGridCard(
    preset: AppPreset,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val reduceMotion = rememberReduceMotion()
    val targetSurfaceColor = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    val surfaceColor by animateColorAsState(
        targetValue = targetSurfaceColor,
        animationSpec = tween(motionDuration(MotionDuration.SHORT, reduceMotion)),
        label = "preset_grid_surface"
    )

    val interactionSource = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interactionSource, pressedScale = 0.95f)

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        color = surfaceColor,
        shape = RoundedCornerShape(14.dp),
        // The one outline kept in the app: picking from a grid needs an unambiguous affordance.
        border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier
            .fillMaxWidth()
            // heightIn, never height: the label has to survive a large system font scale.
            .heightIn(min = 86.dp)
            .scale(scale)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AppIconImage(
                appName = preset.displayName,
                fallbackColor = preset.color,
                modifier = Modifier.size(32.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = getLocalizedPresetName(preset.displayName),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp
                ),
                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Reusable swipeable wrapper for log cards.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeableLogCard(
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    // Defaults are the History/Dues "swipe right = Edit, swipe left = Delete"; the recycle bin
    // reuses the same gesture as "Restore" / "Delete forever".
    startLabel: String = stringResource(R.string.swipe_edit),
    startIcon: ImageVector = Icons.Rounded.Edit,
    endLabel: String = stringResource(R.string.delete),
    endIcon: ImageVector = Icons.Rounded.Delete,
    enableStartToEnd: Boolean = enabled,
    enableEndToStart: Boolean = enabled,
    content: @Composable () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val dismissState = rememberSwipeToDismissBoxState()

    // One tick the moment the swipe passes the point where letting go acts (edit/delete), so the
    // user feels that a release now does something; nothing on the way back or after the action.
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(dismissState) {
        snapshotFlow { dismissState.targetValue }
            .drop(1)
            .collect { target ->
                if (target != SwipeToDismissBoxValue.Settled) {
                    haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                }
            }
    }
    val armed = dismissState.targetValue != SwipeToDismissBoxValue.Settled
    val reduceMotion = rememberReduceMotion()
    val iconScale by animateFloatAsState(
        targetValue = if (armed) 1.25f else 1f,
        animationSpec = tween(motionDuration(150, reduceMotion)),
        label = "swipeIconScale"
    )

    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier,
        enableDismissFromStartToEnd = enableStartToEnd,
        enableDismissFromEndToStart = enableEndToStart,
        onDismiss = { dismissValue ->
            when (dismissValue) {
                SwipeToDismissBoxValue.StartToEnd -> onEdit()
                SwipeToDismissBoxValue.EndToStart -> onDelete()
                SwipeToDismissBoxValue.Settled -> {}
            }
            coroutineScope.launch {
                dismissState.snapTo(SwipeToDismissBoxValue.Settled)
            }
        },
        backgroundContent = {
            val isSwipingRight = dismissState.targetValue == SwipeToDismissBoxValue.StartToEnd || dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            val isSwipingLeft = dismissState.targetValue == SwipeToDismissBoxValue.EndToStart || dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart

            val targetColor = when {
                isSwipingRight -> MaterialTheme.colorScheme.primaryContainer
                isSwipingLeft -> MaterialTheme.colorScheme.errorContainer
                else -> Color.Transparent
            }
            val color by animateColorAsState(
                targetValue = targetColor,
                animationSpec = tween(motionDuration(150, reduceMotion)),
                label = "swipe_bg_color"
            )
            val alignment = when {
                isSwipingRight -> Alignment.CenterStart
                isSwipingLeft -> Alignment.CenterEnd
                else -> Alignment.Center
            }
            val icon = when {
                isSwipingRight -> startIcon
                isSwipingLeft -> endIcon
                else -> null
            }
            val tint = when {
                isSwipingRight -> MaterialTheme.colorScheme.onPrimaryContainer
                isSwipingLeft -> MaterialTheme.colorScheme.onErrorContainer
                else -> Color.Unspecified
            }
            val text = when {
                isSwipingRight -> startLabel
                isSwipingLeft -> endLabel
                else -> ""
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(color, shape = RoundedCornerShape(Radius.md))
                    .padding(horizontal = Spacing.md),
                contentAlignment = alignment
            ) {
                if (icon != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isSwipingRight) {
                            Icon(icon, contentDescription = text, tint = tint, modifier = Modifier.size(20.dp).scale(iconScale))
                            Text(text, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = tint)
                        } else {
                            Text(text, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = tint)
                            Icon(icon, contentDescription = text, tint = tint, modifier = Modifier.size(20.dp).scale(iconScale))
                        }
                    }
                }
            }
        },
        content = {
            content()
        }
    )
}
