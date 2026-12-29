/**
 * Clean "Log a Transaction" form layout for logging new spending or editing existing transactions.
 * Designed with refined form controls, soft tonal fills, tabular numeric typography, and clear focus.
 */
package com.alpha.spendtracker.ui.screens

import android.app.DatePickerDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import com.alpha.spendtracker.ui.theme.MotionDuration
import com.alpha.spendtracker.ui.theme.motionDuration
import com.alpha.spendtracker.ui.theme.rememberReduceMotion
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import kotlinx.coroutines.flow.first
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Tune
import com.alpha.spendtracker.ui.components.IndianAmountGrouping
import com.alpha.spendtracker.ui.components.CustomizeAppPresetsSheet
import com.alpha.spendtracker.ui.components.CustomizeCategoryPresetsSheet
import com.alpha.spendtracker.ui.components.getOrderedAppPresets
import com.alpha.spendtracker.ui.components.getOrderedCategoryGridItems
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material.icons.rounded.Payments
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import com.alpha.spendtracker.data.AiParser
import androidx.compose.ui.res.stringResource
import com.alpha.spendtracker.R
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alpha.spendtracker.data.CustomPresets
import com.alpha.spendtracker.data.Spend
import com.alpha.spendtracker.ui.components.APP_PRESETS
import com.alpha.spendtracker.ui.components.AppIconImage
import com.alpha.spendtracker.ui.components.AppPreset
import com.alpha.spendtracker.ui.components.CANONICAL_PURPOSES
import com.alpha.spendtracker.ui.components.CalculatorNumpad
import com.alpha.spendtracker.ui.components.CategorySelectionGrid
import com.alpha.spendtracker.ui.components.NotificationType
import com.alpha.spendtracker.ui.components.PresetGridCard
import com.alpha.spendtracker.ui.components.evaluateAmountExpression
import com.alpha.spendtracker.ui.components.formatExpressionResult
import com.alpha.spendtracker.ui.components.getLocalizedPresetName
import com.alpha.spendtracker.ui.components.buildLendBorrowNotes
import com.alpha.spendtracker.ui.components.parseLendBorrowNotes
import com.alpha.spendtracker.ui.components.withStoredCategory
import com.alpha.spendtracker.ui.theme.MyApplicationTheme
import com.alpha.spendtracker.ui.theme.asMoney
import com.alpha.spendtracker.ui.theme.rememberPressScale
import com.alpha.spendtracker.util.findActivity
import com.alpha.spendtracker.util.formatShortDate
import com.alpha.spendtracker.util.isSameDay
import com.alpha.spendtracker.util.yesterdayMillis
import kotlinx.coroutines.launch
import java.util.Calendar

// LazyColumn item keys of the form, used to scroll an off-screen text field into composition before focusing it.
private const val ITEM_AMOUNT = "amount"
private const val ITEM_APPS = "apps"
private const val ITEM_CUSTOM_APP = "customApp"
private const val ITEM_DATE = "date"
private const val ITEM_CATEGORY = "category"
private const val ITEM_PERSON = "person"
private const val ITEM_NOTES = "notes"
private const val ITEM_SAVE = "save"

