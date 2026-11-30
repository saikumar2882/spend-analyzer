package com.alpha.spendtracker.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.alpha.spendtracker.R
import com.alpha.spendtracker.data.NoteHistory
import com.alpha.spendtracker.data.NoteItemType
import com.alpha.spendtracker.ui.components.DateBadge
import com.alpha.spendtracker.ui.components.formatCurrency
import com.alpha.spendtracker.ui.icons.AppIcons
import com.alpha.spendtracker.ui.theme.Sizes

/** Recycle Bin + Update History for notes and note entries, on the shared [RecycleBinScaffold]. */
@Composable
fun NotesHistoryScreen(
    deletedHistory: List<NoteHistory>,
    updatedHistory: List<NoteHistory>,
    currencySymbol: String,
    onRestore: (NoteHistory) -> Unit,
    onPermanentlyDelete: (NoteHistory) -> Unit,
    onEmptyTrash: () -> Unit,
    onClearUpdateHistory: () -> Unit,
    onBack: () -> Unit
) {
    val restoreLabel = stringResource(R.string.trash_restore)
    val restoreVersionLabel = stringResource(R.string.trash_restore_version)
    val deleteForeverLabel = stringResource(R.string.trash_delete_forever)
    val removeLabel = stringResource(R.string.trash_remove_from_history)

    RecycleBinScaffold(
        title = stringResource(R.string.notes_history),
        deleted = deletedHistory,
        edited = updatedHistory,
        recordedAt = { it.recordedAt },
        key = { it.historyUuid },
        onBack = onBack,
        onEmptyTrash = onEmptyTrash,
        onClearEdited = onClearUpdateHistory
    ) { item, isDeletedView, modifier ->
        NoteTrashRow(
            history = item,
            currencySymbol = currencySymbol,
            restore = TrashAction(
                if (isDeletedView) restoreLabel else restoreVersionLabel,
                Icons.Rounded.Restore
            ) { onRestore(item) },
            remove = if (isDeletedView) {
                TrashAction(deleteForeverLabel, Icons.Rounded.DeleteForever) { onPermanentlyDelete(item) }
            } else {
                TrashAction(removeLabel, Icons.Rounded.Delete) { onPermanentlyDelete(item) }
            },
            confirmRemove = isDeletedView,
            // Reverting an edit by an accidental swipe is too easy; the menu still offers it.
            swipeToRestore = isDeletedView,
            modifier = modifier
        )
    }
}

@Composable
private fun NoteTrashRow(
    history: NoteHistory,
    currencySymbol: String,
    restore: TrashAction,
    remove: TrashAction,
    confirmRemove: Boolean,
    swipeToRestore: Boolean,
    modifier: Modifier
) {
    val isNote = history.itemType == NoteItemType.NOTE
    val title = history.title.ifBlank { stringResource(R.string.trash_untitled) }

    if (isNote) {
        val accent = NOTE_COLORS[((history.colorIndex % NOTE_COLORS.size) + NOTE_COLORS.size) % NOTE_COLORS.size]
        TrashRow(
            title = title,
            subtitle = stringResource(R.string.trash_item_note),
            leading = { TrashGlyph(icon = AppIcons.Notes, tint = accent) },
            restore = restore,
            remove = remove,
            confirmRemove = confirmRemove,
            swipeToRestore = swipeToRestore,
            modifier = modifier
        )
    } else {
        TrashRow(
            title = title,
            subtitle = history.detail?.takeIf { it.isNotBlank() } ?: stringResource(R.string.trash_item_entry),
            leading = {
                if (history.date > 0) {
                    DateBadge(timestamp = history.date, size = Sizes.dateBadgeCompact)
                } else {
                    TrashGlyph(icon = AppIcons.Notes, tint = MaterialTheme.colorScheme.primary)
                }
            },
            amount = if (history.amount > 0) "$currencySymbol${formatCurrency(history.amount)}" else null,
            restore = restore,
            remove = remove,
            confirmRemove = confirmRemove,
            swipeToRestore = swipeToRestore,
            modifier = modifier
        )
    }
}
