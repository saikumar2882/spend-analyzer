/**
 * The main overview screen displaying spending summaries, charts, and recent activity.
 */
package com.alpha.spendtracker.ui.screens

import com.alpha.spendtracker.util.greetingName
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.alpha.spendtracker.R
import com.alpha.spendtracker.data.RecurringBill
import com.alpha.spendtracker.data.Spend
import com.alpha.spendtracker.ui.components.AppAvatar
import com.alpha.spendtracker.ui.components.BudgetEditorDialog
import com.alpha.spendtracker.ui.components.DateRangePickerModal
import com.alpha.spendtracker.ui.components.EmptyStateCard
import com.alpha.spendtracker.ui.components.MonthlyBudgetCard
import com.alpha.spendtracker.ui.components.NotificationType
import com.alpha.spendtracker.ui.components.ProfileDialog
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.UserProfileChangeRequest
import com.alpha.spendtracker.ui.components.WrappedBanner
import com.alpha.spendtracker.ui.components.WrappedBannerInfo
import com.alpha.spendtracker.ui.components.QuickStatsRow
import com.alpha.spendtracker.ui.components.RecentSpendRow
import com.alpha.spendtracker.ui.components.SwipeableLogCard
import com.alpha.spendtracker.ui.components.morphingEdit
import com.alpha.spendtracker.ui.components.rememberSpendMorphListState
import com.alpha.spendtracker.ui.components.spendRowMorph
import com.alpha.spendtracker.ui.components.TimeFilterSelectorRow
import com.alpha.spendtracker.ui.components.TotalSpentHeroCard
import com.alpha.spendtracker.ui.components.UpcomingBillsCard
import com.alpha.spendtracker.ui.components.WhereItWentCard
import com.alpha.spendtracker.ui.components.formatCurrency
import com.alpha.spendtracker.ui.icons.AppIcons
import androidx.compose.ui.draw.scale
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Palette
import com.alpha.spendtracker.ui.theme.label
import com.alpha.spendtracker.ui.theme.next
import com.alpha.spendtracker.ui.theme.MotionDuration
import com.alpha.spendtracker.ui.theme.Radius
import com.alpha.spendtracker.ui.theme.Sizes
import com.alpha.spendtracker.ui.theme.Spacing
import com.alpha.spendtracker.ui.theme.ThemePreference
import com.alpha.spendtracker.ui.theme.WindowWidthSizeClass
import com.alpha.spendtracker.ui.theme.motionDuration
import com.alpha.spendtracker.ui.theme.rememberPressScale
import com.alpha.spendtracker.ui.theme.rememberReduceMotion
import com.alpha.spendtracker.ui.theme.rememberWindowWidthSizeClass
import com.alpha.spendtracker.ui.viewmodel.SpendingAnalytics
import com.alpha.spendtracker.ui.viewmodel.TimeFilter
import com.alpha.spendtracker.ui.viewmodel.TrendPoint

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    currentFilter: TimeFilter,
    analytics: SpendingAnalytics,
    recentSpends: List<Spend>,
    upcomingBills: List<RecurringBill> = emptyList(),
    themePreference: ThemePreference,
    onCycleTheme: () -> Unit,
    onFilterSelect: (TimeFilter) -> Unit,
    onCustomRangeSelect: (Long, Long) -> Unit,
    onShowNotification: (String, NotificationType) -> Unit,
    onShowAllClick: () -> Unit,
    onAppClick: (String) -> Unit,
    onLentClick: () -> Unit,
    onTransactionsClick: () -> Unit,
    onAiAssistantClick: () -> Unit,
    onNotesClick: () -> Unit,
    onSettingsClick: () -> Unit = {},
    onMarkBillPaid: (RecurringBill) -> Unit = {},
    onRecurringBillsClick: () -> Unit = {},
    onEditSpend: ((Spend) -> Unit)? = null,
    onDeleteSpend: ((Spend) -> Unit)? = null,
    // Non-null in the first days of a month while last month's Wrapped hasn't been looked at.
    wrappedBanner: WrappedBannerInfo? = null,
    currency: String = "",
    monthlyBudget: Double = 0.0,
    monthlySpent: Double = 0.0,
    onUpdateMonthlyBudget: (Double) -> Unit = {},
    onTogglePrivacyMode: () -> Unit = {},
    onCategoryClick: (String) -> Unit = {},
    onPurposeClick: (String) -> Unit = {},
    onTrendBarClick: (TrendPoint) -> Unit = {},
    onWrappedBannerClick: () -> Unit = {},
    onWrappedBannerDismiss: () -> Unit = {}
) {
    var showDatePicker by remember { mutableStateOf(false) }
    var showBudgetEditorDialog by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }

    val auth = remember { FirebaseAuth.getInstance() }
    var displayName by remember { mutableStateOf(auth.currentUser?.displayName.orEmpty()) }
    val email = auth.currentUser?.email.orEmpty()
    val photoUrl = auth.currentUser?.photoUrl?.toString()

    val effectiveDisplayName = remember(displayName, email) {
        greetingName(displayName, email) ?: "User"
    }

    if (showProfileDialog) {
        ProfileDialog(
            currentName = displayName,
            email = email,
            photoUrl = photoUrl,
            onDismiss = { showProfileDialog = false },
            onSave = { newName ->
                val currentUser = auth.currentUser
                if (currentUser == null) {
                    showProfileDialog = false
                    onShowNotification("Please sign in to update your profile", NotificationType.ERROR)
                    return@ProfileDialog
                }
                val request = UserProfileChangeRequest.Builder()
                    .setDisplayName(newName)
                    .build()
                currentUser.updateProfile(request)
                    .addOnCompleteListener { task ->
                        showProfileDialog = false
                        if (task.isSuccessful) {
                            displayName = newName
                            onShowNotification("Profile updated successfully", NotificationType.SUCCESS)
                        } else {
                            onShowNotification("Failed to update profile", NotificationType.ERROR)
                        }
                    }
            }
        )
    }

    // Comes back where it was after an edit that morphed from a recent row, so the row is there to shrink into.
    val lazyListState = rememberSpendMorphListState()
    val showCompactHeader by remember {
        derivedStateOf {
            lazyListState.firstVisibleItemIndex > 0 || lazyListState.firstVisibleItemScrollOffset > 100
        }
    }

    if (showDatePicker) {
        DateRangePickerModal(
            initialStart = null,
            initialEnd = null,
            onDismiss = { showDatePicker = false },
            onConfirm = { start, end ->
                onCustomRangeSelect(start, end)
                showDatePicker = false
            }
        )
    }

    val budgetUpdatedMsg = stringResource(R.string.budget_updated_success)
    val budgetRemovedMsg = stringResource(R.string.budget_removed_success)

    if (showBudgetEditorDialog) {
        BudgetEditorDialog(
            currentBudget = monthlyBudget,
            currency = currency.ifBlank { "₹" },
            onSave = { newBudget ->
                onUpdateMonthlyBudget(newBudget)
                showBudgetEditorDialog = false
                if (newBudget > 0.0) {
                    onShowNotification(budgetUpdatedMsg, NotificationType.SUCCESS)
                } else {
                    onShowNotification(budgetRemovedMsg, NotificationType.INFO)
                }
            },
            onDismiss = { showBudgetEditorDialog = false }
        )
    }

    val windowWidthClass = rememberWindowWidthSizeClass()
    val isCompact = windowWidthClass == WindowWidthSizeClass.COMPACT

    Box(modifier = Modifier.fillMaxSize()) {
        if (isCompact) {
            LazyColumn(
                state = lazyListState,
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(horizontal = Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
                contentPadding = PaddingValues(top = Spacing.md, bottom = 120.dp)
            ) {
                item(contentType = "header") {
                    DashboardHeader(
                        displayName = effectiveDisplayName,
                        photoUrl = photoUrl,
                        themePreference = themePreference,
                        onCycleTheme = onCycleTheme,
                        onProfileClick = { showProfileDialog = true },
                        onAiAssistantClick = onAiAssistantClick,
                        onNotesClick = onNotesClick
                    )
                }

                if (wrappedBanner != null) {
                    item(key = "wrapped-banner", contentType = "wrappedBanner") {
                        WrappedBanner(
                            info = wrappedBanner,
                            currency = currency,
                            onOpen = onWrappedBannerClick,
                            onDismiss = onWrappedBannerDismiss
                        )
                    }
                }

                item(contentType = "filterRow") {
                    TimeFilterSelectorRow(
                        selected = currentFilter,
                        onSelect = onFilterSelect,
                        onCustomClick = { showDatePicker = true }
                    )
                }

                item(contentType = "heroCard") {
                    val periodDeltaPct = if (currentFilter != TimeFilter.ALL && analytics.previousPeriodTotal > 0.0) {
                        ((analytics.totalAmount - analytics.previousPeriodTotal) / analytics.previousPeriodTotal) * 100.0
                    } else null
                    val heroScrollProgress by remember {
                        derivedStateOf {
                            if (lazyListState.firstVisibleItemIndex > 2) 1f
                            else (lazyListState.firstVisibleItemScrollOffset / 520f).coerceIn(0f, 1f)
                        }
                    }
                    Box(
                        modifier = Modifier.graphicsLayer {
                            translationY = heroScrollProgress * 18f
                            val scaleFactor = 1f - (heroScrollProgress * 0.03f)
                            scaleX = scaleFactor
                            scaleY = scaleFactor
                            alpha = 1f - (heroScrollProgress * 0.14f)
                        }
                    ) {
                        TotalSpentHeroCard(
                            filterType = currentFilter,
                            totalAmount = analytics.totalAmount,
                            transactionCount = analytics.transactionCount,
                            dateRange = analytics.dateRange,
                            periodDeltaPct = periodDeltaPct,
                            onTogglePrivacy = onTogglePrivacyMode,
                            onLentClick = onLentClick,
                            onTransactionsClick = onTransactionsClick
                        )
                    }
                }

                if (analytics.transactionCount > 0) {
                    item(contentType = "quickStats") { QuickStatsRow(analytics = analytics) }

                    item(contentType = "whereItWent") {
                        WhereItWentCard(
                            categoryBreakdown = analytics.categoryBreakdown,
                            purposeBreakdown = analytics.purposeBreakdown,
                            trendPoints = analytics.trendPoints,
                            onCategoryClick = onCategoryClick,
                            onPurposeClick = onPurposeClick,
                            onTrendBarClick = onTrendBarClick,
                            onViewAllClick = onShowAllClick
                        )
                    }
                } else {
                    item(contentType = "emptyState") { EmptyStateCard() }
                }

                if (upcomingBills.isNotEmpty()) {
                    item(key = "upcoming-bills-card", contentType = "upcomingBills") {
                        UpcomingBillsCard(
                            bills = upcomingBills,
                            onViewAllClick = onRecurringBillsClick
                        )
                    }
                }

                if (monthlyBudget > 0.0) {
                    item(key = "monthly-budget-card", contentType = "monthlyBudget") {
                        MonthlyBudgetCard(
                            monthlyBudget = monthlyBudget,
                            monthlySpent = monthlySpent,
                            currency = currency.ifBlank { "₹" },
                            onEditBudgetClick = { showBudgetEditorDialog = true }
                        )
                    }
                }

                if (recentSpends.isNotEmpty()) {
                    item(contentType = "sectionHeader") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SectionHeader(title = stringResource(R.string.recent_activity))
                            TextButton(onClick = onShowAllClick) {
                                Text(stringResource(R.string.see_all), style = MaterialTheme.typography.labelLarge)
                                Spacer(modifier = Modifier.width(Spacing.xs))
                                Icon(
                                    AppIcons.History,
                                    contentDescription = null,
                                    modifier = Modifier.size(Sizes.iconInline)
                                )
                            }
                        }
                    }

                    items(recentSpends, key = { it.uuid }, contentType = { "spendRow" }) { spend ->
                        if (onEditSpend != null && onDeleteSpend != null) {
                            // Swipe-to-edit grows this row into the edit screen (SharedSpendTransition).
                            SwipeableLogCard(
                                onEdit = morphingEdit(spend.uuid) { onEditSpend(spend) },
                                onDelete = { onDeleteSpend(spend) },
                                modifier = Modifier.animateItem().spendRowMorph(spend.uuid)
                            ) {
                                RecentSpendRow(
                                    spend = spend,
                                    onClick = { onAppClick(spend.appName) }
                                )
                            }
                        } else {
                            RecentSpendRow(
                                spend = spend,
                                onClick = { onAppClick(spend.appName) }
                            )
                        }
                    }
                }
            }
        } else {
            // Dual-Pane Responsive Layout for Foldables, Tablets, Desktops
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(horizontal = Spacing.lg),
                horizontalArrangement = Arrangement.spacedBy(Spacing.lg)
            ) {
                // Left Pane: Overview & Charts
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    contentPadding = PaddingValues(top = Spacing.md, bottom = 120.dp)
                ) {
                    item(contentType = "header") {
                        DashboardHeader(
                            displayName = effectiveDisplayName,
                            photoUrl = photoUrl,
                            themePreference = themePreference,
                            onCycleTheme = onCycleTheme,
                            onProfileClick = { showProfileDialog = true },
                            onAiAssistantClick = onAiAssistantClick,
                            onNotesClick = onNotesClick
                        )
                    }

                    item(contentType = "filterRow") {
                        TimeFilterSelectorRow(
                            selected = currentFilter,
                            onSelect = onFilterSelect,
                            onCustomClick = { showDatePicker = true }
                        )
                    }

                    item(contentType = "heroCard") {
                        val periodDeltaPct = if (currentFilter != TimeFilter.ALL && analytics.previousPeriodTotal > 0.0) {
                            ((analytics.totalAmount - analytics.previousPeriodTotal) / analytics.previousPeriodTotal) * 100.0
                        } else null
                        TotalSpentHeroCard(
                            filterType = currentFilter,
                            totalAmount = analytics.totalAmount,
                            transactionCount = analytics.transactionCount,
                            dateRange = analytics.dateRange,
                            periodDeltaPct = periodDeltaPct,
                            onTogglePrivacy = onTogglePrivacyMode,
                            onLentClick = onLentClick,
                            onTransactionsClick = onTransactionsClick
                        )
                    }

                    if (analytics.transactionCount > 0) {
                        item(contentType = "quickStats") { QuickStatsRow(analytics = analytics) }

                        item(contentType = "whereItWent") {
                            WhereItWentCard(
                                categoryBreakdown = analytics.categoryBreakdown,
                                purposeBreakdown = analytics.purposeBreakdown,
                                trendPoints = analytics.trendPoints,
                                onCategoryClick = onCategoryClick,
                                onPurposeClick = onPurposeClick,
                                onTrendBarClick = onTrendBarClick,
                                onViewAllClick = onShowAllClick
                            )
                        }
                    } else {
                        item(contentType = "emptyState") { EmptyStateCard() }
                    }

                    if (monthlyBudget > 0.0) {
                        item(key = "monthly-budget-card-dual", contentType = "monthlyBudget") {
                            MonthlyBudgetCard(
                                monthlyBudget = monthlyBudget,
                                monthlySpent = monthlySpent,
                                currency = currency.ifBlank { "₹" },
                                onEditBudgetClick = { showBudgetEditorDialog = true }
                            )
                        }
                    }
                }

                // Right Pane: Activity & Secondary Modules
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    contentPadding = PaddingValues(top = Spacing.md, bottom = 120.dp)
                ) {
                    if (wrappedBanner != null) {
                        item(key = "wrapped-banner-dual", contentType = "wrappedBanner") {
                            WrappedBanner(
                                info = wrappedBanner,
                                currency = currency,
                                onOpen = onWrappedBannerClick,
                                onDismiss = onWrappedBannerDismiss
                            )
                        }
                    }

                    if (upcomingBills.isNotEmpty()) {
                        item(key = "upcoming-bills-card-dual", contentType = "upcomingBills") {
                            UpcomingBillsCard(
                                bills = upcomingBills,
                                onViewAllClick = onRecurringBillsClick
                            )
                        }
                    }

                    item(contentType = "sectionHeader") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SectionHeader(title = stringResource(R.string.recent_activity))
                            TextButton(onClick = onShowAllClick) {
                                Text(stringResource(R.string.see_all), style = MaterialTheme.typography.labelLarge)
                                Spacer(modifier = Modifier.width(Spacing.xs))
                                Icon(
                                    AppIcons.History,
                                    contentDescription = null,
                                    modifier = Modifier.size(Sizes.iconInline)
                                )
                            }
                        }
                    }

                    if (recentSpends.isNotEmpty()) {
                        items(recentSpends, key = { "dual-${it.uuid}" }, contentType = { "spendRow" }) { spend ->
                            if (onEditSpend != null && onDeleteSpend != null) {
                                SwipeableLogCard(
                                    onEdit = morphingEdit(spend.uuid) { onEditSpend(spend) },
                                    onDelete = { onDeleteSpend(spend) },
                                    modifier = Modifier.animateItem().spendRowMorph(spend.uuid)
                                ) {
                                    RecentSpendRow(
                                        spend = spend,
                                        onClick = { onAppClick(spend.appName) }
                                    )
                                }
                            } else {
                                RecentSpendRow(
                                    spend = spend,
                                    onClick = { onAppClick(spend.appName) }
                                )
                            }
                        }
                    } else {
                        item(contentType = "emptyState") {
                            EmptyStateCard()
                        }
                    }
                }
            }
        }

        val reduceMotion = rememberReduceMotion()
        val headerDur = motionDuration(MotionDuration.SHORT, reduceMotion)
        AnimatedVisibility(
            visible = showCompactHeader,
            enter = fadeIn(tween(headerDur)) + slideInVertically(tween(headerDur)) { -it / 2 },
            exit = fadeOut(tween(headerDur)) + slideOutVertically(tween(headerDur)) { -it / 2 },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.clickable(onClick = { showProfileDialog = true }),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clickable(onClick = { showProfileDialog = true }),
                            contentAlignment = Alignment.Center
                        ) {
                            AppAvatar(
                                name = effectiveDisplayName,
                                color = MaterialTheme.colorScheme.primary,
                                size = 32.dp,
                                photoUrl = photoUrl
                            )
                        }
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        HeaderActionButton(
                            icon = AppIcons.Ai,
                            onClick = onAiAssistantClick,
                            contentDescription = "AI Assistant",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            background = MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                        HeaderActionButton(
                            icon = AppIcons.Notes,
                            onClick = onNotesClick,
                            contentDescription = "Notes",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            background = MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                    }
                }
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface
    )
}

