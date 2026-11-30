package com.alpha.spendtracker.ui.screens

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.alpha.spendtracker.R
import com.alpha.spendtracker.data.RecycleBin
import com.alpha.spendtracker.data.Spend
import com.alpha.spendtracker.data.SpendHistory
import com.alpha.spendtracker.data.asSpend
import com.alpha.spendtracker.ui.components.APP_COLOR_BY_NAME
import com.alpha.spendtracker.ui.components.APP_PRESETS
import com.alpha.spendtracker.ui.components.AppIconImage
import com.alpha.spendtracker.ui.components.DateBadge
import com.alpha.spendtracker.ui.components.PersonInitialAvatar
import com.alpha.spendtracker.ui.components.formatCurrency
import com.alpha.spendtracker.ui.components.getCategoryAccentColor
import com.alpha.spendtracker.ui.components.getLocalizedPresetName
import com.alpha.spendtracker.ui.components.resolveTitleAndSubtitle
import com.alpha.spendtracker.ui.theme.Sizes
import com.alpha.spendtracker.util.rememberTranslatedText

/**
 * Recycle Bin + Update History for spend records, shared by History and Dues — the [title] and
 * the pre-filtered [deletedHistory]/[updatedHistory] lists are all that differ.
 *
 * [currentSpends] lets an edited row show what the edit changed (the snapshot is the version
 * *before* the edit; the version after is the next snapshot, or the live spend).
 */
@Composable
fun TransactionHistoryScreen(
    title: String,
    deletedHistory: List<SpendHistory>,
    updatedHistory: List<SpendHistory>,
    onRestoreHistory: (SpendHistory) -> Unit,
    onPermanentlyDeleteHistory: (SpendHistory) -> Unit,
    onEmptyTrash: () -> Unit,
    onClearUpdateHistory: () -> Unit,
    onBack: () -> Unit,
    currentSpends: List<Spend> = emptyList()
) {
    val nextVersions = remember(updatedHistory, currentSpends) {
        RecycleBin.nextVersions(updatedHistory, currentSpends)
    }
    val restoreLabel = stringResource(R.string.trash_restore)
    val deleteForeverLabel = stringResource(R.string.trash_delete_forever)
    val removeLabel = stringResource(R.string.trash_remove_from_history)

    RecycleBinScaffold(
        title = title,
        deleted = deletedHistory,
        edited = updatedHistory,
        recordedAt = { it.recordedAt },
        key = { it.historyUuid },
        onBack = onBack,
        onEmptyTrash = onEmptyTrash,
        onClearEdited = onClearUpdateHistory
    ) { item, isDeletedView, modifier ->
        if (isDeletedView) {
            SpendTrashRow(
                before = item,
                after = null,
                restore = TrashAction(restoreLabel, Icons.Rounded.Restore) { onRestoreHistory(item) },
                remove = TrashAction(deleteForeverLabel, Icons.Rounded.DeleteForever) { onPermanentlyDeleteHistory(item) },
                confirmRemove = true,
                modifier = modifier
            )
        } else {
            // Edited spends keep their existing behaviour: the log can be removed, not reverted.
            SpendTrashRow(
                before = item,
                after = nextVersions[item.historyUuid],
                restore = null,
                remove = TrashAction(removeLabel, Icons.Rounded.Delete) { onPermanentlyDeleteHistory(item) },
                confirmRemove = false,
                modifier = modifier
            )
        }
    }
}

/**
 * A spend snapshot drawn exactly like a History row (date badge, app icon or person initial,
 * title/subtitle from [resolveTitleAndSubtitle], amount on the right). With [after] set it is an
 * edit: the title is the record as it is now, the subtitle lists what changed, and a changed
 * amount shows the old figure struck through under the new one.
 */
