package com.alpha.spendtracker.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alpha.spendtracker.R
import com.alpha.spendtracker.data.RecycleBin
import com.alpha.spendtracker.ui.components.SwipeableLogCard
import com.alpha.spendtracker.ui.theme.MotionDuration
import com.alpha.spendtracker.ui.theme.Radius
import com.alpha.spendtracker.ui.theme.Sizes
import com.alpha.spendtracker.ui.theme.Spacing
import com.alpha.spendtracker.ui.theme.asMoney
import com.alpha.spendtracker.ui.theme.motionDuration
import com.alpha.spendtracker.ui.theme.rememberPressScale
import com.alpha.spendtracker.ui.theme.rememberReduceMotion
import java.text.SimpleDateFormat
import java.util.Calendar

/** One action a recycle-bin row offers, from its tap menu and its swipe gesture. */
internal data class TrashAction(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit
)

/**
 * Shared layout for the Recycle Bin + Update History of History, Dues and Notes. Built from the
 * same pieces as the main screens — History's header and month-header styling, Dues' pill tabs,
 * History's transparent rows — so the trash reads as part of the app, not a separate tool.
 *
 * Items are grouped by the day they were deleted/edited; in the Deleted tab that header also
 * carries the days left before the 30-day purge, so rows don't each repeat it.
 */