@Composable
private fun DashboardHeader(
    displayName: String,
    photoUrl: String?,
    themePreference: ThemePreference,
    onCycleTheme: () -> Unit,
    onProfileClick: () -> Unit,
    onAiAssistantClick: () -> Unit,
    onNotesClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.sm),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.clickable(onClick = onProfileClick),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Box(
                modifier = Modifier
                    .size(Sizes.minTouchTarget)
                    .clickable(onClick = onProfileClick),
                contentAlignment = Alignment.Center
            ) {
                AppAvatar(
                    name = displayName,
                    color = MaterialTheme.colorScheme.primary,
                    size = 38.dp,
                    photoUrl = photoUrl
                )
            }
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            HeaderActionButton(
                icon = AppIcons.Ai,
                onClick = onAiAssistantClick,
                contentDescription = "AI Assistant",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                background = MaterialTheme.colorScheme.surfaceContainerHigh
            )
            HeaderActionButton(
                icon = AppIcons.Notes,
                onClick = onNotesClick,
                contentDescription = "Notes",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                background = MaterialTheme.colorScheme.surfaceContainerHigh
            )
            HeaderActionButton(
                icon = when (themePreference) {
                    ThemePreference.SYSTEM -> AppIcons.ThemeAuto
                    ThemePreference.LIGHT -> AppIcons.ThemeLight
                    ThemePreference.DARK -> AppIcons.ThemeDark
                    ThemePreference.OLED -> AppIcons.ThemeDark
                    ThemePreference.WALLPAPER -> Icons.Outlined.Palette
                },
                onClick = onCycleTheme,
                contentDescription = stringResource(
                    R.string.theme_cycle_description,
                    themePreference.label(),
                    themePreference.next().label()
                ),
                tint = MaterialTheme.colorScheme.onSurface,
                background = MaterialTheme.colorScheme.surfaceContainerHigh
            )
        }
    }
}

/**
 * A hand-rolled `Surface(onClick)` gets none of Material's touch-target reservation, so the size
 * here *is* the tap area — it has to carry the full minimum itself.
 */
@Composable
private fun HeaderActionButton(
    icon: ImageVector,
    onClick: () -> Unit,
    contentDescription: String,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    background: Color = MaterialTheme.colorScheme.surfaceContainerHigh
) {
    val interactionSource = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interactionSource)
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(Radius.md),
        color = background,
        modifier = Modifier
            .size(Sizes.minTouchTarget)
            .scale(scale)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(Sizes.iconAction)
            )
        }
    }
}