@Composable
private fun SpendTrashRow(
    before: SpendHistory,
    after: Spend?,
    restore: TrashAction?,
    remove: TrashAction,
    confirmRemove: Boolean,
    modifier: Modifier
) {
    val beforeSpend = remember(before) { before.asSpend() }
    val shown = after ?: beforeSpend
    val (rawTitle, beforeSubtitle) = remember(beforeSpend) { resolveTitleAndSubtitle(beforeSpend) }
    val title by rememberTranslatedText(if (after != null) resolveTitleAndSubtitle(after).first else rawTitle)

    // The change summary is already built from localized preset names + the user's own notes,
    // so only the plain subtitle goes through the translator (as History's rows do).
    val changes = if (after != null) editSummary(beforeSpend, after) else ""
    val translatedSubtitle by rememberTranslatedText(beforeSubtitle)
    val subtitle = changes.ifBlank { translatedSubtitle }

    val isLendBorrow = shown.purpose == "Lending" || shown.purpose == "Borrowing"
    val categoryAccent = getCategoryAccentColor(shown.purpose, shown.category)
    val appAccent = APP_COLOR_BY_NAME[shown.appName]
        ?: APP_PRESETS.find { it.displayName.equals(shown.appName, ignoreCase = true) }?.color
        ?: categoryAccent
    val personColor = if (shown.purpose == "Borrowing") MaterialTheme.colorScheme.error
    else MaterialTheme.colorScheme.onSurface

    val amountChanged = after != null && after.amount != before.amount

    TrashRow(
        title = title,
        subtitle = subtitle,
        leading = { DateBadge(timestamp = shown.timestamp, size = Sizes.dateBadgeCompact) },
        titleLeading = {
            if (isLendBorrow) {
                PersonInitialAvatar(personName = title, backgroundColor = personColor, modifier = Modifier.size(20.dp))
            } else {
                AppIconImage(appName = shown.appName, fallbackColor = appAccent, modifier = Modifier.size(20.dp))
            }
        },
        amount = "₹${formatCurrency(shown.amount)}",
        previousAmount = if (amountChanged) "₹${formatCurrency(before.amount)}" else null,
        subtitleMaxLines = if (changes.isNotBlank()) 2 else 1,
        restore = restore,
        remove = remove,
        confirmRemove = confirmRemove,
        modifier = modifier
    )
}

/**
 * "Food → Groceries · Lunch → Team lunch". Amount changes are left out (shown beside the row);
 * an edit is only logged when amount, purpose or notes changed, so this is blank only for an
 * amount-only edit.
 */
private fun editSummary(before: Spend, after: Spend): String {
    val parts = mutableListOf<String>()
    if (before.purpose != after.purpose) {
        parts += "${getLocalizedPresetName(before.purpose)} → ${getLocalizedPresetName(after.purpose)}"
    }
    if (before.notes.trim() != after.notes.trim()) {
        parts += "${before.notes.trim().ifBlank { "—" }} → ${after.notes.trim().ifBlank { "—" }}"
    }
    return parts.joinToString(" · ")
}

/** Dues variant — a thin wrapper over [TransactionHistoryScreen]. */
@Composable
fun LendBorrowHistoryScreen(
    deletedHistory: List<SpendHistory>,
    updatedHistory: List<SpendHistory>,
    onRestoreHistory: (SpendHistory) -> Unit,
    onPermanentlyDeleteHistory: (SpendHistory) -> Unit,
    onEmptyTrash: () -> Unit,
    onClearUpdateHistory: () -> Unit,
    onBack: () -> Unit,
    currentSpends: List<Spend> = emptyList()
) {
    TransactionHistoryScreen(
        title = stringResource(R.string.dues_history),
        deletedHistory = deletedHistory,
        updatedHistory = updatedHistory,
        onRestoreHistory = onRestoreHistory,
        onPermanentlyDeleteHistory = onPermanentlyDeleteHistory,
        onEmptyTrash = onEmptyTrash,
        onClearUpdateHistory = onClearUpdateHistory,
        onBack = onBack,
        currentSpends = currentSpends
    )
}