@Composable
internal fun <T> RecycleBinScaffold(
    title: String,
    deleted: List<T>,
    edited: List<T>,
    recordedAt: (T) -> Long,
    key: (T) -> String,
    onBack: () -> Unit,
    onEmptyTrash: () -> Unit,
    onClearEdited: () -> Unit,
    row: @Composable (item: T, isDeletedView: Boolean, modifier: Modifier) -> Unit
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showClearConfirmation by rememberSaveable { mutableStateOf(false) }
    val isDeletedView = selectedTab == 0
    val currentItems = if (isDeletedView) deleted else edited
    val haptic = LocalHapticFeedback.current

    BackHandler(onBack = onBack)

    if (showClearConfirmation) {
        ConfirmDestructiveDialog(
            title = stringResource(if (isDeletedView) R.string.empty_recycle_bin_title else R.string.clear_update_history_title),
            message = stringResource(if (isDeletedView) R.string.empty_recycle_bin_message else R.string.clear_update_history_message),
            confirmLabel = stringResource(R.string.delete_all),
            onConfirm = {
                if (isDeletedView) onEmptyTrash() else onClearEdited()
                showClearConfirmation = false
            },
            onDismiss = { showClearConfirmation = false }
        )
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .statusBarsPadding()
                .padding(horizontal = Spacing.ScreenPadding)
        ) {
            Spacer(modifier = Modifier.height(Spacing.sm))

            // Header: back · title · clear-all (only when there is something to clear)
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                HeaderIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = onBack
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (currentItems.isNotEmpty()) {
                    HeaderIconButton(
                        icon = Icons.Rounded.DeleteSweep,
                        contentDescription = stringResource(if (isDeletedView) R.string.empty_trash else R.string.trash_clear_all_cd),
                        tint = MaterialTheme.colorScheme.error,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showClearConfirmation = true
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(Spacing.md))

            SegmentedTabs(
                tabs = listOf(
                    stringResource(R.string.trash_tab_deleted),
                    stringResource(R.string.trash_tab_edited)
                ),
                selectedIndex = selectedTab,
                onSelect = {
                    if (it != selectedTab) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    selectedTab = it
                },
                accentSecondTab = false
            )

            val reduceMotion = rememberReduceMotion()
            Crossfade(
                targetState = isDeletedView,
                animationSpec = tween(motionDuration(MotionDuration.SHORT, reduceMotion)),
                modifier = Modifier.weight(1f),
                label = "trashTab"
            ) { deletedTab ->
                val items = if (deletedTab) deleted else edited
                if (items.isEmpty()) {
                    TrashEmptyState(isDeletedView = deletedTab)
                } else {
                    val groups = remember(items) { RecycleBin.groupByDay(items, recordedAt) }
                    val now = remember(items) { System.currentTimeMillis() }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                        contentPadding = PaddingValues(top = Spacing.md, bottom = 120.dp)
                    ) {
                        item(key = "hint", contentType = "trashHint") {
                            Text(
                                text = stringResource(if (deletedTab) R.string.trash_hint_deleted else R.string.trash_hint_edited),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = Spacing.xs)
                            )
                        }
                        groups.forEach { group ->
                            item(key = "day-${group.dayStart}", contentType = "dayHeader") {
                                // The oldest item of the day expires first; quote that one.
                                val daysLeft = if (deletedTab) {
                                    RecycleBin.daysLeft(group.items.minOf(recordedAt), now)
                                } else null
                                TrashDayHeader(
                                    dayStart = group.dayStart,
                                    now = now,
                                    daysLeft = daysLeft,
                                    modifier = Modifier.animateItem()
                                )
                            }
                            items(group.items, key = key, contentType = { "trashRow" }) { item ->
                                row(item, deletedTab, Modifier.animateItem())
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 48dp rounded square, same as History's search/filter buttons. */
@Composable
private fun HeaderIconButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interactionSource)
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.size(Sizes.minTouchTarget).scale(scale)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(Sizes.iconAction))
        }
    }
}

/** Static day header styled like History's [MonthHeader]: label left, days-left right. */
@Composable
private fun TrashDayHeader(dayStart: Long, now: Long, daysLeft: Int?, modifier: Modifier = Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    val today = RecycleBin.dayStart(now)
    val yesterday = Calendar.getInstance().apply {
        timeInMillis = today
        add(Calendar.DAY_OF_YEAR, -1)
    }.timeInMillis
    val label = when (dayStart) {
        today -> stringResource(R.string.today)
        yesterday -> stringResource(R.string.yesterday)
        else -> {
            val sameYear = Calendar.getInstance().apply { timeInMillis = dayStart }.get(Calendar.YEAR) ==
                Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.YEAR)
            val pattern = if (sameYear) "EEE, d MMM" else "d MMM yyyy"
            remember(dayStart, locale, pattern) { SimpleDateFormat(pattern, locale).format(dayStart) }
        }
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 36.dp)
            .padding(top = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (daysLeft != null) {
            Text(
                text = if (daysLeft == 0) stringResource(R.string.expires_today)
                else stringResource(R.string.days_left, daysLeft),
                style = MaterialTheme.typography.labelMedium,
                color = if (daysLeft <= 3) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

/**
 * One recycle-bin row, laid out like History's rows: leading badge, title + subtitle, amount on the
 * right. No buttons on the row itself — a tap opens a small menu, and the swipe gestures mirror it
 * (right = [restore], left = [remove]). When [confirmRemove] is set (deleting forever), the removal
 * asks first, because unlike everything else here it can't be undone.
 */
@Composable
internal fun TrashRow(
    title: String,
    subtitle: String,
    leading: @Composable () -> Unit,
    restore: TrashAction?,
    remove: TrashAction,
    confirmRemove: Boolean,
    modifier: Modifier = Modifier,
    titleLeading: (@Composable () -> Unit)? = null,
    amount: String? = null,
    previousAmount: String? = null,
    subtitleMaxLines: Int = 1,
    swipeToRestore: Boolean = true
) {
    val haptic = LocalHapticFeedback.current
    var menuOpen by remember { mutableStateOf(false) }
    var showConfirm by rememberSaveable { mutableStateOf(false) }

    val requestRemove: () -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (confirmRemove) showConfirm = true else remove.onClick()
    }
    val doRestore: () -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        restore?.onClick?.invoke()
    }

    if (showConfirm) {
        ConfirmDestructiveDialog(
            title = stringResource(R.string.trash_delete_forever_title),
            message = stringResource(R.string.trash_delete_forever_message),
            confirmLabel = remove.label,
            onConfirm = {
                showConfirm = false
                remove.onClick()
            },
            onDismiss = { showConfirm = false }
        )
    }

    SwipeableLogCard(
        onEdit = doRestore,
        onDelete = requestRemove,
        modifier = modifier,
        startLabel = restore?.label.orEmpty(),
        startIcon = restore?.icon ?: remove.icon,
        endLabel = remove.label,
        endIcon = remove.icon,
        enableStartToEnd = restore != null && swipeToRestore,
        enableEndToStart = true
    ) {
        val interactionSource = remember { MutableInteractionSource() }
        val scale = rememberPressScale(interactionSource)
        Box {
            Surface(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    menuOpen = true
                },
                interactionSource = interactionSource,
                shape = RoundedCornerShape(Radius.md),
                color = Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .scale(scale)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = Sizes.minTouchTarget)
                        .padding(horizontal = Spacing.md, vertical = Spacing.md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    leading()
                    Spacer(modifier = Modifier.width(Spacing.md))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (titleLeading != null) {
                                titleLeading()
                                Spacer(modifier = Modifier.width(Spacing.sm))
                            }
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (subtitle.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = subtitleMaxLines,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(start = if (titleLeading != null) 28.dp else 0.dp)
                            )
                        }
                    }
                    if (amount != null) {
                        Spacer(modifier = Modifier.width(Spacing.sm))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = amount,
                                style = MaterialTheme.typography.titleMedium.asMoney(),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            if (previousAmount != null) {
                                Text(
                                    text = previousAmount,
                                    style = MaterialTheme.typography.labelSmall.asMoney()
                                        .copy(textDecoration = TextDecoration.LineThrough),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                if (restore != null) {
                    DropdownMenuItem(
                        text = { Text(restore.label) },
                        leadingIcon = { Icon(restore.icon, null) },
                        onClick = { menuOpen = false; doRestore() }
                    )
                }
                DropdownMenuItem(
                    text = { Text(remove.label, color = MaterialTheme.colorScheme.error) },
                    leadingIcon = { Icon(remove.icon, null, tint = MaterialTheme.colorScheme.error) },
                    onClick = { menuOpen = false; requestRemove() }
                )
            }
        }
    }
}

/** 44dp rounded square in the same footprint as [com.alpha.spendtracker.ui.components.DateBadge]. */
@Composable
internal fun TrashGlyph(icon: ImageVector, tint: Color) {
    Surface(
        shape = RoundedCornerShape(Radius.md),
        color = tint.copy(alpha = 0.12f),
        modifier = Modifier.size(Sizes.dateBadgeCompact)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(Sizes.iconAction))
        }
    }
}

@Composable
private fun TrashEmptyState(isDeletedView: Boolean) {
    Box(modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.xl), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f),
                modifier = Modifier.size(72.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isDeletedView) Icons.Rounded.DeleteSweep else com.alpha.spendtracker.ui.icons.AppIcons.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(Spacing.md))
            Text(
                text = stringResource(if (isDeletedView) R.string.trash_empty else R.string.no_modifications_tracked),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(Spacing.xs))
            Text(
                text = stringResource(if (isDeletedView) R.string.trash_empty_body else R.string.edited_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun ConfirmDestructiveDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = { Text(message) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) { Text(confirmLabel, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}
