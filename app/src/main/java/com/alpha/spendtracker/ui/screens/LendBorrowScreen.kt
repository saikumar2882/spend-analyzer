package com.alpha.spendtracker.ui.screens

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import com.alpha.spendtracker.ui.theme.MotionDuration
import com.alpha.spendtracker.ui.theme.MotionEasing
import com.alpha.spendtracker.ui.theme.motionDuration
import com.alpha.spendtracker.ui.theme.rememberReduceMotion
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.alpha.spendtracker.data.Spend
import com.alpha.spendtracker.data.SpendHistory
import androidx.compose.ui.res.stringResource
import com.alpha.spendtracker.R
import com.alpha.spendtracker.util.rememberTranslatedText
import com.alpha.spendtracker.ui.theme.WindowWidthSizeClass
import com.alpha.spendtracker.ui.theme.rememberWindowWidthSizeClass
import com.alpha.spendtracker.ui.components.*
import com.alpha.spendtracker.ui.icons.AppIcons
import com.alpha.spendtracker.ui.theme.asMoney
import com.alpha.spendtracker.ui.theme.rememberPressScale
import com.alpha.spendtracker.ui.viewmodel.TimeFilter
import com.alpha.spendtracker.util.PdfExporter
import com.alpha.spendtracker.util.formatMonth
import com.alpha.spendtracker.util.formatShortDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LendBorrowScreen(
    allSpends: List<Spend>,
    deletedHistory: List<SpendHistory>,
    updatedHistory: List<SpendHistory>,
    onEditSpend: (Spend) -> Unit,
    onDeleteSpend: (Spend) -> Unit,
    onUpdateSpend: (Spend) -> Unit = {},
    onShowHistory: () -> Unit,
    onShowNotification: (String, NotificationType) -> Unit = { _, _ -> },
    // Hoisted by the caller so open/closed months survive leaving the screen (see MonthChoices).
    monthChoices: MonthChoices = rememberMonthChoices(),
    // Bumped by the caller when the Dues tab is tapped while already on Dues.
    scrollToTopSignal: Int = 0,
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    // One state for both layouts' list: only one of them is ever composed. Comes back where it was after
    // an edit that morphed from a row, so the row is there to shrink back into.
    val listState = rememberSpendMorphListState()
    val borrowedListState = rememberLazyListState()
    ScrollToTopOnSignal(if (selectedTab == 0) listState else borrowedListState, scrollToTopSignal)
    val mainTabs = listOf(stringResource(R.string.you_lent), stringResource(R.string.you_borrowed))
    var spendToDelete by remember { mutableStateOf<Spend?>(null) }
    var spendToSettle by remember { mutableStateOf<Spend?>(null) }
    var selectedSpendForAction by remember { mutableStateOf<Spend?>(null) }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedTimeFilter by rememberSaveable { mutableStateOf(TimeFilter.ALL) }
    var customDateRange by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showFilters by rememberSaveable { mutableStateOf(false) }

    var showExportPreview by remember { mutableStateOf(false) }
    var exportSpends by remember { mutableStateOf<List<Spend>>(emptyList()) }

    if (showExportPreview) {
        ModalBottomSheet(
            onDismissRequest = { showExportPreview = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            dragHandle = { BottomSheetDefaults.DragHandle() },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "PDF Report Preview",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                Spacer(modifier = Modifier.height(12.dp))

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(14.dp),
                    border = null
                ) {
                    val exportTotal = remember(exportSpends) { exportSpends.sumOf { it.amount } }
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        ExportTable(exportSpends, exportTotal)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = {
                            PdfExporter.exportToPdf(
                                context = context,
                                spends = exportSpends,
                                reportTitle = "Dues & Borrowing Report",
                                filePrefix = "dues_report",
                                includeSummaryCards = false,
                                share = true,
                                onShowNotification = onShowNotification
                            )
                            showExportPreview = false
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(Icons.Rounded.Share, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Share PDF", fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = {
                            PdfExporter.exportToPdf(
                                context = context,
                                spends = exportSpends,
                                reportTitle = "Dues & Borrowing Report",
                                filePrefix = "dues_report",
                                includeSummaryCards = false,
                                share = false,
                                onShowNotification = onShowNotification
                            )
                            showExportPreview = false
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                    ) {
                        Icon(Icons.Rounded.FileDownload, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Save PDF", fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Filtering runs on Dispatchers.Default and only the search text is debounced (see
    // rememberDebouncedFilter); the field stays bound to searchQuery, so typing is instant. Both
    // tabs are filtered in the same pass, so switching tabs is a plain lookup: it never shows the
    // other tab's rows for a frame while a background filter catches up.
    val filtered = rememberDebouncedFilter(
        query = searchQuery,
        params = DuesFilterParams(allSpends, selectedTimeFilter, customDateRange),
        compute = ::filterDues
    )
    val filteredSpends = if (selectedTab == 0) filtered.result.lent else filtered.result.borrowed

    val peopleCount = remember(filteredSpends) {
        calculatePeopleCount(filteredSpends)
    }

    // Grouped once here rather than inside the LazyColumn lambda, which re-ran it on every recomposition.
    val groupedSpends = remember(filteredSpends) {
        filteredSpends.groupBy { formatMonth(it.timestamp) }.toList()
    }

    // Same rule as History (see MonthSections). The tab is part of the key because "You lent" and
    // "You borrowed" are separate lists: closing September in one must not close it in the other.
    fun monthKey(month: String) = "$selectedTab|$month"
    val sections = rememberMonthSections(
        choices = monthChoices,
        newestKey = groupedSpends.firstOrNull()?.first?.let(::monthKey),
        // The *applied* query, so "searching" always agrees with the list on screen.
        searching = filtered.query.isNotBlank()
    )

    if (spendToDelete != null) {
        val currentSpendToDelete = spendToDelete!!
        DeleteConfirmationDialog(
            spend = currentSpendToDelete,
            onConfirm = {
                onDeleteSpend(currentSpendToDelete)
                spendToDelete = null
            },
            onDismiss = {
                spendToDelete = null
            }
        )
    }

    if (spendToSettle != null) {
        val currentSpendToSettle = spendToSettle!!
        PartialSettlementDialog(
            spend = currentSpendToSettle,
            onDismiss = { spendToSettle = null },
            onPartialSettle = { targetSpend, paidAmount ->
                val newAmount = (targetSpend.amount - paidAmount).coerceAtLeast(0.0)
                val currentDate = SimpleDateFormat("dd MMM", Locale.getDefault()).format(Date())
                val paidFormatted = formatCurrency(paidAmount)
                val noteEntry = "[Paid ₹$paidFormatted on $currentDate]"
                val updatedNotes = if (targetSpend.notes.isBlank()) noteEntry else "${targetSpend.notes}\n$noteEntry"
                val updated = targetSpend.copy(
                    amount = newAmount,
                    notes = updatedNotes,
                    updatedAt = System.currentTimeMillis()
                )
                onUpdateSpend(updated)
                onShowNotification("Partial repayment of ₹$paidFormatted recorded", NotificationType.SUCCESS)
                spendToSettle = null
            },
            onFullSettle = { targetSpend ->
                onDeleteSpend(targetSpend)
                onShowNotification("Dues marked as fully settled", NotificationType.SUCCESS)
                spendToSettle = null
            }
        )
    }

    if (selectedSpendForAction != null) {
        val actionSpend = selectedSpendForAction!!
        val (personName, _) = parseLendBorrowNotes(actionSpend.notes, actionSpend.appName)
        val displayTitle = if (personName.isNotBlank()) personName else actionSpend.purpose.ifBlank { "Dues" }

        ModalBottomSheet(
            onDismissRequest = { selectedSpendForAction = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Pending Balance: ₹${formatCurrency(actionSpend.amount)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(4.dp))

                Surface(
                    onClick = {
                        val target = actionSpend
                        selectedSpendForAction = null
                        spendToSettle = target
                    },
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.Payments, null, tint = MaterialTheme.colorScheme.primary)
                        Text("Partial Repayment", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
                    }
                }

                Surface(
                    onClick = {
                        val target = actionSpend
                        selectedSpendForAction = null
                        onDeleteSpend(target)
                        onShowNotification("Dues marked as fully settled", NotificationType.SUCCESS)
                    },
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text("Mark Paid & Clear", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }

                Surface(
                    onClick = {
                        val target = actionSpend
                        selectedSpendForAction = null
                        onEditSpend(target)
                    },
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.Edit, null, tint = MaterialTheme.colorScheme.onSurface)
                        Text("Edit Record", style = MaterialTheme.typography.bodyLarge)
                    }
                }

                Surface(
                    onClick = {
                        val target = actionSpend
                        selectedSpendForAction = null
                        spendToDelete = target
                    },
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error)
                        Text("Delete Record", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        // Segmented Tabs ("You lent" / "You borrowed")
        SegmentedTabs(
            tabs = mainTabs,
            selectedIndex = selectedTab,
            onSelect = { selectedTab = it }
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Search, filter, export & history toolbar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SearchField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.weight(1f)
            )

            FilterToggleButton(active = showFilters, onClick = { showFilters = !showFilters })

            val exportInteraction = remember { MutableInteractionSource() }
            val exportScale = rememberPressScale(exportInteraction)
            Surface(
                onClick = {
                    exportSpends = filteredSpends
                    showExportPreview = true
                },
                interactionSource = exportInteraction,
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .size(44.dp)
                    .scale(exportScale)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.FileDownload,
                        contentDescription = "Export A4 PDF Report",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            val historyCount = deletedHistory.size + updatedHistory.size
            HistoryIconButton(
                count = historyCount,
                onClick = onShowHistory
            )
        }

        val reduceMotion = rememberReduceMotion()
        val filterDur = motionDuration(MotionDuration.SHORT, reduceMotion)
        AnimatedVisibility(
            visible = showFilters,
            enter = fadeIn(tween(filterDur)) + expandVertically(tween(filterDur)),
            exit = fadeOut(tween(filterDur)) + shrinkVertically(tween(filterDur))
        ) {
            Column {
                Spacer(modifier = Modifier.height(12.dp))
                val timeFilters = remember {
                    listOf(
                        TimeFilter.ALL to "All Time",
                        TimeFilter.DAY to "Today",
                        TimeFilter.WEEK to "This Week",
                        TimeFilter.MONTH to "This Month",
                        TimeFilter.YEAR to "This Year"
                    )
                }
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(timeFilters, key = { it.first.name }) { (filter, label) ->
                        FilterChip(
                            selected = selectedTimeFilter == filter,
                            onClick = { selectedTimeFilter = filter },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        )
                    }
                    item(key = "custom") {
                        val range = customDateRange
                        val customLabel = if ((selectedTimeFilter == TimeFilter.CUSTOM) && (range != null)) {
                            "${formatShortDate(range.first)} – ${formatShortDate(range.second)}"
                        } else {
                            "Custom"
                        }
                        FilterChip(
                            selected = selectedTimeFilter == TimeFilter.CUSTOM,
                            onClick = { showDatePicker = true },
                            label = { Text(customLabel, style = MaterialTheme.typography.labelMedium) },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.DateRange,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        )
                    }
                }
            }
        }

        if (showDatePicker) {
            DateRangePickerModal(
                initialStart = customDateRange?.first,
                initialEnd = customDateRange?.second,
                onDismiss = { showDatePicker = false },
                onConfirm = { start, end ->
                    customDateRange = start to end
                    selectedTimeFilter = TimeFilter.CUSTOM
                    showDatePicker = false
                }
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        val windowWidthClass = rememberWindowWidthSizeClass()
        val isCompact = windowWidthClass == WindowWidthSizeClass.COMPACT

        if (isCompact) {
            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    val dur = motionDuration(MotionDuration.MEDIUM, reduceMotion)
                    val outDur = motionDuration(150, reduceMotion)
                    val inDelay = motionDuration(70, reduceMotion)
                    if (reduceMotion) {
                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    } else {
                        val forward = targetState > initialState
                        (slideInHorizontally(tween(dur, easing = MotionEasing)) { if (forward) it / 8 else -it / 8 } +
                            fadeIn(tween(dur - inDelay, delayMillis = inDelay, easing = MotionEasing)))
                            .togetherWith(slideOutHorizontally(tween(dur, easing = MotionEasing)) { if (forward) -it / 8 else it / 8 } +
                                fadeOut(tween(outDur, easing = MotionEasing)))
                            .using(SizeTransform(clip = false))
                    }
                },
                label = "dues_tab_content"
            ) { targetTab ->
            val tabSpends = if (targetTab == 0) filtered.result.lent else filtered.result.borrowed
            val tabPeopleCount = remember(tabSpends) { calculatePeopleCount(tabSpends) }
            val tabGroupedSpends = remember(tabSpends) {
                tabSpends.groupBy { formatMonth(it.timestamp) }.toList()
            }
            if (tabSpends.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 60.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.size(72.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.SwapHoriz,
                                    contentDescription = null,
                                    modifier = Modifier.size(32.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "No ${mainTabs[targetTab].lowercase()} records",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (targetTab == 0) "Money you lend to others will appear here."
                                   else "Money you borrow from others will appear here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                // No spacedBy here: a month's header and its rows are separate items now (so the
                // header can stick), and the rows sit flush. The 16dp between the hero and each
                // month is spelled out instead (the hero's trailing spacer, a gap item per month).
                val tabListState = if (targetTab == 0) listState else borrowedListState
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = tabListState,
                    contentPadding = PaddingValues(bottom = 120.dp)
                ) {
                    // Summary Hero Balance Card (scrolls away; only the month headers stick)
                    item(key = "summary-hero-$targetTab", contentType = "summary") {
                        Column {
                            SummaryHeroCard(
                                isLending = targetTab == 0,
                                totalAmount = tabSpends.sumOf { it.amount },
                                peopleCount = tabPeopleCount
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                        }
                    }

                    duesMonthItems(
                        groupedSpends = tabGroupedSpends,
                        selectedTab = targetTab,
                        keyPrefix = "group",
                        gap = 16.dp,
                        isExpanded = { sections.isExpanded("$targetTab|$it") },
                        onToggle = { sections.toggle("$targetTab|$it") },
                        highlightQuery = filtered.query,
                        onEditSpend = onEditSpend,
                        onDeleteSpend = { spendToDelete = it },
                        onSettleSpend = { spendToSettle = it }
                    )
                }
            }
            }
        } else {
            // Dual-Pane Layout for Foldables / Tablets
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1.1f)
                        .fillMaxSize()
                ) {
                    if (filteredSpends.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No ${mainTabs[selectedTab].lowercase()} records found.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            state = listState,
                            contentPadding = PaddingValues(bottom = 120.dp)
                        ) {
                            duesMonthItems(
                                groupedSpends = groupedSpends,
                                selectedTab = selectedTab,
                                keyPrefix = "group-dual",
                                gap = 12.dp,
                                isExpanded = { sections.isExpanded(monthKey(it)) },
                                onToggle = { sections.toggle(monthKey(it)) },
                                highlightQuery = filtered.query,
                                onEditSpend = onEditSpend,
                                onDeleteSpend = { spendToDelete = it },
                                onSettleSpend = { spendToSettle = it }
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(0.9f)
                        .fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    SummaryHeroCard(
                        isLending = selectedTab == 0,
                        totalAmount = filteredSpends.sumOf { it.amount },
                        peopleCount = peopleCount
                    )

                    Surface(
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.03f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Dues Overview & Insights",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            val lentTotal = remember(allSpends) { allSpends.filter { it.purpose == "Lending" }.sumOf { it.amount } }
                            val borrowedTotal = remember(allSpends) { allSpends.filter { it.purpose == "Borrowing" }.sumOf { it.amount } }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Total Lent:", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("₹${formatCurrency(lentTotal)}", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Total Borrowed:", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("₹${formatCurrency(borrowedTotal)}", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.error)
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Net Dues Balance:", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
                                val net = lentTotal - borrowedTotal
                                Text(
                                    text = "${if (net >= 0) "+" else "-"}₹${formatCurrency(kotlin.math.abs(net))}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (net >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                )
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            Button(
                                onClick = {
                                    exportSpends = filteredSpends
                                    showExportPreview = true
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Export Dues Report")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryHeroCard(
    isLending: Boolean,
    totalAmount: Double,
    peopleCount: Int
) {
    val reduceMotion = rememberReduceMotion()
    val animatedTotal by animateFloatAsState(
        targetValue = totalAmount.toFloat(),
        animationSpec = tween(motionDuration(MotionDuration.MEDIUM, reduceMotion)),
        label = "dues_hero_total"
    )
    val displayTotal = if (reduceMotion) totalAmount else animatedTotal.toDouble()
    val labelText = if (isLending) stringResource(R.string.total_outstanding_to_you) else stringResource(R.string.total_outstanding_by_you)
    val peopleText = stringResource(R.string.across_people, peopleCount)
    val cardBg = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.03f)
    val cardBorder = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
    val contentFg = MaterialTheme.colorScheme.onSurface

    Surface(
        color = cardBg,
        border = cardBorder,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = labelText,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    color = contentFg.copy(alpha = 0.85f)
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "₹${formatCurrency(displayTotal)}",
                    style = MaterialTheme.typography.headlineLarge.copy(fontSize = 32.sp).asMoney(),
                    color = contentFg
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = peopleText,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    color = contentFg.copy(alpha = 0.75f)
                )
            }

            Surface(
                color = contentFg.copy(alpha = 0.12f),
                shape = CircleShape,
                modifier = Modifier.size(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Group,
                        contentDescription = null,
                        tint = contentFg,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
    }
}

/**
 * One month of a Dues list: a sticky [MonthHeader] (pinned while its logs scroll under it, opaque in
 * the screen's own background colour so it looks the same when not pinned), then its rows when the
 * month is open. Each month after the first is preceded by a [gap] spacer, which replaces the
 * LazyColumn's old `spacedBy` between month groups while the rows inside a month stay flush.
 */
private fun LazyListScope.duesMonthItems(
    groupedSpends: List<Pair<String, List<Spend>>>,
    selectedTab: Int,
    keyPrefix: String,
    gap: Dp,
    isExpanded: (String) -> Boolean,
    onToggle: (String) -> Unit,
    highlightQuery: String,
    onEditSpend: (Spend) -> Unit,
    onDeleteSpend: (Spend) -> Unit,
    onSettleSpend: (Spend) -> Unit
) {
    groupedSpends.forEachIndexed { index, (monthHeader, spends) ->
        val monthSum = spends.sumOf { it.amount }
        val expanded = isExpanded(monthHeader)
        if (index > 0) {
            item(key = "$keyPrefix-gap-$monthHeader-$selectedTab", contentType = "gap") {
                Spacer(modifier = Modifier.height(gap))
            }
        }
        stickyHeader(key = "$keyPrefix-$monthHeader-$selectedTab", contentType = "month") {
            MonthHeader(
                month = monthHeader,
                total = monthSum,
                expanded = expanded,
                onToggle = { onToggle(monthHeader) },
                modifier = Modifier.background(MaterialTheme.colorScheme.background)
            )
        }
        if (expanded) {
            items(spends, key = { "$keyPrefix-row-${it.uuid}" }, contentType = { "row" }) { spend ->
                // Tap or swipe-to-edit grows this row into the edit screen (SharedSpendTransition).
                val editThis = morphingEdit(spend.uuid) { onEditSpend(spend) }
                SwipeableLogCard(
                    onEdit = editThis,
                    onDelete = { onDeleteSpend(spend) },
                    // Same as History: added/removed logs slide the rest into place instead of jumping.
                    modifier = Modifier.animateItem().spendRowMorph(spend.uuid)
                ) {
                    DuesSpendCard(
                        spend = spend,
                        isLending = selectedTab == 0,
                        onEdit = editThis,
                        onLongClick = { onSettleSpend(spend) },
                        highlightQuery = highlightQuery
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DuesSpendCard(
    spend: Spend,
    isLending: Boolean,
    onEdit: () -> Unit,
    onLongClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    // The search the list was filtered by; its matches are marked in the name and subtitle.
    highlightQuery: String = ""
) {
    val (title, subtitle) = resolveTitleAndSubtitle(spend)
    val displayTitle by rememberTranslatedText(title)
    val displaySubtitle by rememberTranslatedText(subtitle)
    val highlightedTitle = rememberSearchHighlight(displayTitle, highlightQuery)
    val highlightedSubtitle = rememberSearchHighlight(displaySubtitle, highlightQuery)
    val amountFg = MaterialTheme.colorScheme.onSurface

    Row(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onEdit, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            PersonInitialAvatar(
                personName = displayTitle,
                backgroundColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                modifier = Modifier.size(42.dp)
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column {
                Text(
                    text = highlightedTitle,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (displaySubtitle.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = highlightedSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(horizontalAlignment = Alignment.End) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "₹${formatCurrency(spend.amount)}",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = amountFg,
                    maxLines = 1
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = formatDayMonth(spend.timestamp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PartialSettlementDialog(
    spend: Spend,
    onDismiss: () -> Unit,
    onPartialSettle: (Spend, Double) -> Unit,
    onFullSettle: (Spend) -> Unit
) {
    val (personName, _) = parseLendBorrowNotes(spend.notes, spend.appName)
    val displayTitle = if (personName.isNotBlank()) personName else spend.purpose.ifBlank { "Dues" }
    var inputAmount by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Settle Dues — $displayTitle",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Current Pending Balance: ₹${formatCurrency(spend.amount)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = inputAmount,
                    onValueChange = { input ->
                        if (input.all { it.isDigit() || it == '.' }) {
                            inputAmount = input
                            errorMsg = null
                        }
                    },
                    label = { Text("Repayment Amount (₹)") },
                    placeholder = { Text("Enter amount paid") },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal
                    ),
                    isError = errorMsg != null,
                    supportingText = errorMsg?.let { { Text(it) } },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val quickPercents = listOf(0.25 to "25%", 0.5 to "50%", 1.0 to "Full")
                    quickPercents.forEach { (ratio, label) ->
                        AssistChip(
                            onClick = {
                                val calc = spend.amount * ratio
                                val formatted = if (calc % 1.0 == 0.0) calc.toLong().toString() else String.format(Locale.US, "%.2f", calc)
                                inputAmount = formatted
                                errorMsg = null
                            },
                            label = { Text(label) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val entered = inputAmount.toDoubleOrNull()
                    when {
                        entered == null || entered <= 0.0 -> {
                            errorMsg = "Enter a valid amount"
                        }
                        entered >= spend.amount -> {
                            onFullSettle(spend)
                        }
                        else -> {
                            onPartialSettle(spend, entered)
                        }
                    }
                },
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Confirm")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

private fun calculatePeopleCount(spends: List<Spend>): Int {
    val people = spends.map { spend ->
        val (personName, _) = parseLendBorrowNotes(spend.notes, spend.appName)
        personName
    }.filter { it.isNotBlank() }.distinct()
    return people.size
}

private fun formatDayMonth(millis: Long): String {
    val formatter = SimpleDateFormat("d MMM", Locale.getDefault())
    return formatter.format(Date(millis))
}

@Composable
private fun HistoryIconButton(count: Int, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interactionSource)
    Box {
        Surface(
            onClick = onClick,
            interactionSource = interactionSource,
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .size(44.dp)
                .scale(scale)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    AppIcons.History,
                    contentDescription = "Show history",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        if (count > 0) {
            Surface(
                color = MaterialTheme.colorScheme.error,
                shape = CircleShape,
                modifier = Modifier
                    .size(16.dp)
                    .align(Alignment.TopEnd)
                    .offset(x = 2.dp, y = (-2).dp),
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.surface)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = if (count > 9) "9+" else count.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onError,
                        fontSize = 9.sp
                    )
                }
            }
        }
    }
}

/** Everything Dues filters on except the search text, which is debounced separately. */
@Immutable
private data class DuesFilterParams(
    val allSpends: List<Spend>,
    val timeFilter: TimeFilter,
    val customDateRange: Pair<Long, Long>?
)

/** Both tabs' filtered lists, computed in one pass. */
@Immutable
private class DuesLists(val lent: List<Spend>, val borrowed: List<Spend>)

/**
 * Pure; runs on Dispatchers.Default via rememberDebouncedFilter (and once synchronously on entry).
 * Each list is exactly what the old per-tab filter produced for that tab (same predicates, same
 * order); the tab's purpose check just moved from the predicate to the split.
 */
private fun filterDues(searchQuery: String, params: DuesFilterParams): DuesLists {
    val q = searchQuery.trim()

    val calendar = Calendar.getInstance()
    val startOfToday = calendar.apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    val (filterStart, filterEnd) = getTimeBounds(params.timeFilter, startOfToday, calendar, params.customDateRange)

    val lent = ArrayList<Spend>()
    val borrowed = ArrayList<Spend>()
    for (spend in params.allSpends) {
        val bucket = when (spend.purpose) {
            "Lending" -> lent
            "Borrowing" -> borrowed
            else -> continue
        }
        val matchesQuery = q.isEmpty() ||
            spend.notes.contains(q, ignoreCase = true) ||
            spend.appName.contains(q, ignoreCase = true)
        val matchesTime = spend.timestamp in (filterStart..filterEnd)

        if (matchesQuery && matchesTime) bucket.add(spend)
    }
    return DuesLists(lent = lent, borrowed = borrowed)
}

private fun getTimeBounds(filter: TimeFilter, startOfToday: Long, calendar: Calendar, customRange: Pair<Long, Long>?): Pair<Long, Long> {
    return when (filter) {
        TimeFilter.DAY -> startOfToday to Long.MAX_VALUE
        TimeFilter.WEEK -> {
            calendar.timeInMillis = startOfToday
            calendar[Calendar.DAY_OF_WEEK] = calendar.firstDayOfWeek
            calendar.timeInMillis to Long.MAX_VALUE
        }
        TimeFilter.MONTH -> {
            calendar.timeInMillis = startOfToday
            calendar[Calendar.DAY_OF_MONTH] = 1
            calendar.timeInMillis to Long.MAX_VALUE
        }
        TimeFilter.YEAR -> {
            calendar.timeInMillis = startOfToday
            calendar[Calendar.DAY_OF_YEAR] = 1
            calendar.timeInMillis to Long.MAX_VALUE
        }
        TimeFilter.CUSTOM -> (customRange?.first ?: 0L) to (customRange?.second ?: Long.MAX_VALUE)
        else -> 0L to Long.MAX_VALUE
    }
}

/**
 * Pill segmented control. Dues tints the second tab ("You borrowed") with the error container;
 * the recycle-bin screens pass [accentSecondTab] = false for a neutral pair.
 */
@Composable
internal fun SegmentedTabs(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    accentSecondTab: Boolean = true
) {
    val reduceMotion = rememberReduceMotion()
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
        border = null
    ) {
        Row(
            modifier = Modifier
                .padding(4.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            tabs.forEachIndexed { index, title ->
                val isSelected = index == selectedIndex
                val neutral = index == 0 || !accentSecondTab
                val activeBg = if (neutral) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f) else MaterialTheme.colorScheme.errorContainer
                val activeFg = if (neutral) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onErrorContainer
                val tabBg by animateColorAsState(
                    targetValue = if (isSelected) activeBg else Color.Transparent,
                    animationSpec = tween(motionDuration(MotionDuration.SHORT, reduceMotion)),
                    label = "segmented_tab_bg"
                )
                val tabFg by animateColorAsState(
                    targetValue = if (isSelected) activeFg else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(motionDuration(MotionDuration.SHORT, reduceMotion)),
                    label = "segmented_tab_fg"
                )
                val tabInteraction = remember { MutableInteractionSource() }
                val tabScale = rememberPressScale(tabInteraction)

                Surface(
                    onClick = { onSelect(index) },
                    interactionSource = tabInteraction,
                    shape = CircleShape,
                    color = tabBg,
                    border = null,
                    shadowElevation = if (isSelected) 1.dp else 0.dp,
                    modifier = Modifier
                        .weight(1f)
                        .scale(tabScale)
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = tabFg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterToggleButton(active: Boolean, onClick: () -> Unit) {
    val reduceMotion = rememberReduceMotion()
    val interactionSource = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interactionSource)
    val bgColor by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = tween(motionDuration(MotionDuration.SHORT, reduceMotion)),
        label = "dues_filter_bg"
    )
    val tintColor by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(motionDuration(MotionDuration.SHORT, reduceMotion)),
        label = "dues_filter_tint"
    )
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        modifier = Modifier
            .size(44.dp)
            .scale(scale)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                Icons.Rounded.Tune,
                contentDescription = "Toggle filters",
                tint = tintColor,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun DeleteConfirmationDialog(
    spend: Spend,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Delete Record?",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column {
                Text(
                    text = "Are you sure you want to delete this record? It will be moved to the Recycle Bin.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(12.dp),
                    border = null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = getLocalizedPresetName(spend.appName),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "₹${formatCurrency(spend.amount)} • ${getLocalizedPresetName(spend.purpose)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) {
                Text("Delete", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface
    )
}

@Composable
private fun ExportTable(spends: List<Spend>, total: Double, modifier: Modifier = Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    val sdf = remember(locale) { SimpleDateFormat("dd MMM yy", locale) }
    val generatedDate = remember(locale) {
        SimpleDateFormat("dd MMM yyyy, hh:mm a", locale).format(System.currentTimeMillis())
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp)
    ) {
        Text(
            "Dues & Borrowing Report",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            stringResource(R.string.generated_on, generatedDate),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Simple Summary Header (Without financial cards)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    "TOTAL AMOUNT",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "₹${formatCurrency(total)}",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    "TRANSACTIONS",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "${spends.size}",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        Spacer(modifier = Modifier.height(10.dp))

        // Table Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Date", modifier = Modifier.weight(1.2f), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
            Text("App/Person", modifier = Modifier.weight(1.5f), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
            Text("Details", modifier = Modifier.weight(2.5f), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
            Text("Amount", modifier = Modifier.weight(1.2f), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.End)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface, thickness = 1.dp)

        // Spends Rows
        spends.forEach { spend ->
            val (personName, detailsNotes) = parseLendBorrowNotes(spend.notes, spend.appName)
            val isLendBorrow = spend.purpose == "Lending" || spend.purpose == "Borrowing"
            val appOrPerson = if (isLendBorrow) personName.ifBlank { getLocalizedPresetName(spend.appName) } else getLocalizedPresetName(spend.appName)
            val detailText = if (isLendBorrow) detailsNotes.ifBlank { getLocalizedPresetName(spend.purpose) } else spend.notes.ifBlank { getLocalizedPresetName(spend.purpose) }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(sdf.format(spend.timestamp), modifier = Modifier.weight(1.2f), style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.onSurface)
                Text(appOrPerson, modifier = Modifier.weight(1.5f), style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                Text(detailText, modifier = Modifier.weight(2.5f), style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                Text("₹${formatCurrency(spend.amount)}", modifier = Modifier.weight(1.2f), style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.End)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text(
            "* End of Report *",
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}


