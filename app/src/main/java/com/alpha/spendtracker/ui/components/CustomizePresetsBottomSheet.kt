/**
 * Bottom Sheet that allows users to reorder and personalize Payment Apps and Categories.
 * Cards are reordered by dragging (long-press the card, or grab its handle), plus Pin to Top
 * and Reset to Default. Move up/down remain available as accessibility actions.
 */
package com.alpha.spendtracker.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import com.alpha.spendtracker.ui.theme.Radius
import com.alpha.spendtracker.ui.theme.Sizes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alpha.spendtracker.R
import com.alpha.spendtracker.data.CustomPresets
import com.alpha.spendtracker.ui.theme.isAppInDarkTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomizeAppPresetsSheet(
    currentOrderedPresets: List<AppPreset>,
    onSaveOrder: (List<String>) -> Unit,
    onResetDefault: () -> Unit,
    onDismiss: () -> Unit,
    onRemoveApp: (AppPreset) -> Unit = {},
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
) {
    // Not keyed on the incoming list: removing a custom app updates it, and re-seeding here would drop reorders not yet saved.
    val itemsList = remember {
        mutableStateListOf<AppPreset>().apply { addAll(currentOrderedPresets) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        CustomizePresetsSheetContent(
            title = stringResource(R.string.customize_payment_apps),
            subtitle = stringResource(R.string.reorder_apps_subtitle),
            itemList = itemsList,
            getItemKey = { it.id },
            isRemovable = { CustomPresets.isCustomAppId(it.id) },
            onRemove = onRemoveApp,
            getItemTitle = { getLocalizedPresetName(it.displayName) },
            getItemIcon = { app ->
                AppIconImage(
                    appName = app.displayName,
                    fallbackColor = app.color,
                    modifier = Modifier.size(36.dp)
                )
            },
            onSave = {
                onSaveOrder(itemsList.map { it.id })
                onDismiss()
            },
            onReset = {
                onResetDefault()
                onDismiss()
            },
            onDismiss = onDismiss
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomizeCategoryPresetsSheet(
    currentOrderedItems: List<CategoryPresetItem>,
    onSaveOrder: (List<String>) -> Unit,
    onResetDefault: () -> Unit,
    onDismiss: () -> Unit,
    customCategoryNames: List<String> = emptyList(),
    onRemoveCategory: (String) -> Unit = {},
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
) {
    val itemsList = remember {
        mutableStateListOf<CategoryPresetItem>().apply { addAll(currentOrderedItems) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        CustomizePresetsSheetContent(
            title = stringResource(R.string.customize_categories),
            subtitle = stringResource(R.string.reorder_categories_subtitle),
            itemList = itemsList,
            getItemKey = { it.canonicalName },
            isRemovable = { item -> customCategoryNames.any { it == item.canonicalName } },
            onRemove = { onRemoveCategory(it.canonicalName) },
            getItemTitle = { getLocalizedPresetName(it.displayName) },
            getItemIcon = { category ->
                val color = category.getColor()
                val isDark = isAppInDarkTheme
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(color.copy(alpha = if (isDark) 0.25f else 0.15f))
                ) {
                    Icon(
                        imageVector = category.icon,
                        contentDescription = null,
                        tint = color,
                        modifier = Modifier.size(20.dp)
                    )
                }
            },
            onSave = {
                onSaveOrder(itemsList.map { it.canonicalName })
                onDismiss()
            },
            onReset = {
                onResetDefault()
                onDismiss()
            },
            onDismiss = onDismiss
        )
    }
}

@Composable
private fun <T> CustomizePresetsSheetContent(
    title: String,
    subtitle: String,
    itemList: MutableList<T>,
    getItemKey: (T) -> String,
    getItemTitle: (T) -> String,
    getItemIcon: @Composable (T) -> Unit,
    isRemovable: (T) -> Boolean = { false },
    onRemove: (T) -> Unit = {},
    onSave: () -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.85f)
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, contentDescription = "Close")
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Reorderable list: long-press a card (or grab its handle) and drag it up or down.
        val listState = rememberLazyListState()
        val dragState = rememberDragReorderState(listState) { from, to ->
            itemList.add(to, itemList.removeAt(from))
        }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 4.dp)
        ) {
            itemsIndexed(
                items = itemList,
                key = { _, item -> getItemKey(item) },
                contentType = { _, _ -> "reorderRow" }
            ) { index, item ->
                val key = getItemKey(item)
                val isDragging = dragState.isDragging(key)
                val itemModifier = when {
                    isDragging -> Modifier
                        .zIndex(1f)
                        .graphicsLayer { translationY = dragState.draggingItemOffset }
                    dragState.isSettling(key) -> Modifier
                        .zIndex(1f)
                        .graphicsLayer { translationY = dragState.settlingOffset }
                    else -> Modifier.animateItem()
                }
                ReorderableItemRow(
                    title = getItemTitle(item),
                    icon = { getItemIcon(item) },
                    index = index,
                    totalCount = itemList.size,
                    isDragging = isDragging,
                    modifier = itemModifier.pointerInput(key) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { dragState.onDragStart(key) },
                            onDrag = { change, amount ->
                                change.consume()
                                dragState.onDrag(amount.y)
                            },
                            onDragEnd = dragState::onDragEnd,
                            onDragCancel = dragState::onDragEnd
                        )
                    },
                    handleModifier = Modifier.pointerInput(key) {
                        detectDragGestures(
                            onDragStart = { dragState.onDragStart(key) },
                            onDrag = { change, amount ->
                                change.consume()
                                dragState.onDrag(amount.y)
                            },
                            onDragEnd = dragState::onDragEnd,
                            onDragCancel = dragState::onDragEnd
                        )
                    },
                    onRemove = if (isRemovable(item)) {
                        {
                            itemList.remove(item)
                            onRemove(item)
                        }
                    } else null,
                    onMoveToTop = {
                        val element = itemList.removeAt(index)
                        itemList.add(0, element)
                    },
                    onMoveUp = {
                        if (index > 0) {
                            val element = itemList.removeAt(index)
                            itemList.add(index - 1, element)
                        }
                    },
                    onMoveDown = {
                        if (index < itemList.size - 1) {
                            val element = itemList.removeAt(index)
                            itemList.add(index + 1, element)
                        }
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Action Buttons Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = onReset,
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.reset_default))
            }

            Button(
                onClick = onSave,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    stringResource(R.string.save_order),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}