data class NewSpend(
    val preset: AppPreset,
    val amount: Double,
    val purpose: String,
    val notes: String,
    val customAppName: String,
    val timestamp: Long
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSpendScreen(
    editingSpend: Spend? = null,
    prefilledSpend: NewSpend? = null,
    userAppOrder: List<String> = emptyList(),
    userCategoryOrder: List<String> = emptyList(),
    onSaveAppOrder: (List<String>) -> Unit = {},
    onSaveCategoryOrder: (List<String>) -> Unit = {},
    onResetAppOrder: () -> Unit = {},
    onResetCategoryOrder: () -> Unit = {},
    customPresets: CustomPresets = CustomPresets.EMPTY,
    onAddCustomApp: (String) -> Unit = {},
    onAddCustomCategory: (String) -> Unit = {},
    onRemoveCustomApp: (String) -> Unit = {},
    onRemoveCustomCategory: (String) -> Unit = {},
    onDismiss: () -> Unit,
    onShowNotification: (String, NotificationType) -> Unit,
    onSave: (NewSpend) -> Unit
) {
    val orderedAppPresets = remember(userAppOrder, customPresets) { getOrderedAppPresets(userAppOrder, customPresets) }
    val orderedCategoryItems = remember(userCategoryOrder, customPresets) { getOrderedCategoryGridItems(userCategoryOrder, customPresets) }
    // An old log can carry a purpose the grid no longer offers (a legacy twin, a removed custom category);
    // the picker gets a tile for it so it shows selected, while the customize sheet keeps the plain list.
    val storedPurpose = editingSpend?.purpose ?: prefilledSpend?.purpose
    val pickerItems = remember(orderedCategoryItems, storedPurpose) { withStoredCategory(orderedCategoryItems, storedPurpose) }

    var showCustomizeAppsSheet by remember { mutableStateOf(false) }
    var showCustomizeCategoriesSheet by remember { mutableStateOf(false) }

    var amountInput by rememberSaveable { 
        mutableStateOf(
            editingSpend?.amount?.let { if (it > 0) formatPlainAmount(it) else "" } 
                ?: (if (prefilledSpend != null && prefilledSpend.amount > 0) formatPlainAmount(prefilledSpend.amount) else "")
        ) 
    }
    var selectedPreset by remember(orderedAppPresets) { 
        mutableStateOf(
            when {
                editingSpend != null -> orderedAppPresets.find { it.displayName == editingSpend.appName } ?: orderedAppPresets.find { it.id == "other" } ?: orderedAppPresets.last()
                prefilledSpend != null -> prefilledSpend.preset
                else -> orderedAppPresets.firstOrNull() ?: APP_PRESETS.first()
            }
        ) 
    }
    var purposeInput by rememberSaveable { 
        mutableStateOf(
            editingSpend?.purpose ?: prefilledSpend?.purpose ?: CANONICAL_PURPOSES.first()
        ) 
    }

    val initialLendBorrowParsed = remember(editingSpend) {
        if (editingSpend != null && (editingSpend.purpose == "Lending" || editingSpend.purpose == "Borrowing")) {
            parseLendBorrowNotes(editingSpend.notes, editingSpend.appName)
        } else null
    }

    var personNameInput by rememberSaveable { 
        mutableStateOf(initialLendBorrowParsed?.first ?: "") 
    }
    var notesInput by rememberSaveable { 
        mutableStateOf(initialLendBorrowParsed?.second ?: editingSpend?.notes ?: prefilledSpend?.notes ?: "") 
    }
    var customAppNameInput by rememberSaveable { 
        mutableStateOf(
            if (selectedPreset.id == "other") {
                editingSpend?.appName ?: prefilledSpend?.customAppName ?: ""
            } else ""
        ) 
    }
    var transactionTimestamp by rememberSaveable { 
        mutableLongStateOf(
            editingSpend?.timestamp ?: prefilledSpend?.timestamp ?: System.currentTimeMillis()
        ) 
    }

    // "Add new" works like "Other Platform": pick it, type a name, and the name is saved to the list.
    var addingCategory by rememberSaveable { mutableStateOf(false) }
    var newCategoryInput by rememberSaveable { mutableStateOf("") }
    val typedCategory = CustomPresets.cleanName(newCategoryInput)
    // A typed name that already exists ("food", "Lending") means that category, so the person field follows suit.
    val effectivePurpose = if (addingCategory && typedCategory.isNotBlank()) {
        customPresets.resolveCategory(typedCategory) ?: typedCategory
    } else purposeInput

    val isLendBorrow = effectivePurpose.equals("Lending", ignoreCase = true) || effectivePurpose.equals("Borrowing", ignoreCase = true)

    LaunchedEffect(prefilledSpend) {
        if (prefilledSpend != null && editingSpend == null) {
            amountInput = if (prefilledSpend.amount > 0) formatPlainAmount(prefilledSpend.amount) else ""
            selectedPreset = prefilledSpend.preset
            purposeInput = prefilledSpend.purpose
            notesInput = prefilledSpend.notes
            customAppNameInput = prefilledSpend.customAppName
            transactionTimestamp = prefilledSpend.timestamp
        }
    }

    var amountError by remember { mutableStateOf<String?>(null) }
    var customAppError by remember { mutableStateOf<String?>(null) }
    var categoryError by remember { mutableStateOf<String?>(null) }
    val categoryRequiredMessage = stringResource(R.string.category_name_required)

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    // Keyboard flow: each text field's IME key moves to the next *visible* text field (never to a chip or
    // button), and the last one (Notes, always shown) saves exactly as the Save button does.
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    val amountFocus = remember { FocusRequester() }
    val customAppFocus = remember { FocusRequester() }
    val newCategoryFocus = remember { FocusRequester() }
    val personFocus = remember { FocusRequester() }
    val notesFocus = remember { FocusRequester() }
    val showCustomAppField = selectedPreset.id == "other"
    // The LazyColumn's items in display order. Must match the `item(key = …)` calls below: an off-screen
    // row is not composed, so its FocusRequester is unattached until we scroll to its index.
    val itemKeys = buildList {
        add(ITEM_AMOUNT)
        add(ITEM_APPS)
        if (showCustomAppField) add(ITEM_CUSTOM_APP)
        add(ITEM_DATE)
        add(ITEM_CATEGORY)
        if (isLendBorrow) add(ITEM_PERSON)
        add(ITEM_NOTES)
        add(ITEM_SAVE)
    }
    // Visible text fields in order, with the row each lives in (the new-category field sits in the category row).
    val textFields = buildList {
        add(ITEM_AMOUNT to amountFocus)
        if (showCustomAppField) add(ITEM_CUSTOM_APP to customAppFocus)
        if (addingCategory) add(ITEM_CATEGORY to newCategoryFocus)
        if (isLendBorrow) add(ITEM_PERSON to personFocus)
        add(ITEM_NOTES to notesFocus)
    }
    fun focusNextAfter(current: FocusRequester) {
        val position = textFields.indexOfFirst { it.second == current }
        val (key, next) = textFields.getOrNull(position + 1) ?: return
        coroutineScope.launch {
            if (listState.layoutInfo.visibleItemsInfo.none { it.key == key }) {
                listState.animateScrollToItem(itemKeys.indexOf(key))
                snapshotFlow { listState.layoutInfo.visibleItemsInfo.any { it.key == key } }.first { it }
            }
            next.requestFocus()
        }
    }

    // One path for the Save button and the keyboard's Done key. Returns false when validation stopped it.
    val submit: () -> Boolean = submit@{
        val parsedAmount = amountInput.toDoubleOrNull()
        val amtIssue = when {
            parsedAmount == null -> "Enter an amount to continue"
            parsedAmount <= 0.0 -> "Amount must be greater than ₹0"
            else -> null
        }

        amountError = amtIssue
        customAppError = null
        categoryError = null

        if (amtIssue != null) {
            coroutineScope.launch { snackbarHostState.showSnackbar(amtIssue) }
            return@submit false
        }
        if (addingCategory && typedCategory.isBlank()) {
            categoryError = categoryRequiredMessage
            coroutineScope.launch { snackbarHostState.showSnackbar(categoryRequiredMessage) }
            return@submit false
        }

        val finalNotes = if (isLendBorrow) buildLendBorrowNotes(personNameInput, notesInput) else notesInput

        // A name typed under "Other Platform" that is already in the list means that app.
        val typedApp = CustomPresets.cleanName(customAppNameInput)
        val knownApp = if (selectedPreset.id == "other" && typedApp.isNotBlank()) customPresets.resolveApp(typedApp) else null
        val finalPreset = knownApp ?: selectedPreset
        if (finalPreset.id == "other" && typedApp.isNotBlank()) onAddCustomApp(typedApp)
        if (addingCategory && customPresets.resolveCategory(typedCategory) == null) onAddCustomCategory(typedCategory)

        onSave(
            NewSpend(
                preset = finalPreset,
                amount = parsedAmount!!,
                purpose = effectivePurpose.ifBlank { "Miscellaneous" },
                notes = finalNotes,
                customAppName = if (finalPreset.id == "other") typedApp.ifBlank { "Other" } else "",
                timestamp = transactionTimestamp
            )
        )
        true
    }

    // Opening an existing log keeps its stored purpose: the app-based suggestions below are for when
    // the user changes the app, not for the first composition (which would turn a Swiggy log saved
    // as "Groceries" into "Food & Dining" just by opening it).
    val openedPresetId = remember { selectedPreset.id }
    LaunchedEffect(selectedPreset) {
        val reopened = editingSpend != null && selectedPreset.id == openedPresetId && purposeInput == editingSpend.purpose
        if (!reopened) purposeInput = suggestedPurposeFor(selectedPreset, purposeInput)
        if (selectedPreset.id != "other") customAppError = null
    }

    LaunchedEffect(customAppNameInput) {
        val reopened = editingSpend != null && customAppNameInput == editingSpend.appName
        if (!reopened && selectedPreset.id == "other" && customAppNameInput.isNotBlank()) {
            AiParser.inferPurpose(customAppNameInput)?.let { inferred ->
                purposeInput = inferred
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { 
                    Text(
                        if (editingSpend != null) stringResource(R.string.edit_transaction) else stringResource(R.string.log_transaction),
                        fontWeight = FontWeight.Bold
                    ) 
                },
                navigationIcon = {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Cancel")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                // MainActivity is edge-to-edge with no adjustResize, so without this the keyboard covers the
                // lower fields and the IME "Next" chain would move focus to a field the user cannot see.
                .consumeWindowInsets(innerPadding)
                .imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)
            ) {
            item(key = ITEM_AMOUNT, contentType = "amountCard") {
                AmountInputCard(
                    focusRequester = amountFocus,
                    onNext = { focusNextAfter(amountFocus) },
                    amount = amountInput,
                    onAmountChange = {
                        amountInput = it
                        amountError = null
                    },
                    onClear = {
                        amountInput = ""
                        amountError = null
                    },
                    isError = amountError != null,
                    errorMessage = amountError
                )
            }

            item(key = ITEM_APPS, contentType = "appPicker") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionTitle(
                        text = stringResource(R.string.select_payment_app),
                        onActionClick = { showCustomizeAppsSheet = true }
                    )
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val gap = 12.dp
                        val cardWidth = (maxWidth - gap * 3) / 4
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            items(orderedAppPresets, key = { it.id }, contentType = { "appPreset" }) { preset ->
                                Box(modifier = Modifier.width(cardWidth)) {
                                    PresetGridCard(
                                        preset = preset,
                                        isSelected = selectedPreset.id == preset.id,
                                        onClick = { selectedPreset = preset }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (showCustomAppField) {
                item(key = ITEM_CUSTOM_APP, contentType = "customAppField") {
                    OutlinedTextField(
                        value = customAppNameInput,
                        onValueChange = {
                            customAppNameInput = it.take(CustomPresets.MAX_NAME_LENGTH)
                            customAppError = null
                        },
                        label = { Text(stringResource(R.string.enter_app_name)) },
                        placeholder = { Text("E.g. Cred, Jupiter, Cash, Bank Transfer...") },
                        leadingIcon = if (customAppNameInput.isNotBlank()) {
                            {
                                AppIconImage(
                                    appName = customAppNameInput,
                                    fallbackColor = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        } else null,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { focusNextAfter(customAppFocus) }),
                        isError = customAppError != null,
                        supportingText = when {
                            customAppError != null -> ({ Text(customAppError.orEmpty()) })
                            customAppNameInput.isNotBlank() && customPresets.resolveApp(customAppNameInput) == null ->
                                ({ Text(stringResource(R.string.saved_for_next_time)) })
                            else -> null
                        },
                        modifier = Modifier.fillMaxWidth().focusRequester(customAppFocus),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                    )
                }
            }

            item(key = ITEM_DATE, contentType = "dateRow") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle(stringResource(R.string.date_and_time))
                    DateSelectorRow(
                        timestamp = transactionTimestamp,
                        onTimestampChange = { transactionTimestamp = it },
                        onShowNotification = onShowNotification
                    )
                }
            }

            item(key = ITEM_CATEGORY, contentType = "categoryPicker") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle(
                        text = stringResource(R.string.category),
                        onActionClick = { showCustomizeCategoriesSheet = true }
                    )
                    CategorySelectionGrid(
                        selectedCategory = purposeInput,
                        onCategorySelected = {
                            purposeInput = it
                            addingCategory = false
                            categoryError = null
                            try {
                                amountFocus.requestFocus()
                            } catch (_: Throwable) {}
                        },
                        items = pickerItems,
                        onAddNew = { addingCategory = true },
                        addNewSelected = addingCategory
                    )
                    val reduceMotion = rememberReduceMotion()
                    AnimatedVisibility(
                        visible = addingCategory,
                        enter = expandVertically(tween(motionDuration(MotionDuration.SHORT, reduceMotion))) +
                            fadeIn(tween(motionDuration(MotionDuration.SHORT, reduceMotion))),
                        exit = shrinkVertically(tween(motionDuration(MotionDuration.SHORT, reduceMotion))) +
                            fadeOut(tween(motionDuration(MotionDuration.SHORT, reduceMotion)))
                    ) {
                        OutlinedTextField(
                            value = newCategoryInput,
                            onValueChange = {
                                newCategoryInput = it.take(CustomPresets.MAX_NAME_LENGTH)
                                categoryError = null
                            },
                            label = { Text(stringResource(R.string.enter_category_name)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            keyboardActions = KeyboardActions(onNext = { focusNextAfter(newCategoryFocus) }),
                            isError = categoryError != null,
                            supportingText = when {
                                categoryError != null -> ({ Text(categoryError.orEmpty()) })
                                typedCategory.isNotBlank() && customPresets.resolveCategory(typedCategory) == null ->
                                    ({ Text(stringResource(R.string.saved_for_next_time)) })
                                else -> null
                            },
                            modifier = Modifier.fillMaxWidth().focusRequester(newCategoryFocus),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )
                        )
                    }
                }
            }

            if (isLendBorrow) {
                item(key = ITEM_PERSON, contentType = "personField") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionTitle("Name of Person")
                        OutlinedTextField(
                            value = personNameInput,
                            onValueChange = { personNameInput = it },
                            placeholder = { Text("E.g. Alex, Ram, Rahul...") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            keyboardActions = KeyboardActions(onNext = { focusNextAfter(personFocus) }),
                            modifier = Modifier.fillMaxWidth().focusRequester(personFocus),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )
                        )
                    }
                }
            }

            item(key = ITEM_NOTES, contentType = "notesField") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle(stringResource(R.string.note_detail_optional))
                    OutlinedTextField(
                        value = notesInput,
                        onValueChange = { notesInput = it },
                        placeholder = { Text("E.g. Groceries, Lunch, Movie tickets...") },
                        singleLine = true,
                        // Notes is always the last field: Done saves. Clearing focus first drops the keyboard,
                        // so on a validation error the inline message and snackbar are not hidden behind it.
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                            focusManager.clearFocus()
                            submit()
                        }),
                        modifier = Modifier.fillMaxWidth().focusRequester(notesFocus),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                    )
                }
            }

            if (isLendBorrow && editingSpend != null) {
                item(key = "partialSettle", contentType = "partialSettleButton") {
                    OutlinedButton(
                        onClick = {
                            val paid = amountInput.toDoubleOrNull() ?: 0.0
                            val currentAmt = editingSpend.amount
                            if (paid > 0.0 && paid < currentAmt) {
                                val remain = currentAmt - paid
                                val currentDate = SimpleDateFormat("dd MMM", Locale.getDefault()).format(Date())
                                val noteEntry = "[Paid ₹${formatPlainAmount(paid)} on $currentDate]"
                                notesInput = if (notesInput.isBlank()) noteEntry else "$notesInput\n$noteEntry"
                                amountInput = formatPlainAmount(remain)
                                submit()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Payments, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Deduct Paid Amount & Save", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                    }
                }
            }

            item(key = ITEM_SAVE, contentType = "saveButton") {
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = { submit() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    elevation = ButtonDefaults.buttonElevation(
                        defaultElevation = 2.dp,
                        pressedElevation = 1.dp
                    )
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.save),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
    }

    if (showCustomizeAppsSheet) {
        CustomizeAppPresetsSheet(
            currentOrderedPresets = orderedAppPresets,
            onSaveOrder = onSaveAppOrder,
            onResetDefault = onResetAppOrder,
            onDismiss = { showCustomizeAppsSheet = false },
            onRemoveApp = { onRemoveCustomApp(it.displayName) }
        )
    }

    if (showCustomizeCategoriesSheet) {
        CustomizeCategoryPresetsSheet(
            currentOrderedItems = orderedCategoryItems,
            onSaveOrder = onSaveCategoryOrder,
            onResetDefault = onResetCategoryOrder,
            onDismiss = { showCustomizeCategoriesSheet = false },
            customCategoryNames = customPresets.categories,
            onRemoveCategory = onRemoveCustomCategory
        )
    }
}

@Composable
private fun SectionTitle(
    text: String,
    onActionClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp
            ),
            color = MaterialTheme.colorScheme.onSurface
        )
        if (onActionClick != null) {
            IconButton(
                onClick = onActionClick,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = "Customize",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun AmountInputCard(
    focusRequester: FocusRequester,
    onNext: () -> Unit,
    amount: String,
    onAmountChange: (String) -> Unit,
    onClear: () -> Unit,
    isError: Boolean,
    errorMessage: String?
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
        // The only state that earns an outline here is the error state.
        border = if (isError) BorderStroke(1.dp, MaterialTheme.colorScheme.error) else null,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 16.dp),
            horizontalAlignment = Alignment.Start
        ) {
            var showCalculator by remember { mutableStateOf(false) }
            var calcExpression by remember(showCalculator) { mutableStateOf(amount) }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Amount",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(50, 100, 500, 1000).forEach { mod ->
                        Surface(
                            onClick = {
                                val curr = amount.toDoubleOrNull() ?: 0.0
                                val next = curr + mod
                                val nextStr = if (next % 1.0 == 0.0) next.toLong().toString() else next.toString()
                                onAmountChange(nextStr)
                            },
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "+$mod",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "₹",
                    style = MaterialTheme.typography.headlineMedium.asMoney(),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(end = 6.dp)
                )
                TextField(
                    value = amount,
                    onValueChange = { input ->
                        if (input.all { it.isDigit() || it == '.' }) onAmountChange(input)
                    },
                    placeholder = {
                        Text(
                            "0",
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                            style = MaterialTheme.typography.displaySmall.asMoney()
                        )
                    },
                    textStyle = MaterialTheme.typography.displaySmall.asMoney().copy(
                        textAlign = TextAlign.Start,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    // 150000 reads as 1,50,000 while typing; the value itself stays raw digits.
                    visualTransformation = IndianAmountGrouping,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { onNext() }),
                    singleLine = true,
                    isError = isError,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        disabledContainerColor = Color.Transparent,
                        errorContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        errorIndicatorColor = Color.Transparent
                    ),
                    modifier = Modifier.weight(1f).focusRequester(focusRequester)
                )
                val reduceMotion = rememberReduceMotion()

                IconButton(
                    onClick = { showCalculator = !showCalculator },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Calculate,
                        contentDescription = stringResource(R.string.calculator_toggle_cd),
                        tint = if (showCalculator) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }

                AnimatedVisibility(
                    visible = amount.isNotBlank(),
                    enter = fadeIn(tween(motionDuration(MotionDuration.SHORT, reduceMotion))) +
                        scaleIn(initialScale = 0.7f, animationSpec = tween(motionDuration(MotionDuration.SHORT, reduceMotion))),
                    exit = fadeOut(tween(motionDuration(MotionDuration.SHORT, reduceMotion))) +
                        scaleOut(targetScale = 0.7f, animationSpec = tween(motionDuration(MotionDuration.SHORT, reduceMotion)))
                ) {
                    IconButton(
                        onClick = {
                            calcExpression = ""
                            onClear()
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Clear,
                            contentDescription = "Clear amount",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            val reduceMotionErr = rememberReduceMotion()
            AnimatedVisibility(
                visible = errorMessage != null,
                enter = expandVertically(tween(motionDuration(MotionDuration.SHORT, reduceMotionErr))) +
                    fadeIn(tween(motionDuration(MotionDuration.SHORT, reduceMotionErr))),
                exit = shrinkVertically(tween(motionDuration(MotionDuration.SHORT, reduceMotionErr))) +
                    fadeOut(tween(motionDuration(MotionDuration.SHORT, reduceMotionErr)))
            ) {
                Column {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = errorMessage.orEmpty(),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            CalculatorNumpad(
                visible = showCalculator,
                expression = calcExpression,
                onExpressionChange = { expr ->
                    calcExpression = expr
                    val evaluated = evaluateAmountExpression(expr)
                    if (evaluated != null && evaluated >= 0.0) {
                        onAmountChange(formatExpressionResult(evaluated))
                    } else if (expr.isEmpty()) {
                        onAmountChange("")
                    }
                }
            )
        }
    }
}

@Composable
private fun DateSelectorRow(
    timestamp: Long,
    onTimestampChange: (Long) -> Unit,
    onShowNotification: (String, NotificationType) -> Unit
) {
    val context = LocalContext.current
    val now = System.currentTimeMillis()
    val isTodaySelected = isSameDay(timestamp, now)
    val isYesterdaySelected = isSameDay(timestamp, yesterdayMillis())
    val isCustomSelected = !isTodaySelected && !isYesterdaySelected

    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        DateChip(
            label = stringResource(R.string.today),
            isSelected = isTodaySelected,
            weight = 1.0f,
            onClick = { onTimestampChange(System.currentTimeMillis()) }
        )
        DateChip(
            label = stringResource(R.string.yesterday),
            isSelected = isYesterdaySelected,
            weight = 1.0f,
            onClick = { onTimestampChange(yesterdayMillis()) }
        )
        DateChip(
            label = if (isCustomSelected) formatShortDate(timestamp) else stringResource(R.string.custom),
            isSelected = isCustomSelected,
            weight = 1.3f,
            icon = Icons.Rounded.Event,
            onClick = {
                val activity = context.findActivity() ?: run {
                    onShowNotification("Could not open the date picker", NotificationType.ERROR)
                    return@DateChip
                }
                val calendar = Calendar.getInstance().apply { timeInMillis = timestamp }
                DatePickerDialog(
                    activity,
                    { _, year, month, dayOfMonth ->
                        val updated = Calendar.getInstance().apply {
                            set(Calendar.YEAR, year)
                            set(Calendar.MONTH, month)
                            set(Calendar.DAY_OF_MONTH, dayOfMonth)
                        }
                        onTimestampChange(updated.timeInMillis)
                    },
                    calendar.get(Calendar.YEAR),
                    calendar.get(Calendar.MONTH),
                    calendar.get(Calendar.DAY_OF_MONTH)
                ).show()
            }
        )
    }
}

@Composable
private fun RowScope.DateChip(
    label: String,
    isSelected: Boolean,
    weight: Float,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    val reduceMotion = rememberReduceMotion()
    val interactionSource = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interactionSource)
    val bgColor by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainer,
        animationSpec = tween(motionDuration(MotionDuration.SHORT, reduceMotion)),
        label = "date_chip_bg"
    )
    val fgColor by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurface,
        animationSpec = tween(motionDuration(MotionDuration.SHORT, reduceMotion)),
        label = "date_chip_fg"
    )
    val iconColor by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(motionDuration(MotionDuration.SHORT, reduceMotion)),
        label = "date_chip_icon"
    )
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = null,
        modifier = Modifier
            .weight(weight)
            .scale(scale)
    ) {
        Box(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = iconColor
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 12.sp
                    ),
                    color = fgColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun formatPlainAmount(amount: Double): String {
    return if (amount % 1.0 == 0.0) {
        amount.toLong().toString()
    } else {
        amount.toString()
    }
}

private fun suggestedPurposeFor(preset: AppPreset, current: String): String =
    when (preset.id) {
        "swiggy", "zomato" -> "Food & Dining"
        "zepto", "blinkit" -> "Groceries"
        "amazon", "flipkart", "myntra", "ajio" -> "Shopping"
        "icici", "yono_sbi", "cred" -> "EMIs & Cards"
        "mobikwik", "phone_pe", "google_pay", "paytm", "cash" -> current
        else -> current
    }

@Preview(showBackground = true)
@Composable
fun AddSpendScreenPreview() {
    MyApplicationTheme {
        AddSpendScreen(
            onDismiss = {},
            onShowNotification = { _, _ -> },
            onSave = {}
        )
    }
}

