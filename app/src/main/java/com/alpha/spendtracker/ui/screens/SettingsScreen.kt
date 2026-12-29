/**
 * A dedicated settings screen consolidating appearance, security, AI defaults and account options.
 */
package com.alpha.spendtracker.ui.screens

import com.alpha.spendtracker.util.greetingName
import android.app.Activity
import androidx.compose.ui.platform.LocalContext
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.compose.ui.res.stringResource
import androidx.compose.material.icons.rounded.Language
import com.alpha.spendtracker.R
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.ViewWeek
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import com.alpha.spendtracker.ui.components.PrivacyPolicyDialog
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.alpha.spendtracker.data.AiPreferences
import com.alpha.spendtracker.ui.components.AiSettingsDialog
import com.alpha.spendtracker.ui.components.AppAvatar
import com.alpha.spendtracker.ui.components.BudgetEditorDialog
import com.alpha.spendtracker.ui.components.ManageCustomPresetsSheet
import com.alpha.spendtracker.ui.components.NotificationType
import com.alpha.spendtracker.ui.components.ProfileDialog
import com.alpha.spendtracker.ui.components.formatCurrencyRounded
import com.alpha.spendtracker.ui.icons.AppIcons
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.saveable.rememberSaveable
import com.alpha.spendtracker.ui.theme.MotionDuration
import com.alpha.spendtracker.ui.theme.MotionEasing
import com.alpha.spendtracker.ui.theme.Radius
import com.alpha.spendtracker.ui.theme.Spacing
import com.alpha.spendtracker.ui.theme.ThemePreference
import com.alpha.spendtracker.ui.theme.label
import com.alpha.spendtracker.ui.theme.motionDuration
import com.alpha.spendtracker.ui.theme.rememberAppHaptics
import com.alpha.spendtracker.ui.theme.rememberReduceMotion
import androidx.compose.material.icons.outlined.Palette
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.UserProfileChangeRequest

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    themePreference: ThemePreference,
    aiPreferences: AiPreferences,
    onBack: () -> Unit,
    onCycleTheme: () -> Unit,
    onShowNotification: (String, NotificationType) -> Unit,
    onUpdateAiPreferences: (String, String, String) -> Unit,
    onToggleBiometrics: (Boolean) -> Unit,
    onTogglePrivacyMode: (Boolean) -> Unit = {},
    onToggleE2eEncryption: (Boolean) -> Unit = {},
    onAiAssistantClick: () -> Unit,
    onRecurringBillsClick: () -> Unit,
    onNotesClick: () -> Unit,
    onWrappedClick: () -> Unit,
    onWeeklyWrappedClick: () -> Unit,
    onShareApp: () -> Unit,
    onLogout: () -> Unit,
    onUpdateMonthlyBudget: (Double) -> Unit = {},
    onAddCustomApp: (String) -> Unit = {},
    onAddCustomCategory: (String) -> Unit = {},
    onRemoveCustomApp: (String) -> Unit = {},
    onRemoveCustomCategory: (String) -> Unit = {}
) {
    var activeSection by rememberSaveable { mutableStateOf<SettingsSection?>(null) }
    var showSecurityOptions by remember { mutableStateOf(false) }
    var showPasswordUpdateDialog by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var showAiSettingsDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showBudgetEditorDialog by remember { mutableStateOf(false) }
    var showPrivacyPolicyDialog by remember { mutableStateOf(false) }
    var showCustomPresetsSheet by remember { mutableStateOf(false) }


    val currentLocales = AppCompatDelegate.getApplicationLocales()
    val currentLangTag = if (!currentLocales.isEmpty) currentLocales[0]?.language.orEmpty() else ""

    val currentLanguageDisplay = when (currentLangTag) {
        "te" -> stringResource(R.string.language_telugu)
        "hi" -> stringResource(R.string.language_hindi)
        "en" -> stringResource(R.string.language_english)
        else -> stringResource(R.string.language_system)
    }

    val auth = FirebaseAuth.getInstance()
    var displayName by remember { mutableStateOf(auth.currentUser?.displayName.orEmpty()) }
    val email = auth.currentUser?.email.orEmpty()
    val photoUrl = auth.currentUser?.photoUrl?.toString()

    val effectiveDisplayName = remember(displayName, email) {
        greetingName(displayName, email).orEmpty()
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
                            onShowNotification("Profile updated", NotificationType.SUCCESS)
                        } else {
                            onShowNotification(
                                "Error: ${task.exception?.message ?: "Could not save profile"}",
                                NotificationType.ERROR
                            )
                        }
                    }
                    .addOnFailureListener { e ->
                        showProfileDialog = false
                        onShowNotification(
                            "Error: ${e.message ?: "Could not save profile"}",
                            NotificationType.ERROR
                        )
                    }
            }
        )
    }

    if (showSecurityOptions) {
        AlertDialog(
            onDismissRequest = { showSecurityOptions = false },
            title = { Text(stringResource(R.string.account_security_title)) },
            text = { Text(stringResource(R.string.account_security_subtitle)) },
            confirmButton = {
                TextButton(onClick = {
                    showSecurityOptions = false
                    showPasswordUpdateDialog = true
                }) { Text(stringResource(R.string.change_password)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showSecurityOptions = false
                    if (email.isNotBlank()) {
                        auth.sendPasswordResetEmail(email)
                            .addOnCompleteListener { task ->
                                if (task.isSuccessful) {
                                    onShowNotification("Reset email sent to $email", NotificationType.SUCCESS)
                                } else {
                                    onShowNotification("Error: ${task.exception?.message}", NotificationType.ERROR)
                                }
                            }
                    }
                }) { Text(stringResource(R.string.forgot_password)) }
            }
        )
    }

    if (showPasswordUpdateDialog) {
        var newPassword by remember { mutableStateOf("") }
        var passwordVisible by remember { mutableStateOf(false) }
        var isUpdating by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { if (!isUpdating) showPasswordUpdateDialog = false },
            title = { Text(stringResource(R.string.change_password)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = newPassword,
                        onValueChange = { newPassword = it },
                        label = { Text(stringResource(R.string.new_password)) },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = null
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f),
                            unfocusedContainerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.03f),
                            disabledContainerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.015f),
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            disabledBorderColor = Color.Transparent,
                            focusedLabelColor = MaterialTheme.colorScheme.primary,
                            unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newPassword.length < 6) {
                            onShowNotification("Password should be at least 6 characters", NotificationType.ERROR)
                            return@Button
                        }
                        isUpdating = true
                        auth.currentUser?.updatePassword(newPassword)
                            ?.addOnCompleteListener { task ->
                                isUpdating = false
                                if (task.isSuccessful) {
                                    onShowNotification("Password updated successfully!", NotificationType.SUCCESS)
                                    showPasswordUpdateDialog = false
                                } else {
                                    onShowNotification("Error: ${task.exception?.message}", NotificationType.ERROR)
                                }
                            }
                    },
                    enabled = newPassword.isNotEmpty() && !isUpdating
                ) {
                    if (isUpdating) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    else Text(stringResource(R.string.update))
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasswordUpdateDialog = false }, enabled = !isUpdating) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showAiSettingsDialog) {
        AiSettingsDialog(
            currentPrefs = aiPreferences,
            customPresets = aiPreferences.customPresets,
            onSave = { currency, app, purpose ->
                onUpdateAiPreferences(currency, app, purpose)
                showAiSettingsDialog = false
                onShowNotification("Default settings updated", NotificationType.SUCCESS)
            },
            onDismiss = { showAiSettingsDialog = false }
        )
    }

    if (showCustomPresetsSheet) {
        ManageCustomPresetsSheet(
            custom = aiPreferences.customPresets,
            onAddApp = onAddCustomApp,
            onAddCategory = onAddCustomCategory,
            onRemoveApp = onRemoveCustomApp,
            onRemoveCategory = onRemoveCustomCategory,
            onDismiss = { showCustomPresetsSheet = false }
        )
    }

    if (showLanguageDialog) {
        val languages = listOf(
            "" to stringResource(R.string.language_system),
            "en" to stringResource(R.string.language_english),
            "te" to stringResource(R.string.language_telugu),
            "hi" to stringResource(R.string.language_hindi)
        )
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = { Text(stringResource(R.string.select_language), fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    languages.forEach { (code, name) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showLanguageDialog = false
                                    val localeList = if (code.isBlank()) {
                                        LocaleListCompat.getEmptyLocaleList()
                                    } else {
                                        LocaleListCompat.forLanguageTags(code)
                                    }
                                    AppCompatDelegate.setApplicationLocales(localeList)
                                }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = (currentLangTag == code),
                                onClick = null
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = name,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (currentLangTag == code) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    val budgetUpdatedMsg = stringResource(R.string.budget_updated_success)
    val budgetRemovedMsg = stringResource(R.string.budget_removed_success)

    if (showBudgetEditorDialog) {
        BudgetEditorDialog(
            currentBudget = aiPreferences.monthlyBudget,
            currency = aiPreferences.defaultCurrency,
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

    if (showPrivacyPolicyDialog) {
        PrivacyPolicyDialog(
            isE2eEncryptionEnabled = aiPreferences.isE2eEncryptionEnabled,
            onToggleE2eEncryption = onToggleE2eEncryption,
            onDismiss = { showPrivacyPolicyDialog = false }
        )
    }

    val appHaptics = rememberAppHaptics()
    val reduceMotion = rememberReduceMotion()
    val transitionDuration = motionDuration(MotionDuration.SHORT, reduceMotion)

    BackHandler(enabled = activeSection != null) {
        activeSection = null
    }

    val topBarTitle = when (activeSection) {
        null -> stringResource(R.string.settings_title)
        SettingsSection.ACCOUNT -> stringResource(R.string.settings_section_account)
        SettingsSection.AI -> stringResource(R.string.settings_section_ai)
        SettingsSection.APP -> stringResource(R.string.settings_section_app)
        SettingsSection.TOOLS -> stringResource(R.string.settings_section_tools)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    AnimatedContent(
                        targetState = topBarTitle,
                        transitionSpec = {
                            fadeIn(tween(transitionDuration)) togetherWith fadeOut(tween(transitionDuration))
                        },
                        label = "settings_title"
                    ) { title ->
                        Text(title, fontWeight = FontWeight.Bold)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (activeSection != null) {
                            activeSection = null
                        } else {
                            onBack()
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            AnimatedContent(
                targetState = activeSection,
                transitionSpec = {
                    val forward = targetState != null && initialState == null
                    val offsetFactor = if (forward) 1 else -1
                    (slideInHorizontally(tween(transitionDuration, easing = MotionEasing)) { it / 4 * offsetFactor } +
                        fadeIn(tween(transitionDuration))) togetherWith
                        (slideOutHorizontally(tween(transitionDuration, easing = MotionEasing)) { -it / 5 * offsetFactor } +
                            fadeOut(tween(transitionDuration / 2)))
                },
                label = "settings_section_transition",
                modifier = Modifier.fillMaxSize()
            ) { section ->
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp),
                        contentPadding = PaddingValues(
                            start = Spacing.ml,
                            top = Spacing.md,
                            end = Spacing.ml,
                            bottom = 120.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(if (section == null) Spacing.md else Spacing.lg)
                    ) {
                        when (section) {
                            null -> {
                                // Profile hero card
                                item {
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(Radius.xl),
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { showProfileDialog = true }
                                                .padding(Spacing.ml),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            AppAvatar(
                                                name = effectiveDisplayName,
                                                color = MaterialTheme.colorScheme.primary,
                                                size = 56.dp,
                                                photoUrl = photoUrl
                                            )
                                            Spacer(modifier = Modifier.width(Spacing.lg))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = effectiveDisplayName.ifBlank { "User" },
                                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = email.ifBlank { "Not signed in" },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(Spacing.sm))
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                                                modifier = Modifier.size(38.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Edit,
                                                        contentDescription = "Edit Profile",
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Account & Privacy tile
                                item {
                                    SettingsHubCard(
                                        icon = Icons.Rounded.Shield,
                                        title = stringResource(R.string.settings_section_account),
                                        subtitle = stringResource(R.string.settings_section_account_subtitle),
                                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                        iconTint = MaterialTheme.colorScheme.primary,
                                        onClick = {
                                            appHaptics.tick()
                                            activeSection = SettingsSection.ACCOUNT
                                        }
                                    )
                                }

                                // AI tile
                                item {
                                    SettingsHubCard(
                                        icon = AppIcons.Ai,
                                        title = stringResource(R.string.settings_section_ai),
                                        subtitle = stringResource(R.string.settings_section_ai_subtitle),
                                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                        iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        onClick = {
                                            appHaptics.tick()
                                            activeSection = SettingsSection.AI
                                        }
                                    )
                                }

                                // App Settings tile
                                item {
                                    SettingsHubCard(
                                        icon = Icons.Rounded.Tune,
                                        title = stringResource(R.string.settings_section_app),
                                        subtitle = stringResource(R.string.settings_section_app_subtitle),
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                                        iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        onClick = {
                                            appHaptics.tick()
                                            activeSection = SettingsSection.APP
                                        }
                                    )
                                }

                                // Tools & Recaps tile
                                item {
                                    SettingsHubCard(
                                        icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                                        title = stringResource(R.string.settings_section_tools),
                                        subtitle = stringResource(R.string.settings_section_tools_subtitle),
                                        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                                        iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                                        onClick = {
                                            appHaptics.tick()
                                            activeSection = SettingsSection.TOOLS
                                        }
                                    )
                                }

                                // Share App action card
                                item {
                                    SettingsHubCard(
                                        icon = Icons.Rounded.Share,
                                        title = stringResource(R.string.share_app_title),
                                        subtitle = stringResource(R.string.share_app_subtitle),
                                        containerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                                        iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        onClick = onShareApp,
                                        modifier = Modifier.padding(top = Spacing.xs)
                                    )
                                }
                            }

                            SettingsSection.ACCOUNT -> {
                                // Security & Privacy Card
                                item {
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(Radius.xl),
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainer
                                        )
                                    ) {
                                        Column {
                                            SettingsRow(
                                                icon = Icons.Rounded.Password,
                                                title = stringResource(R.string.account_security_title),
                                                subtitle = stringResource(R.string.account_security_subtitle),
                                                onClick = { showSecurityOptions = true }
                                            )
                                            SettingsDivider()
                                            SettingsRow(
                                                icon = Icons.Rounded.Fingerprint,
                                                title = stringResource(R.string.biometric_title),
                                                subtitle = stringResource(R.string.biometric_subtitle),
                                                onClick = { onToggleBiometrics(!aiPreferences.isBiometricEnabled) },
                                                trailing = {
                                                    Switch(
                                                        checked = aiPreferences.isBiometricEnabled,
                                                        onCheckedChange = null
                                                    )
                                                }
                                            )
                                            SettingsDivider()
                                            SettingsRow(
                                                icon = Icons.Rounded.VisibilityOff,
                                                title = stringResource(R.string.privacy_mode_title),
                                                subtitle = stringResource(R.string.privacy_mode_subtitle),
                                                onClick = {
                                                    appHaptics.tick()
                                                    onTogglePrivacyMode(!aiPreferences.isPrivacyModeEnabled)
                                                },
                                                trailing = {
                                                    Switch(
                                                        checked = aiPreferences.isPrivacyModeEnabled,
                                                        onCheckedChange = null
                                                    )
                                                }
                                            )
                                            SettingsDivider()
                                            SettingsRow(
                                                icon = Icons.Rounded.Shield,
                                                title = "Privacy Policy",
                                                subtitle = "Read policy & cloud privacy settings",
                                                onClick = { showPrivacyPolicyDialog = true }
                                            )
                                        }
                                    }
                                }

                                // Sign Out Card (separated for clarity & safety)
                                item {
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(Radius.xl),
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainer
                                        )
                                    ) {
                                        SettingsRow(
                                            icon = Icons.AutoMirrored.Rounded.Logout,
                                            title = stringResource(R.string.sign_out_title),
                                            subtitle = stringResource(R.string.sign_out_subtitle),
                                            iconTint = MaterialTheme.colorScheme.error,
                                            titleColor = MaterialTheme.colorScheme.error,
                                            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.28f),
                                            onClick = onLogout
                                        )
                                    }
                                }
                            }

                            SettingsSection.AI -> {
                                item {
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(Radius.xl),
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainer
                                        )
                                    ) {
                                        Column {
                                            SettingsRow(
                                                icon = AppIcons.Ai,
                                                title = stringResource(R.string.ai_assistant_title),
                                                subtitle = stringResource(R.string.ai_assistant_subtitle),
                                                onClick = onAiAssistantClick
                                            )
                                            SettingsDivider()
                                            SettingsRow(
                                                icon = Icons.Rounded.Tune,
                                                title = stringResource(R.string.app_defaults_title),
                                                subtitle = "${aiPreferences.defaultCurrency} · ${aiPreferences.defaultApp} · ${aiPreferences.defaultPurpose}",
                                                onClick = { showAiSettingsDialog = true }
                                            )
                                            SettingsDivider()
                                            SettingsRow(
                                                icon = Icons.Rounded.Category,
                                                title = stringResource(R.string.custom_presets_title),
                                                subtitle = stringResource(R.string.custom_presets_subtitle),
                                                onClick = { showCustomPresetsSheet = true }
                                            )
                                        }
                                    }
                                }
                            }

                            SettingsSection.APP -> {
                                item {
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(Radius.xl),
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainer
                                        )
                                    ) {
                                        Column {
                                            SettingsRow(
                                                icon = Icons.Rounded.Language,
                                                title = stringResource(R.string.language_title),
                                                subtitle = currentLanguageDisplay,
                                                onClick = { showLanguageDialog = true }
                                            )
                                            SettingsDivider()
                                            SettingsRow(
                                                icon = when (themePreference) {
                                                    ThemePreference.SYSTEM -> AppIcons.ThemeAuto
                                                    ThemePreference.LIGHT -> AppIcons.ThemeLight
                                                    ThemePreference.DARK -> AppIcons.ThemeDark
                                                    ThemePreference.OLED -> AppIcons.ThemeDark
                                                    ThemePreference.WALLPAPER -> Icons.Outlined.Palette
                                                },
                                                title = stringResource(R.string.theme_title),
                                                subtitle = themePreference.label(),
                                                onClick = onCycleTheme
                                            )
                                            SettingsDivider()
                                            val isBudgetEnabled = aiPreferences.monthlyBudget > 0.0
                                            val budgetSubtitle = if (isBudgetEnabled) {
                                                "${aiPreferences.defaultCurrency}${formatCurrencyRounded(aiPreferences.monthlyBudget)} / month"
                                            } else {
                                                stringResource(R.string.monthly_budget_disabled)
                                            }
                                            SettingsRow(
                                                icon = Icons.Rounded.AccountBalanceWallet,
                                                title = stringResource(R.string.monthly_budget_title),
                                                subtitle = budgetSubtitle,
                                                onClick = { showBudgetEditorDialog = true },
                                                trailing = {
                                                    Switch(
                                                        checked = isBudgetEnabled,
                                                        onCheckedChange = { checked ->
                                                            if (checked) {
                                                                showBudgetEditorDialog = true
                                                            } else {
                                                                onUpdateMonthlyBudget(0.0)
                                                                onShowNotification(budgetRemovedMsg, NotificationType.INFO)
                                                            }
                                                        }
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            SettingsSection.TOOLS -> {
                                item {
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(Radius.xl),
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainer
                                        )
                                    ) {
                                        Column {
                                            SettingsRow(
                                                icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                                                title = stringResource(R.string.recurring_bills_title),
                                                subtitle = stringResource(R.string.recurring_bills_subtitle),
                                                onClick = onRecurringBillsClick
                                            )
                                            SettingsDivider()
                                            SettingsRow(
                                                icon = AppIcons.Notes,
                                                title = stringResource(R.string.notes_title),
                                                subtitle = stringResource(R.string.notes_subtitle),
                                                onClick = onNotesClick
                                            )
                                            SettingsDivider()
                                            SettingsRow(
                                                icon = Icons.Rounded.CalendarMonth,
                                                title = stringResource(R.string.wrapped_settings_title),
                                                subtitle = stringResource(R.string.wrapped_settings_subtitle),
                                                onClick = onWrappedClick
                                            )
                                            SettingsDivider()
                                            SettingsRow(
                                                icon = Icons.Rounded.ViewWeek,
                                                title = stringResource(R.string.weekly_wrapped_settings_title),
                                                subtitle = stringResource(R.string.weekly_wrapped_settings_subtitle),
                                                onClick = onWeeklyWrappedClick
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private enum class SettingsSection {
    ACCOUNT,
    AI,
    APP,
    TOOLS
}

@Composable
private fun SettingsHubCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    containerColor: Color,
    iconTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Radius.xl),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = Spacing.ml, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = containerColor,
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(Spacing.lg))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(Spacing.sm))
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    containerColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
    iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CircleShape,
            color = containerColor,
            modifier = Modifier.size(44.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = titleColor
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        if (trailing != null) {
            trailing()
        } else {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 78.dp, end = 18.dp),
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
    )
}