@Composable
private fun ReorderableItemRow(
    title: String,
    icon: @Composable () -> Unit,
    index: Int,
    totalCount: Int,
    isDragging: Boolean,
    onMoveToTop: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    modifier: Modifier = Modifier,
    handleModifier: Modifier = Modifier,
    onRemove: (() -> Unit)? = null
) {
    val isTopItem = index == 0
    val raised = isTopItem || isDragging
    val pinLabel = stringResource(R.string.pin_to_top)
    val upLabel = stringResource(R.string.move_up)
    val downLabel = stringResource(R.string.move_down)

    Surface(
        color = if (raised) MaterialTheme.colorScheme.surface else Color.Transparent,
        shape = RoundedCornerShape(Radius.md),
        shadowElevation = if (isDragging) 6.dp else if (isTopItem) 2.dp else 0.dp,
        tonalElevation = if (raised) 2.dp else 0.dp,
        border = if (isDragging) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
        } else null,
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                // Drag is a pointer gesture; TalkBack users reorder through these actions.
                customActions = buildList {
                    if (index > 0) {
                        add(CustomAccessibilityAction(pinLabel) { onMoveToTop(); true })
                        add(CustomAccessibilityAction(upLabel) { onMoveUp(); true })
                    }
                    if (index < totalCount - 1) {
                        add(CustomAccessibilityAction(downLabel) { onMoveDown(); true })
                    }
                }
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = Sizes.minTouchTarget)
                .padding(start = 12.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                icon()
            }

            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (isTopItem) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 15.sp
                    ),
                    color = if (isTopItem) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )

                if (isTopItem) {
                    Text(
                        text = "• Top",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        ),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (index > 0) {
                    IconButton(onClick = onMoveToTop) {
                        Icon(
                            imageVector = Icons.Rounded.VerticalAlignTop,
                            contentDescription = pinLabel,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (onRemove != null) {
                    IconButton(onClick = onRemove) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.remove_from_list),
                            tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Drag handle: starts a drag immediately, no long-press needed.
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = handleModifier.size(Sizes.minTouchTarget)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragIndicator,
                        contentDescription = stringResource(R.string.drag_to_reorder),
                        tint = if (isDragging) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

/**
 * Drag-to-reorder for a keyed [LazyColumn]. The dragged item is followed by key, not index, so it
 * keeps its gesture as it moves through the list; it swaps with whichever item its centre crosses,
 * and the list auto-scrolls when it is dragged past either edge.
 */
@Stable
private class DragReorderState(
    private val listState: LazyListState,
    private val scope: CoroutineScope,
    private val haptics: HapticFeedback,
    private val onMove: (from: Int, to: Int) -> Unit
) {
    var draggingKey by mutableStateOf<Any?>(null)
        private set
    private var initialOffset by mutableFloatStateOf(0f)
    private var draggedDelta by mutableFloatStateOf(0f)

    var settlingKey by mutableStateOf<Any?>(null)
        private set
    private val settle = Animatable(0f)
    val settlingOffset: Float get() = settle.value

    private var autoScroll: Job? = null

    private val draggingInfo: LazyListItemInfo?
        get() = draggingKey?.let { key -> listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key } }

    /** Visual shift of the dragged item from where the list currently lays it out. */
    val draggingItemOffset: Float
        get() = draggingInfo?.let { initialOffset + draggedDelta - it.offset } ?: 0f

    fun isDragging(key: Any) = draggingKey == key
    fun isSettling(key: Any) = settlingKey == key

    fun onDragStart(key: Any) {
        val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key } ?: return
        draggingKey = key
        initialOffset = info.offset.toFloat()
        draggedDelta = 0f
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun onDrag(deltaY: Float) {
        draggedDelta += deltaY
        val dragging = draggingInfo ?: return
        val start = dragging.offset + draggingItemOffset
        val end = start + dragging.size
        val middle = (start + end) / 2f

        val target = listState.layoutInfo.visibleItemsInfo.firstOrNull {
            it.key != dragging.key && middle.toInt() in it.offset..(it.offset + it.size)
        }
        if (target != null) {
            // Moving the first visible item makes LazyColumn scroll to keep it in place; pin the scroll.
            if (dragging.index == listState.firstVisibleItemIndex || target.index == listState.firstVisibleItemIndex) {
                val idx = listState.firstVisibleItemIndex
                val off = listState.firstVisibleItemScrollOffset
                scope.launch { listState.scrollToItem(idx, off) }
            }
            onMove(dragging.index, target.index)
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            return
        }

        val viewport = listState.layoutInfo
        val overscroll = when {
            draggedDelta > 0 -> (end - viewport.viewportEndOffset).coerceAtLeast(0f)
            draggedDelta < 0 -> (start - viewport.viewportStartOffset).coerceAtMost(0f)
            else -> 0f
        }
        if (overscroll != 0f && autoScroll?.isActive != true) {
            autoScroll = scope.launch { listState.scrollBy(overscroll) }
        }
    }

    fun onDragEnd() {
        val key = draggingKey ?: return
        val leftover = draggingItemOffset
        draggingKey = null
        draggedDelta = 0f
        autoScroll?.cancel()
        // Glide the released card into its slot instead of snapping.
        settlingKey = key
        scope.launch {
            settle.snapTo(leftover)
            settle.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
            if (settlingKey == key) settlingKey = null
        }
    }
}

@Composable
private fun rememberDragReorderState(
    listState: LazyListState,
    onMove: (from: Int, to: Int) -> Unit
): DragReorderState {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val currentOnMove by rememberUpdatedState(onMove)
    return remember(listState, scope, haptics) {
        DragReorderState(listState, scope, haptics) { from, to -> currentOnMove(from, to) }
    }
}
