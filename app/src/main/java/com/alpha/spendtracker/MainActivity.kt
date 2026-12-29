/**
 * The main entry point for the Spend Tracker application, handling navigation and theme management.
 */
package com.alpha.spendtracker

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import com.alpha.spendtracker.R
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.splashscreen.SplashScreenViewProvider
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.view.View
import android.view.animation.AccelerateInterpolator
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.TransformOrigin
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.alpha.spendtracker.data.AiResultIntent
import com.alpha.spendtracker.data.AiTransactionProcessor
import com.alpha.spendtracker.data.AiTransactionResponse
import com.alpha.spendtracker.data.ChatMessage
import com.alpha.spendtracker.data.SyncStatus
import com.alpha.spendtracker.data.userMessageOrGeneric
import com.alpha.spendtracker.data.Spend
import com.alpha.spendtracker.ui.components.CompactNavBar
import com.alpha.spendtracker.ui.components.SpendEditMorphProvider
import com.alpha.spendtracker.ui.components.rememberSpendEditMorphState
import com.alpha.spendtracker.ui.components.spendEditorMorph
import com.alpha.spendtracker.ui.components.spendMorphContentTransform
import com.alpha.spendtracker.ui.components.NavBarItem
import com.alpha.spendtracker.ui.components.AiConfirmationScreen
import com.alpha.spendtracker.ui.components.AiBatchConfirmationScreen
import com.alpha.spendtracker.ui.components.toDraft
import com.alpha.spendtracker.ui.components.AiInputBottomSheet
import com.alpha.spendtracker.ui.components.VoiceInputOverlay
import com.alpha.spendtracker.util.VoiceInputHelper
import com.alpha.spendtracker.util.greetingName
import com.alpha.spendtracker.ui.components.AppNotificationHost
import com.alpha.spendtracker.ui.components.AppLaunchReveal
import com.alpha.spendtracker.ui.components.ProvideAuthIntro
import com.alpha.spendtracker.ui.components.WelcomeGreetingLead
import com.alpha.spendtracker.ui.components.WelcomeReveal
import com.alpha.spendtracker.ui.components.BannerNotification
import com.alpha.spendtracker.ui.components.NotificationAction
import com.alpha.spendtracker.ui.components.BillTrackingBottomSheet
import com.alpha.spendtracker.ui.components.NotificationType
import com.alpha.spendtracker.ui.components.PrivacyPolicyDialog
import com.alpha.spendtracker.ui.icons.AppIcons
import com.alpha.spendtracker.ui.screens.AddSpendScreen
import com.alpha.spendtracker.ui.screens.DashboardScreen
import com.alpha.spendtracker.ui.screens.HistoryScreen
import com.alpha.spendtracker.ui.screens.LendBorrowScreen
import com.alpha.spendtracker.ui.screens.AuthFlowScreen
import com.alpha.spendtracker.ui.screens.rememberHistoryCalendarState
import com.alpha.spendtracker.ui.screens.rememberMonthChoices
import com.alpha.spendtracker.ui.components.WrappedBannerInfo
import com.alpha.spendtracker.data.RecapPreferences
import com.alpha.spendtracker.data.SpendRecap
import com.alpha.spendtracker.ui.screens.NewSpend
import com.alpha.spendtracker.ui.screens.NotesHistoryScreen
import com.alpha.spendtracker.ui.screens.NotesScreen
import com.alpha.spendtracker.ui.screens.RecurringBillsScreen
import com.alpha.spendtracker.ui.screens.SettingsScreen
import com.alpha.spendtracker.ui.screens.TransactionHistoryScreen
import com.alpha.spendtracker.ui.theme.MotionDuration
import com.alpha.spendtracker.ui.theme.MyApplicationTheme
import com.alpha.spendtracker.ui.theme.rememberAppHaptics
import com.alpha.spendtracker.ui.components.AiAnalyzingOverlay
import com.alpha.spendtracker.ui.components.ProvidePrivacyMode
import com.alpha.spendtracker.ui.components.SaveCelebrationOverlay
import com.alpha.spendtracker.ui.components.SpendSavedEvent
import com.alpha.spendtracker.ui.components.SpendSavedOverlay
import com.alpha.spendtracker.ui.components.ThemeRevealContainer
import com.alpha.spendtracker.ui.components.formatCurrency
import com.alpha.spendtracker.ui.components.rememberSpendSoundPlayer
import com.alpha.spendtracker.ui.theme.Radius
import com.alpha.spendtracker.ui.theme.Sizes
import com.alpha.spendtracker.ui.theme.Spacing
import com.alpha.spendtracker.ui.theme.ThemePreference
import com.alpha.spendtracker.ui.theme.MotionEasing
import com.alpha.spendtracker.ui.theme.isDark
import com.alpha.spendtracker.ui.theme.motionDuration
import com.alpha.spendtracker.ui.theme.rememberReduceMotion
import com.alpha.spendtracker.ui.theme.next
import com.alpha.spendtracker.ui.theme.rememberPressScale
import com.alpha.spendtracker.ui.theme.rememberThemePreference
import com.alpha.spendtracker.ui.viewmodel.SpendViewModel
import com.alpha.spendtracker.ui.viewmodel.TimeFilter
import com.alpha.spendtracker.utils.UpdateChecker
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.UpdateAvailability
import com.google.firebase.auth.FirebaseAuth
import com.alpha.spendtracker.ui.theme.WindowWidthSizeClass
import com.alpha.spendtracker.ui.theme.rememberWindowWidthSizeClass
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

enum class ActiveView { DASHBOARD, LEND_BORROW, HISTORY, HISTORY_TRASH, ADD_SPEND, LEND_BORROW_HISTORY, RECURRING_BILLS, NOTES, NOTES_HISTORY, SETTINGS }

private const val STARTUP_PROMPT_DELAY_MS = 15_000L
private const val AUTH_EXIT_MS = 420
private const val AUTH_EXIT_ZOOM = 0.08f

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    private val spendViewModel: SpendViewModel by viewModels()
    private lateinit var appUpdateManager: AppUpdateManager
    private val MY_UPDATE_REQUEST_CODE = 1001

    private var isBiometricPromptShowing = false

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            // Permission granted, notifications will show
        }
    }

    private var _intentState = mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen().setOnExitAnimationListener(::playSplashExit)
        super.onCreate(savedInstanceState)
        
        _intentState.value = intent

        appUpdateManager = AppUpdateManagerFactory.create(applicationContext)
        checkPlayStoreUpdate()

        enableEdgeToEdge()
        setContent {
            val themePref = rememberThemePreference()
            ThemeRevealContainer { revealState ->
                MyApplicationTheme(
                    themePreference = themePref.value
                ) {
                    MainContainer(
                        viewModel = spendViewModel,
                        themePreference = themePref.value,
                        onCycleTheme = {
                            revealState.trigger {
                                themePref.value = themePref.value.next()
                            }
                        },
                        intent = _intentState.value,
                    )
                }
            }
        }
    }

    /**
     * The splash swells slightly and fades into the first frame instead of vanishing. ObjectAnimator
     * follows the system animator scale, so with animations off this ends at once; the splash view
     * must be removed either way or it stays on screen.
     *
     * Animates the whole splash view, never `provider.iconView`: on Android 12+ that getter throws
     * a NullPointerException when the system shows the splash without an icon, which it does for
     * some launches that do not come from the launcher (notifications, shortcuts, adb).
     */
    private fun playSplashExit(provider: SplashScreenViewProvider) {
        val splash = provider.view
        AnimatorSet().apply {
            playTogether(
                ObjectAnimator.ofFloat(splash, View.SCALE_X, 1f, 1.1f),
                ObjectAnimator.ofFloat(splash, View.SCALE_Y, 1f, 1.1f),
                ObjectAnimator.ofFloat(splash, View.ALPHA, 1f, 0f)
            )
            duration = 280L
            interpolator = AccelerateInterpolator(1.4f)
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) = provider.remove()
            })
            start()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        _intentState.value = intent
    }

    override fun onResume() {
        super.onResume()
        appUpdateManager
            .appUpdateInfo
            .addOnSuccessListener { appUpdateInfo ->
                if (appUpdateInfo.updateAvailability()
                    == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS
                ) {
                    // If an in-app update is already running, resume the update.
                    appUpdateManager.startUpdateFlowForResult(
                        appUpdateInfo,
                        this,
                        AppUpdateOptions.newBuilder(AppUpdateType.IMMEDIATE).build(),
                        MY_UPDATE_REQUEST_CODE
                    )
                }
            }
    }

    private fun checkPlayStoreUpdate() {
        val appUpdateInfoTask = appUpdateManager.appUpdateInfo
        appUpdateInfoTask.addOnSuccessListener { appUpdateInfo ->
            if (appUpdateInfo.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE
                && appUpdateInfo.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)
            ) {
                appUpdateManager.startUpdateFlowForResult(
                    appUpdateInfo,
                    this,
                    AppUpdateOptions.newBuilder(AppUpdateType.IMMEDIATE).build(),
                    MY_UPDATE_REQUEST_CODE
                )
            }
        }
    }

    fun showBiometricPrompt(onSuccess: () -> Unit) {
        if (isBiometricPromptShowing) return
        isBiometricPromptShowing = true

        val executor = ContextCompat.getMainExecutor(this)
        val biometricPrompt = BiometricPrompt(this, executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    isBiometricPromptShowing = false
                }

                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    isBiometricPromptShowing = false
                    onSuccess()
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    isBiometricPromptShowing = false
                }
            })

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(R.string.unlock_spendly))
            .setSubtitle(getString(R.string.biometric_prompt_subtitle))
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            .build()

        biometricPrompt.authenticate(promptInfo)
    }

    /**
     * Whether this device can actually authenticate (enrolled biometric or a device PIN/
     * pattern/password). Used to gate the one-time "enable app lock" offer so we never
     * pitch a feature the device can't back.
     */
    fun canAuthenticate(): Boolean =
        BiometricManager.from(this).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        ) == BiometricManager.BIOMETRIC_SUCCESS

    fun handleEmailLink(intent: Intent?, onShowNotification: (String, NotificationType) -> Unit) {
        val auth = FirebaseAuth.getInstance()
        val link = intent?.data?.toString()
        if (link != null && (auth.isSignInWithEmailLink(link))) {
            val email = "" 
            auth.signInWithEmailLink(email, link)
                .addOnCompleteListener { task ->
                    if (task.isSuccessful) {
                        onShowNotification("Signed in with email link!", NotificationType.SUCCESS)
                    } else {
                        onShowNotification("Error signing in with link", NotificationType.ERROR)
                    }
                }
        }
    }

    fun checkNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

@Composable
fun LockedOverlay(onUnlock: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.98f))
            .clickable(enabled = true, onClick = {}), // Intercept clicks
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(24.dp)
        ) {
            Surface(
                modifier = Modifier.size(90.dp),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(44.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(32.dp))
            
            Text(
                "Spendly Locked",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            
            Spacer(modifier = Modifier.height(12.dp))
            
            Text(
                "Authentication required to access your financial dashboard.",
                style = MaterialTheme.typography.bodyLarge,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            
            Spacer(modifier = Modifier.height(40.dp))
            
            Button(
                onClick = onUnlock,
                modifier = Modifier.fillMaxWidth(0.7f).heightIn(min = 56.dp),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 24.dp)
            ) {
                Icon(Icons.Rounded.Fingerprint, null)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.unlock_spendly))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainContainer(
    viewModel: SpendViewModel,
    themePreference: ThemePreference,
    onCycleTheme: () -> Unit,
    intent: Intent? = null
) {
    val auth = remember { FirebaseAuth.getInstance() }
    var currentUser by remember { mutableStateOf(auth.currentUser) }
    var isRegistering by remember { mutableStateOf(value = false) }
    
    val context = LocalContext.current
    val resources = LocalResources.current
    val stringUndo = stringResource(R.string.undo)
    val stringUndoDone = stringResource(R.string.undo_done)
    val stringUndoDeleted = stringResource(R.string.undo_deleted)
    val stringUndoUpdated = stringResource(R.string.undo_updated)
    val scope = rememberCoroutineScope()
    
    var currentNotification by remember { mutableStateOf<BannerNotification?>(null) }

    fun showNotification(message: String, type: NotificationType = NotificationType.INFO) {
        currentNotification = BannerNotification(message, type)
    }

    /**
     * Announces the outcome of a repository mutation. The confirmation is only shown when the write
     * actually landed — these call sites used to print "logged successfully!" the instant the
     * coroutine was launched, so a failed save looked identical to a successful one.
     *
     * A failure here means the *local* write failed and the action was lost. Cloud-sync trouble is
     * not an error: it surfaces separately, through the [SyncStatus] banner.
     */
    fun notifyResult(
        result: Result<Unit>,
        success: String,
        tone: NotificationType = NotificationType.SUCCESS
    ) {
        result.fold(
            onSuccess = { showNotification(success, tone) },
            onFailure = { showNotification(it.userMessageOrGeneric(), NotificationType.ERROR) }
        )
    }

    /**
     * Like [notifyResult], but the banner carries an "Undo" action for [UNDO_WINDOW_MS]. [onUndo]
     * receives the mutation's result (e.g. the Recycle Bin entry a delete created) and must itself
     * write a fresh soft-delete / restore — undo is just another last-write-wins mutation.
     */
    fun <T> notifyUndoable(
        result: Result<T>,
        message: String,
        tone: NotificationType = NotificationType.INFO,
        onUndo: (T) -> Unit
    ) {
        result.fold(
            onSuccess = { value ->
                currentNotification = BannerNotification(
                    message = message,
                    type = tone,
                    action = NotificationAction(stringUndo) {
                        currentNotification = null
                        onUndo(value)
                    }
                )
            },
            onFailure = { showNotification(it.userMessageOrGeneric(), NotificationType.ERROR) }
        )
    }

    // The outcome of tapping Undo; a quiet confirmation, or the error if the reversal failed.
    fun notifyUndone(result: Result<Unit>) =
        notifyResult(result, stringUndoDone, NotificationType.INFO)

    // Every spend delete goes through here so History, Dues and the Dashboard all offer Undo.
    // Undo reuses the trash screen's Restore (restoreFromHistory), which also clears the bin entry.
    fun deleteSpendWithUndo(spend: Spend) {
        viewModel.deleteSpendUndoable(spend) { result ->
            notifyUndoable(result, stringUndoDeleted) { history ->
                viewModel.restoreSpend(history) { notifyUndone(it) }
            }
        }
    }

    // Auto-dismiss (3s, or 5s with Undo) and swipe/tap dismissal live in AppNotificationHost.
    // Only clear the banner that asked to go, so a late dismissal never clears a newer one.
    fun dismissNotification(n: BannerNotification) {
        if (currentNotification === n) currentNotification = null
    }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose {
            auth.removeAuthStateListener(listener)
        }
    }

    // App-update check lives ABOVE the auth early-return so it runs regardless of
    // sign-in state — users on sideloaded/GitHub builds get prompted even on the
    // Sign In / Register screen. The dialog floats in its own window, so it overlays
    // whichever screen is showing. Runs once per app session; suppression is
    // per-version so a dismissed release is never re-prompted.
    val aiPrefs by viewModel.aiPreferences.collectAsStateWithLifecycle()
    val appHaptics = rememberAppHaptics()
    var celebrationKey by remember { mutableIntStateOf(0) }
    val stringExpenseLogged = stringResource(R.string.expense_logged_title)
    val stringBillPaid = stringResource(R.string.bill_paid_title)
    val spendSoundPlayer = rememberSpendSoundPlayer()
    var spendSavedSeq by remember { mutableIntStateOf(0) }
    var activeSpendSavedEvent by remember { mutableStateOf<SpendSavedEvent?>(null) }
    val rootReduceMotion = rememberReduceMotion()
    fun triggerSpendSavedCelebration(
        title: String,
        amountText: String? = null,
        subtitle: String? = null,
        onUndo: (() -> Unit)? = null
    ) {
        appHaptics.confirm()
        spendSoundPlayer.playSpendSaved()
        if (rootReduceMotion) {
            currentNotification = BannerNotification(
                message = title,
                type = NotificationType.SUCCESS,
                action = onUndo?.let { undo ->
                    NotificationAction(stringUndo) {
                        currentNotification = null
                        undo()
                    }
                }
            )
        } else {
            spendSavedSeq++
            activeSpendSavedEvent = SpendSavedEvent(
                id = spendSavedSeq.toLong(),
                title = title,
                amountText = amountText,
                subtitle = subtitle,
                onUndo = onUndo
            )
        }
    }
    val isBiometricAuthenticated by viewModel.isBiometricAuthenticated.collectAsStateWithLifecycle()
    val needsBiometric = aiPrefs.isBiometricEnabled

    // Set while the auth screens are up, so the signed-in side knows to play the welcome moment.
    var cameFromAuth by rememberSaveable { mutableStateOf(false) }
    // Keeps the auth screens composed after sign-in until their exit animation has played.
    var authExitPending by rememberSaveable { mutableStateOf(false) }
    val welcomeName = greetingName(currentUser?.displayName, currentUser?.email)?.substringBefore(' ')
    // Plays the kinetic Spendly launch graphic once per cold start (skipped when reduced motion is on).
    var launchRevealPlayed by rememberSaveable { mutableStateOf(false) }
    val isIntroAnimationShowing = !launchRevealPlayed || (currentUser != null && cameFromAuth)

    // Hold startup modals (Privacy Policy, Update Available, Notification permission, App Lock offer)
    // and ambient banners (Sync status, Wrapped) until after launch/welcome animations finish plus a
    // calm 15-second settle window so nothing ever pops over the opening motion.
    var startupPromptsReady by remember { mutableStateOf(false) }
    LaunchedEffect(isIntroAnimationShowing, currentUser != null, needsBiometric, isBiometricAuthenticated) {
        if (isIntroAnimationShowing || (currentUser != null && needsBiometric && !isBiometricAuthenticated)) {
            startupPromptsReady = false
            return@LaunchedEffect
        }
        delay(STARTUP_PROMPT_DELAY_MS)
        startupPromptsReady = true
    }

    // Clear the redundant "Login successful!" toast while the full-screen WelcomeReveal runs.
    LaunchedEffect(currentUser != null, isRegistering, cameFromAuth) {
        if (currentUser != null && !isRegistering && cameFromAuth) {
            currentNotification = null
        }
    }

    var pendingUpdate by remember { mutableStateOf<UpdateChecker.UpdateInfo?>(null) }
    val updateChecker = remember { UpdateChecker(context) }

    LaunchedEffect(Unit) {
        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val currentVersion = packageInfo.versionName ?: "0.0.0"
        val update = updateChecker.checkForUpdates(currentVersion)
        if (update != null && update.version != aiPrefs.dismissedUpdateVersion) {
            pendingUpdate = update
        }
    }

    val update = pendingUpdate
    if (update != null && startupPromptsReady && !isIntroAnimationShowing) {
        AlertDialog(
            onDismissRequest = { pendingUpdate = null },
            title = { Text("New Update Available") },
            text = { Text("Version ${update.version} of Spendly is available on GitHub. Would you like to download it now?") },
            confirmButton = {
                Button(onClick = {
                    // Remember this version so we don't prompt again after the user heads off to install it.
                    viewModel.dismissUpdateVersion(update.version)
                    updateChecker.openUpdateUrl(update.downloadUrl)
                    pendingUpdate = null
                }) { Text("Download") }
            },
            dismissButton = {
                TextButton(onClick = {
                    viewModel.dismissUpdateVersion(update.version)
                    pendingUpdate = null
                }) { Text("Later") }
            }
        )
    }

    if (currentUser == null || isRegistering || authExitPending) {
        val currentIsRegistering = isRegistering
        LaunchedEffect(Unit) {
            cameFromAuth = true
            authExitPending = true
        }
        // Which auth screen is showing, and the email shared between them so it
        // carries over when the user switches Sign In <-> Register.
        var showRegister by rememberSaveable { mutableStateOf(false) }
        var authEmail by rememberSaveable { mutableStateOf("") }
        var authIntroPlayed by rememberSaveable { mutableStateOf(false) }

        // Once signed in, the auth screen zooms forward and dissolves while the greeting fades in
        // where WelcomeReveal draws it, so the hand-off has no visible cut. A sign-in the auth flow
        // takes back (unverified email, a Resend) snaps the screen straight back.
        val signedIn = currentUser != null && !isRegistering
        val reduceMotion = rememberReduceMotion()
        val authExit = remember { Animatable(0f) }
        LaunchedEffect(signedIn) {
            if (signedIn) {
                authExit.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = motionDuration(AUTH_EXIT_MS, reduceMotion),
                        easing = FastOutLinearInEasing
                    )
                )
                authExitPending = false
            } else {
                authExit.snapTo(0f)
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = authExit.value
                        alpha = 1f - p
                        val zoom = 1f + AUTH_EXIT_ZOOM * p
                        scaleX = zoom
                        scaleY = zoom
                    }
            ) {
                ProvideAuthIntro(played = authIntroPlayed, markPlayed = { authIntroPlayed = true }) {
                    AuthFlowScreen(
                        showRegister = showRegister,
                        authEmail = authEmail,
                        onEmailChange = { authEmail = it },
                        onShowRegisterChange = { showRegister = it },
                        onLoginSuccess = {
                            if (currentIsRegistering) {
                                isRegistering = false
                            }
                        },
                        onShowNotification = { msg, type -> showNotification(msg, type) },
                        onAuthFlowStart = { isRegistering = true },
                        onAuthFlowFinished = { isRegistering = false }
                    )
                }

                // Notification overlay is also needed here — the auth screen returns
                // early, before the main content's notification banner is composed,
                // so without this, the auth screens' messages (validation errors,
                // "email sent", etc.) would be set but never displayed.
                if (launchRevealPlayed) {
                    AppNotificationHost(
                        notification = currentNotification,
                        onDismiss = ::dismissNotification,
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                }

                if (!launchRevealPlayed) {
                    AppLaunchReveal(onFinished = { launchRevealPlayed = true })
                }
            }

            if (signedIn) {
                WelcomeGreetingLead(name = welcomeName, progress = { authExit.value })
            }
        }
        return
    }

    // AI Flow State
    var showAiInput by remember { mutableStateOf(false) }
    var showVoiceInput by remember { mutableStateOf(false) }
    var showAiHistoryAssistant by remember { mutableStateOf(false) }
    // One entry for an ordinary sentence; several when it described more than one expense.
    var aiProcessingResult by remember { mutableStateOf<List<AiTransactionResponse>?>(null) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var discardCallback by remember { mutableStateOf<(() -> Unit)?>(null) }

    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            showVoiceInput = true
        } else {
            showNotification("Voice needs mic access — you can still type", NotificationType.ERROR)
        }
    }

    // Navigation State
    var activeView by rememberSaveable { mutableStateOf(ActiveView.DASHBOARD) }
    // Where ADD_SPEND should return to on save/dismiss — the major screen it was opened from.
    var returnTo by rememberSaveable { mutableStateOf(ActiveView.DASHBOARD) }
    var historySearchQuery by rememberSaveable { mutableStateOf("") }
    var historyCategoryFilter by rememberSaveable { mutableStateOf("All") }
    var historyTimeFilter by rememberSaveable { mutableStateOf(TimeFilter.ALL) }
    var historyDateRangeOverride by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    // Open/closed months of the History and Dues lists. Held here rather than inside the screens:
    // AnimatedContent drops a screen's state on navigation, which reopened months the user had closed.
    val historyMonthChoices = rememberMonthChoices()
    val duesMonthChoices = rememberMonthChoices()
    val historyCalendarState = rememberHistoryCalendarState()
    var editingSpend by remember { mutableStateOf<Spend?>(null) }
    // Which log row (if any) grows into the edit screen and shrinks back (SharedSpendTransition.kt).
    // Every path that opens ADD_SPEND reports to it via onEditorOpened.
    val spendMorph = rememberSpendEditMorphState()
    var prefilledBillSpend by remember { mutableStateOf<NewSpend?>(null) }
    var showBillTrackingSheet by remember { mutableStateOf(false) }
    // `yyyy-MM` of the month the Wrapped sheet shows; null while it is closed.
    var wrappedMonthKey by rememberSaveable { mutableStateOf<String?>(null) }
    var weeklyRecapWeekKey by rememberSaveable { mutableStateOf<String?>(null) }
    // Set when a note-linked transaction is tapped in History; NotesScreen consumes it to
    // auto-open that note, then clears it.
    var pendingNoteUuid by rememberSaveable { mutableStateOf<String?>(null) }

    // Real back history across the major screens (Dashboard, Dues, History,
    // Recurring Bills, Notes, Settings) so system back retraces actual visits instead of
    // always jumping to Dashboard. Detail screens (ADD_SPEND and the trash/history
    // sub-screens) are not pushed here — they each have exactly one valid parent already.
    val backStack = rememberSaveable(
        saver = listSaver(
            save = { it.map(ActiveView::name) },
            restore = { it.map(ActiveView::valueOf).toMutableStateList() }
        )
    ) { mutableStateListOf(ActiveView.DASHBOARD) }
    val goToMajor: (ActiveView) -> Unit = { view ->
        if (view == ActiveView.DASHBOARD) {
            backStack.clear()
            backStack.add(ActiveView.DASHBOARD)
        } else if (backStack.lastOrNull() != view) {
            // Remove previous occurrence of this view to keep the stack flat and unique.
            // This prevents "too much back" by ensuring a visit to a screen only appears once.
            backStack.removeAll { it == view }
            backStack.add(view)
            // Safety cap
            if (backStack.size > 15) backStack.removeAt(0)
        }
        activeView = view
    }
    val goBackMajor: () -> Unit = {
        if (backStack.size > 1) {
            backStack.removeAt(backStack.lastIndex)
            activeView = backStack.last()
        }
    }
    // Bumped when the History/Dues tab is tapped while already on that screen: it scrolls to the top.
    var historyScrollToTop by remember { mutableIntStateOf(0) }
    var duesScrollToTop by remember { mutableIntStateOf(0) }
    val onDuesTab: () -> Unit = {
        if (activeView == ActiveView.LEND_BORROW) duesScrollToTop++
        goToMajor(ActiveView.LEND_BORROW)
    }
    val onHistoryTab: () -> Unit = {
        if (activeView == ActiveView.HISTORY) historyScrollToTop++
        historySearchQuery = ""
        historyCategoryFilter = "All"
        historyTimeFilter = TimeFilter.ALL
        historyDateRangeOverride = null
        goToMajor(ActiveView.HISTORY)
    }

    val allSpends by viewModel.allSpendsFlow.collectAsStateWithLifecycle()

    // In-app counterpart of the "Wrapped is ready" notification: a card on the Dashboard on days
    // 1..WRAPPED_BANNER_DAYS until the user has opened last month's Wrapped (from the card, the
    // notification or Settings) or dismissed it. It does not depend on notification permission.
    // `wrappedSeen` is null until DataStore has loaded, so the card never flashes in and out.
    val recapPreferences = remember { RecapPreferences(context) }
    val wrappedSeen by recapPreferences.wrappedSeen.collectAsStateWithLifecycle(initialValue = null)
    val signedInUid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
    // derivedStateOf rather than remember(allSpends, …): the state is then read where the banner is
    // used (the Dashboard branch), so a new spend does not recompose all of MainContainer.
    val wrappedBanner by remember(signedInUid) {
        derivedStateOf<WrappedBannerInfo?> {
            val seen = wrappedSeen ?: return@derivedStateOf null
            val now = System.currentTimeMillis()
            val (year, month) = SpendRecap.bannerWrappedMonth(now) ?: return@derivedStateOf null
            if (seen == "$signedInUid:${SpendRecap.monthKey(year, month)}") return@derivedStateOf null
            val wrapped = SpendRecap.monthly(allSpends, year, month, now)
            if (wrapped.isEmpty) null else WrappedBannerInfo(year, month, wrapped.total)
        }
    }
    // Only the card's own month is ever recorded: opening another month's Wrapped from Settings
    // must not count as having seen the one the card is offering.
    val markWrappedSeen: (String?) -> Unit = { openedKey ->
        val bannerMonth = SpendRecap.bannerWrappedMonth(System.currentTimeMillis())
        val bannerKey = bannerMonth?.let { SpendRecap.monthKey(it.first, it.second) }
        if (bannerKey != null && bannerKey == openedKey) {
            scope.launch { recapPreferences.setWrappedSeen("$signedInUid:$bannerKey") }
        }
    }

    // Flows that are collected here but only *read* inside one screen's branch are deliberately
    // left at this level: each `by` delegate is read where it is used (a nested composable
    // lambda), so it does not recompose MainContainer, and collecting it here keeps it warm.
    //  - uiState / currentMonthSpent: the Dashboard branch is not composed while the start-up
    //    skeleton shows, so collecting them there would subscribe for the first time when the
    //    skeleton ends and flash an empty SpendingAnalytics() / 0.0 budget.
    //  - deletedHistory / updatedHistory: Dues shows their count on its history button, which
    //    would flash 0 on its first visit.
    // Flows read by only one screen and with no such flash are collected in that branch below
    // (selectedFilter, customDateRange, recurringBills, the note recycle bin).
    val analyticsState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentMonthSpent by viewModel.currentMonthSpent.collectAsStateWithLifecycle()
    val aiResult by viewModel.aiResult.collectAsStateWithLifecycle()
    // Kept warm here (not inside the assistant sheet): on a first open the sheet would show an
    // empty chat, and chatClearedAt's initial 0 would briefly show cleared messages. Read only
    // inside AiHistoryAssistantHost, so a new message does not recompose MainContainer.
    val chatHistoryState = viewModel.chatHistory.collectAsStateWithLifecycle()
    val chatClearedAtState = viewModel.chatClearedAt.collectAsStateWithLifecycle()
    val deletedHistory by viewModel.deletedHistory.collectAsStateWithLifecycle()
    val updatedHistory by viewModel.updatedHistory.collectAsStateWithLifecycle()

    // Derived spend lists. derivedStateOf (instead of remember(allSpends) { … }) memoizes them
    // just the same — no new list instance per recomposition, so screens can still skip — but the
    // state is read in the branch that uses it rather than here, so a spend change does not
    // recompose all of MainContainer.
    val nonLendBorrowSpends by remember {
        derivedStateOf { allSpends.filter { it.purpose != "Lending" && it.purpose != "Borrowing" } }
    }
    val recentSpends by remember {
        derivedStateOf { nonLendBorrowSpends.take(5) }
    }

    // Split trash/update history so the lend/borrow screen and the main-history trash each
    // show only their own records (SpendHistory carries the purpose used for lend/borrow).
    // Whether the assistant has any Lending/Borrowing to be asked about (it hides those suggestions otherwise).
    val hasDues by remember { derivedStateOf { allSpends.any { it.purpose == "Lending" || it.purpose == "Borrowing" } } }
    val lendBorrowDeleted by remember { derivedStateOf { deletedHistory.filter { it.purpose == "Lending" || it.purpose == "Borrowing" } } }
    val lendBorrowUpdated by remember { derivedStateOf { updatedHistory.filter { it.purpose == "Lending" || it.purpose == "Borrowing" } } }
    val regularDeleted by remember { derivedStateOf { deletedHistory.filter { it.purpose != "Lending" && it.purpose != "Borrowing" } } }
    val regularUpdated by remember { derivedStateOf { updatedHistory.filter { it.purpose != "Lending" && it.purpose != "Borrowing" } } }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (aiPrefs.isBiometricEnabled) {
            viewModel.setBiometricAuthenticated(false)
        }
    }

    LaunchedEffect(currentUser, aiPrefs.isBiometricEnabled, isBiometricAuthenticated) {
        if (needsBiometric && !isBiometricAuthenticated) {
            (context as? MainActivity)?.showBiometricPrompt {
                viewModel.setBiometricAuthenticated(true)
            }
        }
    }

    // Notification permission prompt, deferred until after animations, the 15s settle window,
    // and Privacy Policy acceptance.
    LaunchedEffect(currentUser, aiPrefs.hasAcceptedPrivacyPolicy, startupPromptsReady, isIntroAnimationShowing) {
        if (currentUser != null && aiPrefs.hasAcceptedPrivacyPolicy && startupPromptsReady && !isIntroAnimationShowing) {
            delay(500) // slight delay so it doesn't overlap jarringly
            (context as? MainActivity)?.checkNotificationPermission()
        }
    }

    // One-time offer to turn on app lock, shown once after sign-in (like Google Pay's
    // first-run security prompt). Only for signed-in users who haven't already enabled it
    // and haven't been asked before, and only on devices that can actually authenticate.
    // The delay lets DataStore emit the real prefs first, and asking it in SETTINGS
    // makes it less intrusive at startup.
    var showEnableBiometricPrompt by remember { mutableStateOf(false) }
    LaunchedEffect(
        currentUser,
        aiPrefs.isBiometricEnabled,
        aiPrefs.hasPromptedBiometric,
        pendingUpdate,
        activeView,
        startupPromptsReady,
        isIntroAnimationShowing
    ) {
        if (currentUser != null && !aiPrefs.isBiometricEnabled &&
            !aiPrefs.hasPromptedBiometric && pendingUpdate == null &&
            startupPromptsReady && !isIntroAnimationShowing &&
            activeView == ActiveView.SETTINGS &&
            (context as? MainActivity)?.canAuthenticate() == true
        ) {
            delay(800)
            showEnableBiometricPrompt = true
        } else {
            showEnableBiometricPrompt = false
        }
    }

    val aiInputSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    val aiConfirmationSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val aiHistorySheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    val billTrackingSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // Kept here although only the Dashboard reads it: it is the subscriber that keeps
    // viewModel.recurringBills warm, whose .value the ViewModel snapshots (askAiAboutHistory,
    // resetMatchingBillNotificationIfAny), and it would otherwise flash in after the skeleton.
    val upcomingBills by viewModel.upcomingBills.collectAsStateWithLifecycle()
    // Kept here although only the Notes branch reads them: askAiAboutHistory and
    // logNoteAsTransaction snapshot notes.value / noteEntries.value, which go stale (or stay
    // empty) when nothing subscribes to them.
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val noteEntries by viewModel.noteEntries.collectAsStateWithLifecycle()

    LaunchedEffect(intent) {
        if (intent?.hasExtra("BILL_UUID") == true) {
            if (com.alpha.spendtracker.BuildConfig.DEBUG) android.util.Log.d("MainActivity", "Processing bill notification: ${intent.getStringExtra("BILL_UUID")}")
            val billName = intent.getStringExtra("BILL_NAME") ?: ""
            val billApp = intent.getStringExtra("BILL_APP") ?: ""
            val billPurpose = intent.getStringExtra("BILL_PURPOSE") ?: ""
            val billCategory = intent.getStringExtra("BILL_CATEGORY") ?: ""
            val billNotes = intent.getStringExtra("BILL_NOTES") ?: ""

            val appPreset = com.alpha.spendtracker.ui.components.APP_PRESETS.find { it.displayName == billApp } ?: com.alpha.spendtracker.ui.components.APP_PRESETS.last()

            prefilledBillSpend = NewSpend(
                preset = appPreset,
                amount = 0.0,
                purpose = billPurpose,
                notes = billNotes,
                customAppName = if (appPreset.id == "other") billApp else "",
                timestamp = System.currentTimeMillis()
            )
            editingSpend = null
            showBillTrackingSheet = true
            
            // Clear extras to avoid re-triggering on rotation/recomposition
            intent.removeExtra("BILL_UUID")
        } else if (intent?.hasExtra(com.alpha.spendtracker.worker.RecapWorker.EXTRA_WRAPPED_MONTH) == true) {
            wrappedMonthKey = intent.getStringExtra(com.alpha.spendtracker.worker.RecapWorker.EXTRA_WRAPPED_MONTH)
            intent.removeExtra(com.alpha.spendtracker.worker.RecapWorker.EXTRA_WRAPPED_MONTH)
        } else if (intent?.hasExtra(com.alpha.spendtracker.worker.RecapWorker.EXTRA_WEEKLY_RECAP_WEEK) == true) {
            weeklyRecapWeekKey = intent.getStringExtra(com.alpha.spendtracker.worker.RecapWorker.EXTRA_WEEKLY_RECAP_WEEK)
            intent.removeExtra(com.alpha.spendtracker.worker.RecapWorker.EXTRA_WEEKLY_RECAP_WEEK)
        } else if (intent != null && AiResultIntent.isPresent(intent)) {
            // Parsed by the widget's overlay before the app was opened — go straight to
            // confirmation. The sheet stays gated behind the app lock below.
            aiProcessingResult = AiResultIntent.read(intent).takeIf { it.isNotEmpty() }
            AiResultIntent.clear(intent)
        } else if (intent?.getBooleanExtra("SHOW_AI_INPUT", false) == true) {
            android.util.Log.d("MainActivity", "Showing AI input via widget.")
            showAiInput = true
            intent.removeExtra("SHOW_AI_INPUT")
        } else if (intent?.getBooleanExtra("SHOW_VOICE_INPUT", false) == true) {
            Log.d("MainActivity", "Showing Voice input via widget.")
            showVoiceInput = true
            intent.removeExtra("SHOW_VOICE_INPUT")
        } else if (intent?.getBooleanExtra("OPEN_ADD_SPEND", false) == true) {
            // The "Add expense" launcher shortcut: straight to the manual form. Return to
            // wherever the app already was (Dashboard on a cold start).
            editingSpend = null
            prefilledBillSpend = null
            spendMorph.onEditorOpened(null, activeView)
            returnTo = when (activeView) {
                ActiveView.ADD_SPEND -> returnTo
                // Detail screens aren't a place to come back to after saving.
                ActiveView.HISTORY_TRASH, ActiveView.LEND_BORROW_HISTORY, ActiveView.NOTES_HISTORY -> ActiveView.DASHBOARD
                else -> activeView
            }
            activeView = ActiveView.ADD_SPEND
            intent.removeExtra("OPEN_ADD_SPEND")
        }
    }

    // Closes the discard dialog. If the underlying sheet was hidden by a user
    // gesture (swipe / scrim tap) before the dialog appeared, re-expand it so
    // we never leave a stale scrim on screen without its sheet.
    val dismissDiscardDialog = {
        showDiscardDialog = false
        discardCallback = null
        scope.launch {
            if (showAiInput && !aiInputSheetState.isVisible) {
                runCatching { aiInputSheetState.show() }
            }
            if (aiProcessingResult != null && !aiConfirmationSheetState.isVisible) {
                runCatching { aiConfirmationSheetState.show() }
            }
            if (showBillTrackingSheet && !billTrackingSheetState.isVisible) {
                runCatching { billTrackingSheetState.show() }
            }
        }
        Unit
    }

    // Handlers for closing sheets with safety
    val dismissAiInput: () -> Unit = {
        // Read at the moment of dismissal; nothing in composition needs this value.
        if (viewModel.isAiProcessing.value) {
            showDiscardDialog = true
            discardCallback = {
                showDiscardDialog = false
                viewModel.cancelAiInput()
                scope.launch {
                    runCatching {
                        if (aiInputSheetState.isVisible) aiInputSheetState.hide()
                    }
                    showAiInput = false
                }
            }
        } else {
            viewModel.cancelAiInput()
            scope.launch {
                runCatching {
                    if (aiInputSheetState.isVisible) aiInputSheetState.hide()
                }
                showAiInput = false
            }
        }
    }

    val dismissAiConfirmation = {
        showDiscardDialog = true
        discardCallback = {
            showDiscardDialog = false
            scope.launch {
                runCatching {
                    if (aiConfirmationSheetState.isVisible) aiConfirmationSheetState.hide()
                }
                aiProcessingResult = null
                viewModel.clearAiResult()
            }
        }
    }

    val dismissBillTracking = {
        showDiscardDialog = true
        discardCallback = {
            showDiscardDialog = false
            scope.launch {
                runCatching {
                    if (billTrackingSheetState.isVisible) billTrackingSheetState.hide()
                }
                showBillTrackingSheet = false
                prefilledBillSpend = null
            }
        }
    }

    LaunchedEffect(intent) {
        (context as? MainActivity)?.handleEmailLink(intent) { msg, type -> showNotification(msg, type) }
    }

    LaunchedEffect(aiResult) {
        aiResult?.let { result ->
            if (showDiscardDialog && showAiInput) {
                viewModel.clearAiResult()
                return@let
            }
            if (result.isSuccess) {
                val extracted = result.getOrNull()
                
                // If biometric is enabled and user is not authenticated, prompt now
                if (aiPrefs.isBiometricEnabled && !isBiometricAuthenticated) {
                    (context as? MainActivity)?.showBiometricPrompt {
                        viewModel.setBiometricAuthenticated(true)
                        // Once authenticated, proceed to show confirmation
                        scope.launch {
                            runCatching {
                                if (aiInputSheetState.isVisible) aiInputSheetState.hide()
                            }
                            aiProcessingResult = extracted
                            showAiInput = false
                        }
                        showNotification("Authenticated! Check AI results.", NotificationType.SUCCESS)
                    }
                } else {
                    // Already authenticated or biometrics disabled
                    scope.launch {
                        runCatching {
                            if (aiInputSheetState.isVisible) aiInputSheetState.hide()
                        }
                        aiProcessingResult = extracted
                        showAiInput = false
                    }
                    showNotification("AI processed input successfully!", NotificationType.SUCCESS)
                }
            } else {
                showNotification(result.exceptionOrNull()?.message ?: "AI Error", NotificationType.ERROR)
                viewModel.clearAiResult()
            }
        }
    }

    val performBack: () -> Unit = {
        if (activeView == ActiveView.ADD_SPEND) {
            editingSpend = null
            prefilledBillSpend = null
            activeView = returnTo
        } else {
            goBackMajor()
        }
    }
    val reduceMotion = rememberReduceMotion()
    // Drives the screen-switch AnimatedContent. Seekable so the back gesture can scrub it: while the
    // finger moves, the screen back leads to slides in behind the current one (predictive back).
    val screenTransitionState = remember { SeekableTransitionState(activeView) }
    val screenTransition = rememberTransition(screenTransitionState, label = "screen-switch")
    LaunchedEffect(activeView) { screenTransitionState.animateTo(activeView) }
    LaunchedEffect(screenTransition.currentState) {
        spendMorph.onScreenSettled(onEditor = screenTransition.currentState == ActiveView.ADD_SPEND)
    }
    // The screen back will land on. Detail screens other than ADD_SPEND are not on the back stack and
    // handle back themselves (their handlers register later and win), so there is nothing to preview.
    val backPreviewTarget: ActiveView? = when {
        activeView == ActiveView.ADD_SPEND -> returnTo
        backStack.size > 1 && backStack.last() == activeView -> backStack[backStack.lastIndex - 1]
        else -> null
    }
    val backGestureScope = rememberCoroutineScope()
    PredictiveBackHandler(enabled = activeView == ActiveView.ADD_SPEND || backStack.size > 1) { progress ->
        // No preview while the previous switch is still animating (the target may still be on screen).
        val target = backPreviewTarget?.takeIf {
            it != screenTransitionState.currentState && screenTransitionState.currentState == activeView
        }
        try {
            progress.collect { event ->
                if (target != null) screenTransitionState.seekTo(event.progress, target)
            }
            performBack()
        } catch (e: CancellationException) {
            // Gesture abandoned: slide the current screen back into place.
            backGestureScope.launch { screenTransitionState.animateTo(activeView) }
            throw e
        }
    }

    // Collapse the "Track Spend" FAB to an icon while scrolling down; expand on scroll up.
    var fabExpanded by remember { mutableStateOf(true) }
    // Hoisted out of the FAB slot so system back and a tap outside can dismiss the speed dial —
    // while it lived inside the slot there was no way to close it except tapping the FAB again.
    var showFabMenu by remember { mutableStateOf(false) }

    // Session-remembered FAB drag offset (resets to 0,0 bottom-right on fresh app launch)
    var fabOffsetX by remember { mutableFloatStateOf(0f) }
    var fabOffsetY by remember { mutableFloatStateOf(0f) }

    // Composed after the navigation handler, so it wins while the speed dial is open (BackHandlers
    // resolve last-registered-first).
    BackHandler(enabled = showFabMenu) { showFabMenu = false }
    val fabScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -1f) fabExpanded = false
                else if (available.y > 1f) fabExpanded = true
                return Offset.Zero
            }
        }
    }

    val windowWidthClass = rememberWindowWidthSizeClass()
    val isCompact = windowWidthClass == WindowWidthSizeClass.COMPACT

    Row(modifier = Modifier.fillMaxSize()) {
        if (!isCompact && activeView != ActiveView.ADD_SPEND) {
            NavigationRail(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Spacer(modifier = Modifier.height(16.dp))
                NavigationRailItem(
                    selected = activeView == ActiveView.DASHBOARD,
                    onClick = { goToMajor(ActiveView.DASHBOARD) },
                    icon = { Icon(AppIcons.Dashboard, contentDescription = stringResource(R.string.dashboard_tab)) },
                    label = { Text(stringResource(R.string.dashboard_tab)) }
                )
                NavigationRailItem(
                    selected = activeView == ActiveView.LEND_BORROW,
                    onClick = onDuesTab,
                    icon = { Icon(Icons.Outlined.Handshake, contentDescription = stringResource(R.string.lend_borrow_tab)) },
                    label = { Text(stringResource(R.string.lend_borrow_tab)) }
                )
                NavigationRailItem(
                    selected = activeView == ActiveView.HISTORY,
                    onClick = onHistoryTab,
                    icon = { Icon(AppIcons.History, contentDescription = stringResource(R.string.history_tab)) },
                    label = { Text(stringResource(R.string.history_tab)) }
                )
                NavigationRailItem(
                    selected = activeView == ActiveView.SETTINGS,
                    onClick = { goToMajor(ActiveView.SETTINGS) },
                    icon = { Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.settings_title)) },
                    label = { Text(stringResource(R.string.settings_title)) }
                )
            }
        }

        ProvidePrivacyMode(enabled = aiPrefs.isPrivacyModeEnabled) {
        Box(modifier = Modifier.weight(1f).fillMaxSize()) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                bottomBar = {
                    if (isCompact && activeView != ActiveView.ADD_SPEND) {
                    CompactNavBar(
                        items = listOf(
                            NavBarItem(
                                icon = AppIcons.Dashboard,
                                label = stringResource(R.string.dashboard_tab),
                                selected = activeView == ActiveView.DASHBOARD,
                                onClick = { goToMajor(ActiveView.DASHBOARD) }
                            ),
                            NavBarItem(
                                icon = Icons.Outlined.Handshake,
                                label = stringResource(R.string.lend_borrow_tab),
                                selected = activeView == ActiveView.LEND_BORROW,
                                onClick = onDuesTab
                            ),
                            NavBarItem(
                                icon = AppIcons.History,
                                label = stringResource(R.string.history_tab),
                                selected = activeView == ActiveView.HISTORY,
                                onClick = onHistoryTab
                            ),
                            NavBarItem(
                                icon = Icons.Outlined.Settings,
                                label = stringResource(R.string.settings_title),
                                selected = activeView == ActiveView.SETTINGS,
                                onClick = { goToMajor(ActiveView.SETTINGS) }
                            )
                        )
                    )
                }
            },
            floatingActionButton = {
                if (activeView == ActiveView.DASHBOARD || activeView == ActiveView.HISTORY || activeView == ActiveView.LEND_BORROW || activeView == ActiveView.SETTINGS) {
                    val configuration = LocalConfiguration.current
                    val density = LocalDensity.current
                    val screenWidthPx = with(density) { configuration.screenWidthDp.dp.toPx() }
                    val screenHeightPx = with(density) { configuration.screenHeightDp.dp.toPx() }

                    val minOffsetX = -screenWidthPx + with(density) { 72.dp.toPx() }
                    val maxOffsetX = 0f
                    val minOffsetY = -screenHeightPx + with(density) { 160.dp.toPx() }
                    val maxOffsetY = with(density) { 20.dp.toPx() }

                    Column(
                        horizontalAlignment = Alignment.End,
                        modifier = Modifier.offset { IntOffset(fabOffsetX.roundToInt(), fabOffsetY.roundToInt()) }
                    ) {
                        val fabItem1Progress by animateFloatAsState(
                            targetValue = if (showFabMenu) 1f else 0f,
                            animationSpec = if (reduceMotion) tween(0) else spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = if (showFabMenu) Spring.StiffnessLow else Spring.StiffnessMedium
                            ),
                            label = "fab_item1_progress"
                        )
                        val fabItem2Progress by animateFloatAsState(
                            targetValue = if (showFabMenu) 1f else 0f,
                            animationSpec = if (reduceMotion) tween(0) else spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = if (showFabMenu) Spring.StiffnessMediumLow else Spring.StiffnessLow
                            ),
                            label = "fab_item2_progress"
                        )
                        val fabItem3Progress by animateFloatAsState(
                            targetValue = if (showFabMenu) 1f else 0f,
                            animationSpec = if (reduceMotion) tween(0) else spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = if (showFabMenu) Spring.StiffnessMedium else Spring.StiffnessVeryLow
                            ),
                            label = "fab_item3_progress"
                        )

                        AnimatedVisibility(
                            visible = showFabMenu,
                            enter = fadeIn(animationSpec = tween(motionDuration(180, reduceMotion))) +
                                scaleIn(initialScale = 0.4f, transformOrigin = TransformOrigin(1f, 1f), animationSpec = tween(motionDuration(180, reduceMotion))),
                            exit = fadeOut(animationSpec = tween(motionDuration(140, reduceMotion))) +
                                scaleOut(targetScale = 0.4f, transformOrigin = TransformOrigin(1f, 1f), animationSpec = tween(motionDuration(140, reduceMotion)))
                        ) {
                            Column(
                                horizontalAlignment = Alignment.End,
                                modifier = Modifier.padding(bottom = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                val fabItem1Interaction = remember { MutableInteractionSource() }
                                val fabItem1PressScale = rememberPressScale(fabItem1Interaction)
                                Surface(
                                    onClick = {
                                        showFabMenu = false
                                        showAiInput = true
                                    },
                                    interactionSource = fabItem1Interaction,
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    shadowElevation = 4.dp,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                                    modifier = Modifier.graphicsLayer {
                                        transformOrigin = TransformOrigin(1f, 1f)
                                        rotationZ = (1f - fabItem1Progress) * -40f
                                        rotationY = (1f - fabItem1Progress) * 55f
                                        translationX = (1f - fabItem1Progress) * -65f
                                        translationY = (1f - fabItem1Progress) * 18f
                                        alpha = fabItem1Progress.coerceIn(0f, 1f)
                                        scaleX = (0.5f + 0.5f * fabItem1Progress) * fabItem1PressScale
                                        scaleY = (0.5f + 0.5f * fabItem1Progress) * fabItem1PressScale
                                        cameraDistance = 14f * this.density
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(AppIcons.Ai, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                        Text(stringResource(R.string.ai_log), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                                    }
                                }

                                val fabItem2Interaction = remember { MutableInteractionSource() }
                                val fabItem2PressScale = rememberPressScale(fabItem2Interaction)
                                Surface(
                                    onClick = {
                                        showFabMenu = false
                                        if (!VoiceInputHelper.isAvailable(context)) {
                                            showNotification("Voice recognition is not available on this device", NotificationType.ERROR)
                                        } else {
                                            val hasPermission = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.RECORD_AUDIO
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (hasPermission) {
                                                showVoiceInput = true
                                            } else {
                                                recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            }
                                        }
                                    },
                                    interactionSource = fabItem2Interaction,
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    shadowElevation = 4.dp,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                                    modifier = Modifier.graphicsLayer {
                                        transformOrigin = TransformOrigin(1f, 1f)
                                        rotationZ = (1f - fabItem2Progress) * -25f
                                        rotationY = (1f - fabItem2Progress) * 35f
                                        translationX = (1f - fabItem2Progress) * -40f
                                        translationY = (1f - fabItem2Progress) * 10f
                                        alpha = fabItem2Progress.coerceIn(0f, 1f)
                                        scaleX = (0.5f + 0.5f * fabItem2Progress) * fabItem2PressScale
                                        scaleY = (0.5f + 0.5f * fabItem2Progress) * fabItem2PressScale
                                        cameraDistance = 14f * this.density
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(Icons.Rounded.Mic, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(18.dp))
                                        Text(stringResource(R.string.voice), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                                    }
                                }

                                val fabItem3Interaction = remember { MutableInteractionSource() }
                                val fabItem3PressScale = rememberPressScale(fabItem3Interaction)
                                Surface(
                                    onClick = {
                                        showFabMenu = false
                                        editingSpend = null
                                        spendMorph.onEditorOpened(null, activeView)
                                        returnTo = activeView
                                        activeView = ActiveView.ADD_SPEND
                                    },
                                    interactionSource = fabItem3Interaction,
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    shadowElevation = 4.dp,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                                    modifier = Modifier.graphicsLayer {
                                        transformOrigin = TransformOrigin(1f, 1f)
                                        rotationZ = (1f - fabItem3Progress) * -12f
                                        rotationY = (1f - fabItem3Progress) * 18f
                                        translationX = (1f - fabItem3Progress) * -18f
                                        translationY = (1f - fabItem3Progress) * 4f
                                        alpha = fabItem3Progress.coerceIn(0f, 1f)
                                        scaleX = (0.5f + 0.5f * fabItem3Progress) * fabItem3PressScale
                                        scaleY = (0.5f + 0.5f * fabItem3Progress) * fabItem3PressScale
                                        cameraDistance = 14f * this.density
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(Icons.Rounded.Edit, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                                        Text(stringResource(R.string.manual), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                                    }
                                }
                            }
                        }

                        val fabRotation by animateFloatAsState(
                            targetValue = if (showFabMenu) 135f else 0f,
                            animationSpec = if (reduceMotion) tween(0) else spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
                            label = "fab_rotation"
                        )
                        val fabBgColor by animateColorAsState(
                            targetValue = if (showFabMenu) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.primary,
                            animationSpec = tween(motionDuration(MotionDuration.SHORT, reduceMotion)),
                            label = "fab_bg_color"
                        )
                        val fabContentColor by animateColorAsState(
                            targetValue = if (showFabMenu) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onPrimary,
                            animationSpec = tween(motionDuration(MotionDuration.SHORT, reduceMotion)),
                            label = "fab_content_color"
                        )
                        val fabCornerRadius by animateDpAsState(
                            targetValue = if (showFabMenu) 28.dp else 16.dp,
                            animationSpec = if (reduceMotion) tween(0) else spring(stiffness = Spring.StiffnessMediumLow),
                            label = "fab_corner_radius"
                        )

                        val haptic = LocalHapticFeedback.current
                        val fabInteractionSource = remember { MutableInteractionSource() }
                        val fabPressScale = rememberPressScale(fabInteractionSource, pressedScale = 0.9f)

                        Surface(
                            onClick = {
                                runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                                showFabMenu = !showFabMenu
                            },
                            interactionSource = fabInteractionSource,
                            shape = RoundedCornerShape(fabCornerRadius),
                            color = fabBgColor,
                            contentColor = fabContentColor,
                            shadowElevation = 4.dp,
                            modifier = Modifier
                                .size(56.dp)
                                .graphicsLayer {
                                    scaleX = fabPressScale
                                    scaleY = fabPressScale
                                }
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        var isDrag = false
                                        val touchSlop = viewConfiguration.touchSlop

                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull { it.id == down.id } ?: break

                                            if (!change.pressed) break

                                            val dragDelta = change.positionChange()
                                            val totalDelta = change.position - down.position

                                            if (!isDrag && totalDelta.getDistance() > touchSlop) {
                                                isDrag = true
                                            }

                                            if (isDrag) {
                                                change.consume()
                                                fabOffsetX = (fabOffsetX + dragDelta.x).coerceIn(minOffsetX, maxOffsetX)
                                                fabOffsetY = (fabOffsetY + dragDelta.y).coerceIn(minOffsetY, maxOffsetY)
                                            }
                                        }
                                    }
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.Add,
                                    contentDescription = if (showFabMenu) "Close tracking menu" else "Track spend",
                                    modifier = Modifier
                                        .size(26.dp)
                                        .graphicsLayer { rotationZ = fabRotation }
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = innerPadding.calculateBottomPadding())
                    .nestedScroll(fabScrollConnection)
            ) {
                // Collected where they are read (this lambda is always composed while signed in).
                val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
                val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()

                val canPullToRefresh = !showAiHistoryAssistant &&
                    !showAiInput &&
                    !showVoiceInput &&
                    !showBillTrackingSheet &&
                    aiProcessingResult == null &&
                    (activeView == ActiveView.DASHBOARD ||
                     activeView == ActiveView.HISTORY ||
                     activeView == ActiveView.LEND_BORROW ||
                     activeView == ActiveView.NOTES ||
                     activeView == ActiveView.RECURRING_BILLS)

                RefreshWrapper(
                    enabled = canPullToRefresh,
                    isRefreshing = isRefreshing,
                    onRefresh = { viewModel.refreshData() }
                ) {
                    val showSkeleton = isLoading && canPullToRefresh
                    AnimatedContent(
                        targetState = showSkeleton,
                        transitionSpec = {
                            fadeIn(tween(motionDuration(MotionDuration.MEDIUM, reduceMotion), easing = MotionEasing)) togetherWith
                                fadeOut(tween(motionDuration(MotionDuration.MEDIUM, reduceMotion), easing = MotionEasing))
                        },
                        label = "loading_skeleton_fade"
                    ) { loading ->
                    if (loading) {
                        com.alpha.spendtracker.ui.components.DashboardSkeleton()
                    } else {
                        // Hosts the edit morph: a log row grows into ADD_SPEND and shrinks back. Its bounds
                        // animation runs on screenTransition, so predictive back scrubs it too.
                        SharedTransitionLayout {
                        val sharedScope = this
                        screenTransition.AnimatedContent(
                    transitionSpec = {
                        if (spendMorph.morphsBetween(initialState, targetState, ActiveView.ADD_SPEND)) {
                            // The row-to-editor pair: a cross-fade, so a slide doesn't fight the morph.
                            spendMorphContentTransform()
                        } else if (reduceMotion) {
                            fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                        } else if (targetState == ActiveView.ADD_SPEND) {
                            // Modal-style vertical rise when opening Add Spend for a new entry.
                            val enter = slideInVertically(
                                animationSpec = tween(420, easing = MotionEasing)
                            ) { fullHeight -> fullHeight / 5 } +
                                fadeIn(tween(320, delayMillis = 40, easing = MotionEasing))
                            val exit = fadeOut(tween(240, easing = MotionEasing))
                            (enter togetherWith exit).using(androidx.compose.animation.SizeTransform(clip = false))
                        } else if (initialState == ActiveView.ADD_SPEND) {
                            // Calm vertical glide back to the underlying screen when closing Add Spend.
                            val enter = fadeIn(tween(320, easing = MotionEasing))
                            val exit = slideOutVertically(
                                animationSpec = tween(360, easing = MotionEasing)
                            ) { fullHeight -> fullHeight / 6 } +
                                fadeOut(tween(240, easing = MotionEasing))
                            (enter togetherWith exit).using(androidx.compose.animation.SizeTransform(clip = false))
                        } else {
                        // Shared-axis style: a smooth slide along X + fade. Direction follows the
                        // enum ordinal so moving "forward" slides in from the right, "back" from
                        // the left.
                        val forward = targetState.ordinal >= initialState.ordinal
                        val slideDur = 420
                        val fadeOutDur = 240
                        val fadeInDur = 340
                        val fadeInDelay = 60
                        val enter = slideInHorizontally(
                            animationSpec = tween(slideDur, easing = MotionEasing)
                        ) { fullWidth ->
                            if (forward) fullWidth / 8 else -fullWidth / 8
                        } + fadeIn(tween(fadeInDur, delayMillis = fadeInDelay, easing = MotionEasing))
                        val exit = slideOutHorizontally(
                            animationSpec = tween(slideDur, easing = MotionEasing)
                        ) { fullWidth ->
                            if (forward) -fullWidth / 8 else fullWidth / 8
                        } + fadeOut(tween(fadeOutDur, easing = MotionEasing))
                        (enter togetherWith exit).using(androidx.compose.animation.SizeTransform(clip = false))
                        }
                    },
                ) { view ->
                    SpendEditMorphProvider(spendMorph, sharedScope, this, screen = view) {
                    when (view) {
                        ActiveView.DASHBOARD -> {
                        // A MutableStateFlow: its current value is there on the first frame.
                        val currentFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
                        DashboardScreen(
                            currentFilter = currentFilter,
                            analytics = analyticsState,
                            recentSpends = recentSpends,
                            upcomingBills = upcomingBills,
                            themePreference = themePreference,
                            onCycleTheme = onCycleTheme,
                            onFilterSelect = viewModel::setFilter,
                            onCustomRangeSelect = viewModel::setCustomRange,
                            onShowNotification = { msg, type -> showNotification(msg, type) },
                            onShowAllClick = {
                                historySearchQuery = ""
                                historyCategoryFilter = "All"
                                historyTimeFilter = TimeFilter.ALL
                                historyDateRangeOverride = null
                                goToMajor(ActiveView.HISTORY)
                            },
                            onAppClick = { appName ->
                                historySearchQuery = appName
                                historyCategoryFilter = "All"
                                historyTimeFilter = TimeFilter.ALL
                                historyDateRangeOverride = null
                                goToMajor(ActiveView.HISTORY)
                            },
                            onLentClick = {
                                goToMajor(ActiveView.LEND_BORROW)
                            },
                            onTransactionsClick = {
                                historySearchQuery = ""
                                historyCategoryFilter = "All"
                                historyTimeFilter = currentFilter
                                historyDateRangeOverride = if (currentFilter == TimeFilter.CUSTOM) analyticsState.dateRange else null
                                goToMajor(ActiveView.HISTORY)
                            },
                            onAiAssistantClick = { showAiHistoryAssistant = true },
                            onNotesClick = { goToMajor(ActiveView.NOTES) },
                            onSettingsClick = { goToMajor(ActiveView.SETTINGS) },
                            onMarkBillPaid = { bill ->
                                triggerSpendSavedCelebration(
                                    title = stringBillPaid,
                                    amountText = "${aiPrefs.defaultCurrency}${formatCurrency(bill.amount)}",
                                    subtitle = bill.name
                                )
                                viewModel.markBillAsPaid(bill)
                            },
                            onRecurringBillsClick = { goToMajor(ActiveView.RECURRING_BILLS) },
                            onEditSpend = { spend ->
                                editingSpend = spend
                                spendMorph.onEditorOpened(spend, activeView)
                                returnTo = activeView
                                activeView = ActiveView.ADD_SPEND
                            },
                            onDeleteSpend = { spend -> deleteSpendWithUndo(spend) },
                            wrappedBanner = if (startupPromptsReady) wrappedBanner else null,
                            currency = aiPrefs.defaultCurrency,
                            monthlyBudget = aiPrefs.monthlyBudget,
                            monthlySpent = currentMonthSpent,
                            onUpdateMonthlyBudget = viewModel::updateMonthlyBudget,
                            onTogglePrivacyMode = { viewModel.updatePrivacyModeEnabled(!aiPrefs.isPrivacyModeEnabled) },
                            onCategoryClick = { category ->
                                historySearchQuery = ""
                                historyCategoryFilter = category
                                historyTimeFilter = currentFilter
                                historyDateRangeOverride = if (currentFilter == TimeFilter.CUSTOM) analyticsState.dateRange else null
                                goToMajor(ActiveView.HISTORY)
                            },
                            onPurposeClick = { purpose ->
                                historySearchQuery = purpose
                                historyCategoryFilter = "All"
                                historyTimeFilter = currentFilter
                                historyDateRangeOverride = if (currentFilter == TimeFilter.CUSTOM) analyticsState.dateRange else null
                                goToMajor(ActiveView.HISTORY)
                            },
                            onTrendBarClick = { point ->
                                val barRange = point.range
                                if (barRange != null) {
                                    historySearchQuery = ""
                                    historyCategoryFilter = "All"
                                    historyTimeFilter = TimeFilter.CUSTOM
                                    historyDateRangeOverride = barRange
                                    goToMajor(ActiveView.HISTORY)
                                }
                            },
                            onWrappedBannerClick = {
                                wrappedBanner?.let { wrappedMonthKey = SpendRecap.monthKey(it.year, it.month) }
                            },
                            onWrappedBannerDismiss = {
                                wrappedBanner?.let { markWrappedSeen(SpendRecap.monthKey(it.year, it.month)) }
                            }
                        )
                        }
                        ActiveView.LEND_BORROW -> LendBorrowScreen(
                            allSpends = allSpends,
                            deletedHistory = lendBorrowDeleted,
                            updatedHistory = lendBorrowUpdated,
                            onEditSpend = { spend ->
                                editingSpend = spend
                                spendMorph.onEditorOpened(spend, activeView)
                                returnTo = activeView
                                activeView = ActiveView.ADD_SPEND
                            },
                            onDeleteSpend = { spend -> deleteSpendWithUndo(spend) },
                            onUpdateSpend = { spend -> viewModel.updateSpend(spend) },
                            onShowHistory = {
                                activeView = ActiveView.LEND_BORROW_HISTORY
                            },
                            monthChoices = duesMonthChoices,
                            scrollToTopSignal = duesScrollToTop
                        )
                        ActiveView.LEND_BORROW_HISTORY -> com.alpha.spendtracker.ui.screens.LendBorrowHistoryScreen(
                            currentSpends = allSpends,
                            deletedHistory = lendBorrowDeleted,
                            updatedHistory = lendBorrowUpdated,
                            onRestoreHistory = { history ->
                                viewModel.restoreSpend(history) { notifyResult(it, "Record restored") }
                            },
                            onPermanentlyDeleteHistory = { history ->
                                viewModel.permanentlyDeleteHistory(history) {
                                    notifyResult(it, "Record deleted permanently", NotificationType.INFO)
                                }
                            },
                            onEmptyTrash = {
                                viewModel.emptyTrash(lendBorrow = true) {
                                    notifyResult(it, "Trash emptied", NotificationType.INFO)
                                }
                            },
                            onClearUpdateHistory = {
                                viewModel.clearUpdateHistory(lendBorrow = true) {
                                    notifyResult(it, "Update history cleared", NotificationType.INFO)
                                }
                            },
                            onBack = {
                                activeView = ActiveView.LEND_BORROW
                            }
                        )
                        ActiveView.HISTORY_TRASH -> TransactionHistoryScreen(
                            title = stringResource(R.string.trash_transaction_history),
                            currentSpends = allSpends,
                            deletedHistory = regularDeleted,
                            updatedHistory = regularUpdated,
                            onRestoreHistory = { history ->
                                viewModel.restoreSpend(history) { notifyResult(it, "Record restored") }
                            },
                            onPermanentlyDeleteHistory = { history ->
                                viewModel.permanentlyDeleteHistory(history) {
                                    notifyResult(it, "Record deleted permanently", NotificationType.INFO)
                                }
                            },
                            onEmptyTrash = {
                                viewModel.emptyTrash(lendBorrow = false) {
                                    notifyResult(it, "Trash emptied", NotificationType.INFO)
                                }
                            },
                            onClearUpdateHistory = {
                                viewModel.clearUpdateHistory(lendBorrow = false) {
                                    notifyResult(it, "Update history cleared", NotificationType.INFO)
                                }
                            },
                            onBack = {
                                activeView = ActiveView.HISTORY
                            }
                        )
                        ActiveView.RECURRING_BILLS -> {
                        // Already warm: upcomingBills (collected at the top) subscribes to it.
                        val recurringBills by viewModel.recurringBills.collectAsStateWithLifecycle()
                        RecurringBillsScreen(
                            bills = recurringBills,
                            suggestions = viewModel.subscriptionSuggestions.collectAsStateWithLifecycle().value,
                            onDismissSuggestion = viewModel::dismissSubscriptionSuggestion,
                            onBack = goBackMajor,
                            onAiAssistantClick = { showAiHistoryAssistant = true },
                            onAddBill = { name, purpose, category, app, amount, day, notes, isCreditCard, cardLast4, untilDate, frequency ->
                                viewModel.addRecurringBill(
                                    name = name,
                                    purpose = purpose,
                                    category = category,
                                    appName = app,
                                    amount = amount,
                                    dayOfMonth = day,
                                    notes = notes,
                                    isCreditCard = isCreditCard,
                                    cardLast4 = cardLast4,
                                    untilDate = untilDate,
                                    frequency = frequency
                                )
                            },
                            onUpdateBill = viewModel::updateRecurringBill,
                            onDeleteBill = { bill ->
                                // Bills have no Recycle Bin; undo re-writes the original with
                                // deleted=false (updateRecurringBill stamps a fresh updatedAt).
                                viewModel.deleteRecurringBill(bill) { result ->
                                    notifyUndoable(result, stringUndoDeleted) {
                                        viewModel.updateRecurringBill(bill.copy(deleted = false)) { notifyUndone(it) }
                                    }
                                }
                            }
                        )
                        }
                        ActiveView.NOTES -> {
                        // The Notes Recycle Bin is only reachable from here: subscribe now so it
                        // opens with its rows instead of flashing its empty state.
                        KeepSubscribed(viewModel.noteDeletedHistory, viewModel.noteUpdatedHistory)
                        NotesScreen(
                            notes = notes,
                            entries = noteEntries,
                            // Prefer the user's default currency symbol; fall back to ₹ when it's
                            // blank or a multi-char code (e.g. "INR") so tiles stay clean.
                            currencySymbol = aiPrefs.defaultCurrency.let { if (it.isBlank() || it.length > 2) "₹" else it },
                            onBack = goBackMajor,
                            onAiAssistantClick = { showAiHistoryAssistant = true },
                            onAddNote = { title, colorIndex, uuid ->
                                viewModel.addNote(title, colorIndex, uuid)
                            },
                            onUpdateNote = viewModel::updateNote,
                            onDeleteNote = { note ->
                                viewModel.deleteNoteUndoable(note) { result ->
                                    notifyUndoable(result, stringUndoDeleted) { history ->
                                        // Same restore as the Notes Recycle Bin — brings the entries back too.
                                        viewModel.restoreNoteHistory(history) { notifyUndone(it) }
                                    }
                                }
                            },
                            onDeleteNotes = { notesToDelete ->
                                viewModel.deleteNotes(notesToDelete) { result ->
                                    result.fold(
                                        onSuccess = { showNotification("Deleted ${notesToDelete.size} notes", NotificationType.SUCCESS) },
                                        onFailure = { showNotification(it.userMessageOrGeneric(), NotificationType.ERROR) }
                                    )
                                }
                            },
                            onAddEntry = viewModel::addNoteEntry,
                            onUpdateEntry = viewModel::updateNoteEntry,
                            onDeleteEntry = viewModel::deleteNoteEntry,
                            onDeleteEntries = { entriesToDelete ->
                                viewModel.deleteNoteEntries(entriesToDelete) { result ->
                                    result.fold(
                                        onSuccess = { showNotification("Deleted ${entriesToDelete.size} entries", NotificationType.SUCCESS) },
                                        onFailure = { showNotification(it.userMessageOrGeneric(), NotificationType.ERROR) }
                                    )
                                }
                            },
                            onMoveEntries = { entriesToMove, targetNoteUuid ->
                                viewModel.moveNoteEntries(entriesToMove, targetNoteUuid) { result ->
                                    result.fold(
                                        onSuccess = {
                                            val targetTitle = notes.find { n -> n.uuid == targetNoteUuid }?.title ?: "note"
                                            showNotification("Moved ${entriesToMove.size} entries to '$targetTitle'", NotificationType.SUCCESS)
                                        },
                                        onFailure = { showNotification(it.userMessageOrGeneric(), NotificationType.ERROR) }
                                    )
                                }
                            },
                            onCopyEntries = { entriesToCopy, targetNoteUuid ->
                                viewModel.copyNoteEntries(entriesToCopy, targetNoteUuid) { result ->
                                    result.fold(
                                        onSuccess = {
                                            val targetTitle = notes.find { n -> n.uuid == targetNoteUuid }?.title ?: "note"
                                            showNotification("Copied ${entriesToCopy.size} entries to '$targetTitle'", NotificationType.SUCCESS)
                                        },
                                        onFailure = { showNotification(it.userMessageOrGeneric(), NotificationType.ERROR) }
                                    )
                                }
                            },
                            onShowHistory = { activeView = ActiveView.NOTES_HISTORY },
                            onLogAsTransaction = { note ->
                                viewModel.logNoteAsTransaction(note, aiPrefs.defaultApp) { result ->
                                    result.fold(
                                        onSuccess = { outcome ->
                                            when (outcome) {
                                                SpendViewModel.LogNoteResult.EMPTY ->
                                                    showNotification("Add an entry with an amount first", NotificationType.INFO)
                                                SpendViewModel.LogNoteResult.CREATED ->
                                                    showNotification("Logged '${note.title}' to transactions", NotificationType.SUCCESS)
                                                SpendViewModel.LogNoteResult.UPDATED ->
                                                    showNotification("Updated '${note.title}' transaction", NotificationType.SUCCESS)
                                            }
                                        },
                                        onFailure = { showNotification(it.userMessageOrGeneric(), NotificationType.ERROR) }
                                    )
                                }
                            },
                            initialNoteUuid = pendingNoteUuid,
                            onInitialNoteConsumed = { pendingNoteUuid = null }
                        )
                        }
                        ActiveView.NOTES_HISTORY -> {
                        val noteDeletedHistory by viewModel.noteDeletedHistory.collectAsStateWithLifecycle()
                        val noteUpdatedHistory by viewModel.noteUpdatedHistory.collectAsStateWithLifecycle()
                        NotesHistoryScreen(
                            deletedHistory = noteDeletedHistory,
                            updatedHistory = noteUpdatedHistory,
                            currencySymbol = aiPrefs.defaultCurrency.let { if (it.isBlank() || it.length > 2) "₹" else it },
                            onRestore = { h ->
                                viewModel.restoreNoteHistory(h) { notifyResult(it, "Restored") }
                            },
                            onPermanentlyDelete = { h ->
                                viewModel.permanentlyDeleteNoteHistory(h) {
                                    notifyResult(it, "Deleted permanently", NotificationType.INFO)
                                }
                            },
                            onEmptyTrash = {
                                viewModel.emptyNoteTrash { notifyResult(it, "Trash emptied", NotificationType.INFO) }
                            },
                            onClearUpdateHistory = {
                                viewModel.clearNoteUpdateHistory {
                                    notifyResult(it, "Update history cleared", NotificationType.INFO)
                                }
                            },
                            onBack = { activeView = ActiveView.NOTES }
                        )
                        }
                        ActiveView.SETTINGS -> {
                            val shareChooserTitle = stringResource(R.string.share_app_chooser)
                            SettingsScreen(
                                themePreference = themePreference,
                                aiPreferences = aiPrefs,
                                onBack = goBackMajor,
                                onCycleTheme = onCycleTheme,
                                onShowNotification = { msg, type -> showNotification(msg, type) },
                                onUpdateAiPreferences = viewModel::updateAiPreferences,
                                onUpdateMonthlyBudget = viewModel::updateMonthlyBudget,
                                onAddCustomApp = viewModel::addCustomApp,
                                onAddCustomCategory = viewModel::addCustomCategory,
                                onRemoveCustomApp = viewModel::removeCustomApp,
                                onRemoveCustomCategory = viewModel::removeCustomCategory,
                                onToggleBiometrics = viewModel::updateBiometricEnabled,
                                onTogglePrivacyMode = viewModel::updatePrivacyModeEnabled,
                                onToggleE2eEncryption = viewModel::updateE2eEncryptionEnabled,
                                onAiAssistantClick = { showAiHistoryAssistant = true },
                                onRecurringBillsClick = { goToMajor(ActiveView.RECURRING_BILLS) },
                                onNotesClick = { goToMajor(ActiveView.NOTES) },
                                onWrappedClick = {
                                    val cal = java.util.Calendar.getInstance()
                                    wrappedMonthKey = com.alpha.spendtracker.data.SpendRecap.monthKey(
                                        cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH)
                                    )
                                },
                                onWeeklyWrappedClick = {
                                    val tz = java.util.TimeZone.getDefault()
                                    weeklyRecapWeekKey = com.alpha.spendtracker.data.SpendRecap.dayKey(
                                        System.currentTimeMillis(), tz
                                    )
                                },
                                onShareApp = {
                                    val sendIntent: Intent = Intent().apply {
                                        action = Intent.ACTION_SEND
                                        putExtra(Intent.EXTRA_TEXT, "Take control of your finances with Spendly! 🚀\n\nDownload the latest version here: https://github.com/saikumar2882/spend-analyzer/releases/latest")
                                        type = "text/plain"
                                    }
                                    val shareIntent = Intent.createChooser(sendIntent, shareChooserTitle)
                                    context.startActivity(shareIntent)
                                },
                            onLogout = {
                                FirebaseAuth.getInstance().signOut()
                                showNotification("Logged out successfully", NotificationType.INFO)
                            }
                        )
                    }
                        ActiveView.HISTORY -> {
                        // A MutableStateFlow: its current value is there on the first frame.
                        val customDateRange by viewModel.customDateRange.collectAsStateWithLifecycle()
                        HistoryScreen(
                            allSpends = nonLendBorrowSpends,
                            initialSearchQuery = historySearchQuery,
                            initialCategoryFilter = historyCategoryFilter,
                            initialTimeFilter = historyTimeFilter,
                            initialDateRange = historyDateRangeOverride ?: customDateRange,
                            monthlyBudget = aiPrefs.monthlyBudget,
                            monthChoices = historyMonthChoices,
                            calendarState = historyCalendarState,
                            onEditSpend = { spend ->
                                editingSpend = spend
                                spendMorph.onEditorOpened(spend, activeView)
                                returnTo = activeView
                                activeView = ActiveView.ADD_SPEND
                            },
                            onDeleteSpend = { spend -> deleteSpendWithUndo(spend) },
                            onShowHistory = { activeView = ActiveView.HISTORY_TRASH },
                            onOpenNote = { noteUuid ->
                                pendingNoteUuid = noteUuid
                                goToMajor(ActiveView.NOTES)
                            },
                            onShowNotification = { msg, type -> showNotification(msg, type) },
                            scrollToTopSignal = historyScrollToTop
                        )
                        }
                        // The large end of the edit morph (a no-op for a new log or an edit that no row armed).
                        ActiveView.ADD_SPEND -> {
                        // editingSpend/prefilledBillSpend are cleared the moment the editor closes, so
                        // while it animates out (or shrinks into its row) keep showing what it opened
                        // with — otherwise the title and fields flip to a blank "Log transaction".
                        // A plain holder, not state: it only matters for the frames that are drawn.
                        val exiting = transition.targetState == EnterExitState.PostExit
                        val shown = remember { arrayOf<Any?>(editingSpend, prefilledBillSpend) }
                        if (!exiting) { shown[0] = editingSpend; shown[1] = prefilledBillSpend }
                        Box(Modifier.spendEditorMorph()) { AddSpendScreen(
                            editingSpend = shown[0] as Spend?,
                            prefilledSpend = shown[1] as NewSpend?,
                            userAppOrder = aiPrefs.userAppOrder,
                            userCategoryOrder = aiPrefs.userCategoryOrder,
                            onSaveAppOrder = { order -> viewModel.updateAppOrder(order) },
                            onSaveCategoryOrder = { order -> viewModel.updateCategoryOrder(order) },
                            onResetAppOrder = { viewModel.updateAppOrder(emptyList()) },
                            onResetCategoryOrder = { viewModel.updateCategoryOrder(emptyList()) },
                            customPresets = aiPrefs.customPresets,
                            onAddCustomApp = viewModel::addCustomApp,
                            onAddCustomCategory = viewModel::addCustomCategory,
                            onRemoveCustomApp = viewModel::removeCustomApp,
                            onRemoveCustomCategory = viewModel::removeCustomCategory,
                            onDismiss = {
                                editingSpend = null
                                prefilledBillSpend = null
                                activeView = returnTo
                            },
                            onShowNotification = { msg, type -> showNotification(msg, type) },
                            onSave = { newSpend: NewSpend ->
                                val appName = if (newSpend.preset.id == "other")
                                    newSpend.customAppName.trim() else newSpend.preset.displayName

                                val closeEditorBehindOverlay: () -> Unit = {
                                    scope.launch {
                                        // Let the celebration scrim settle over Add Spend before
                                        // switching underneath, avoiding competing screen transitions.
                                        if (!rootReduceMotion) delay(300)
                                        editingSpend = null
                                        prefilledBillSpend = null
                                        activeView = returnTo
                                    }
                                }

                                val previous = editingSpend
                                if (previous != null) {
                                    viewModel.updateSpend(
                                        previous.copy(
                                            appName = appName,
                                            amount = newSpend.amount,
                                            purpose = newSpend.purpose,
                                            category = newSpend.preset.category,
                                            notes = newSpend.notes,
                                            timestamp = newSpend.timestamp
                                        )
                                    ) { result ->
                                        result.fold(
                                            onSuccess = {
                                                triggerSpendSavedCelebration(
                                                    title = stringUndoUpdated,
                                                    amountText = "${aiPrefs.defaultCurrency}${formatCurrency(newSpend.amount)}",
                                                    subtitle = "$appName · ${newSpend.purpose}",
                                                    onUndo = { viewModel.updateSpend(previous) { notifyUndone(it) } }
                                                )
                                                closeEditorBehindOverlay()
                                            },
                                            onFailure = {
                                                showNotification(it.userMessageOrGeneric(), NotificationType.ERROR)
                                            }
                                        )
                                    }
                                } else {
                                    val newUuid = java.util.UUID.randomUUID().toString()
                                    viewModel.addSpend(
                                        appName = appName,
                                        amount = newSpend.amount,
                                        purpose = newSpend.purpose,
                                        category = newSpend.preset.category,
                                        notes = newSpend.notes,
                                        timestamp = newSpend.timestamp,
                                        uuid = newUuid
                                    ) { result ->
                                        result.fold(
                                            onSuccess = {
                                                triggerSpendSavedCelebration(
                                                    title = stringExpenseLogged,
                                                    amountText = "${aiPrefs.defaultCurrency}${formatCurrency(newSpend.amount)}",
                                                    subtitle = "$appName · ${newSpend.purpose}",
                                                    onUndo = { viewModel.undoAddSpend(newUuid) { notifyUndone(it) } }
                                                )
                                                closeEditorBehindOverlay()
                                            },
                                            onFailure = {
                                                showNotification(it.userMessageOrGeneric(), NotificationType.ERROR)
                                            }
                                        )
                                    }
                                }
                            }
                        ) }
                        }
                    }
                    } // SpendEditMorphProvider
                }
                } // SharedTransitionLayout
                } // else (not loading)
                } // AnimatedContent (loading_skeleton_fade)
                } // RefreshWrapper
                }

                FabOverlay(visible = showFabMenu, onClick = { showFabMenu = false })

                // Cloud-sync trouble is a standing condition, not a moment, so it gets a
                // persistent bar rather than a 3-second toast. Deliberately non-alarming: the
                // user's data is safe locally, it just isn't mirrored yet.
                val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
                SyncDegradedOverlay(
                    visible = syncStatus.isDegraded && startupPromptsReady && !isIntroAnimationShowing,
                    status = syncStatus,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )

                if (!isIntroAnimationShowing) {
                    AppNotificationHost(
                        notification = currentNotification,
                        onDismiss = ::dismissNotification,
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                }

                val isAiProcessing by viewModel.isAiProcessing.collectAsStateWithLifecycle()
                SaveCelebrationOverlay(triggerKey = celebrationKey)
                SpendSavedOverlay(
                    event = activeSpendSavedEvent,
                    onDismiss = { activeSpendSavedEvent = null }
                )
                AiAnalyzingOverlay(
                    visible = isAiProcessing && !showAiInput,
                    onCancel = { viewModel.cancelAiInput() }
                )
            }
        }
        } // ProvidePrivacyMode
    }

        // AI Sheets
        if (showAiInput) {
            AiInputBottomSheet(
                sheetState = aiInputSheetState,
                remainingRequests = AiTransactionProcessor.DAILY_LIMIT - aiPrefs.dailyUsageCount,
                onProcess = { viewModel.processAiInput(it) },
                onDismiss = dismissAiInput
            )
        }

        if (showVoiceInput) {
            ModalBottomSheet(
                onDismissRequest = { showVoiceInput = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                dragHandle = { BottomSheetDefaults.DragHandle() }
            ) {
                VoiceInputOverlay(
                    selectedLanguage = aiPrefs.lastVoiceLanguage,
                    onLanguageChanged = { viewModel.updateVoiceLanguage(it) },
                    onFinalTranscript = { transcript ->
                        showVoiceInput = false
                        if (transcript.isNotBlank()) {
                            viewModel.processAiInput(transcript)
                        }
                    },
                    onDismiss = {
                        showVoiceInput = false
                    }
                )
            }
        }

        val currentAiConfirmationResult = aiProcessingResult
        // ModalBottomSheet renders in its own window, so it would float *above* LockedOverlay
        // and leak the parsed amount to whoever picked the phone up. Hold it until unlocked.
        if (currentAiConfirmationResult != null && (!needsBiometric || isBiometricAuthenticated)) {
            ModalBottomSheet(
                onDismissRequest = dismissAiConfirmation,
                sheetState = aiConfirmationSheetState,
                dragHandle = { BottomSheetDefaults.DragHandle() }
            ) {
                val aiCurrency = aiPrefs.defaultCurrency.let { if (it.isBlank() || it.length > 2) "₹" else it }
                val finishAiConfirmation: () -> Unit = {
                    scope.launch {
                        runCatching {
                            if (aiConfirmationSheetState.isVisible) aiConfirmationSheetState.hide()
                        }
                        aiProcessingResult = null
                        viewModel.clearAiResult()
                    }
                }
                if (currentAiConfirmationResult.size == 1) {
                    AiConfirmationScreen(
                        extractedData = currentAiConfirmationResult.first(),
                        defaultApp = aiPrefs.defaultApp,
                        defaultPurpose = aiPrefs.defaultPurpose,
                        currencySymbol = aiCurrency,
                        customPresets = aiPrefs.customPresets,
                        onAddCustomApp = viewModel::addCustomApp,
                        onAddCustomCategory = viewModel::addCustomCategory,
                        onShowNotification = { msg, type -> showNotification(msg, type) },
                        onLearnCorrection = viewModel::learnAiCorrection,
                        onConfirm = { newSpend ->
                            val newUuid = java.util.UUID.randomUUID().toString()
                            viewModel.addSpend(
                                appName = if (newSpend.preset.id == "other") newSpend.customAppName else newSpend.preset.displayName,
                                amount = newSpend.amount,
                                purpose = newSpend.purpose,
                                category = newSpend.preset.category,
                                notes = newSpend.notes,
                                timestamp = newSpend.timestamp,
                                uuid = newUuid
                            ) { result ->
                                val resolvedApp = if (newSpend.preset.id == "other") newSpend.customAppName else newSpend.preset.displayName
                                result.fold(
                                    onSuccess = {
                                        triggerSpendSavedCelebration(
                                            title = stringExpenseLogged,
                                            amountText = "${aiCurrency}${formatCurrency(newSpend.amount)}",
                                            subtitle = "$resolvedApp · ${newSpend.purpose}",
                                            onUndo = { viewModel.undoAddSpend(newUuid) { notifyUndone(it) } }
                                        )
                                    },
                                    onFailure = {
                                        showNotification(it.userMessageOrGeneric(), NotificationType.ERROR)
                                    }
                                )
                            }
                            finishAiConfirmation()
                        },
                        onCancel = dismissAiConfirmation
                    )
                } else {
                    // One sentence, several expenses: list every log that will be saved.
                    AiBatchConfirmationScreen(
                        extracted = currentAiConfirmationResult,
                        defaultApp = aiPrefs.defaultApp,
                        defaultPurpose = aiPrefs.defaultPurpose,
                        currencySymbol = aiCurrency,
                        customPresets = aiPrefs.customPresets,
                        onAddCustomApp = viewModel::addCustomApp,
                        onAddCustomCategory = viewModel::addCustomCategory,
                        onShowNotification = { msg, type -> showNotification(msg, type) },
                        onLearnCorrection = viewModel::learnAiCorrection,
                        onConfirm = { newSpends ->
                            val drafts = newSpends.map { it.toDraft(java.util.UUID.randomUUID().toString()) }
                            viewModel.addSpends(drafts) { result ->
                                result.fold(
                                    onSuccess = { savedUuids ->
                                        val totalBatch = drafts.sumOf { it.amount }
                                        val summaryTitle = resources.getQuantityString(R.plurals.undo_saved_many, drafts.size, drafts.size)
                                        triggerSpendSavedCelebration(
                                            title = summaryTitle,
                                            amountText = "${aiCurrency}${formatCurrency(totalBatch)}",
                                            subtitle = stringExpenseLogged,
                                            onUndo = { viewModel.undoAddSpends(savedUuids) { notifyUndone(it) } }
                                        )
                                    },
                                    onFailure = {
                                        showNotification(it.userMessageOrGeneric(), NotificationType.ERROR)
                                    }
                                )
                            }
                            finishAiConfirmation()
                        },
                        onCancel = dismissAiConfirmation
                    )
                }
            }
        }

        val wrappedMonth = com.alpha.spendtracker.data.SpendRecap.parseMonthKey(wrappedMonthKey)
        // Same lock gate as the AI confirmation sheet: a ModalBottomSheet floats above LockedOverlay.
        if (wrappedMonth != null && (!needsBiometric || isBiometricAuthenticated)) {
            val wrappedSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            // The sheet is only composed once the app lock is open, so "seen" means actually seen.
            LaunchedEffect(wrappedMonthKey) { markWrappedSeen(wrappedMonthKey) }
            com.alpha.spendtracker.ui.components.WrappedSheet(
                spends = allSpends,
                initialYear = wrappedMonth.first,
                initialMonth = wrappedMonth.second,
                currency = aiPrefs.defaultCurrency,
                sheetState = wrappedSheetState,
                onDismiss = { wrappedMonthKey = null }
            )
        }

        if (weeklyRecapWeekKey != null && (!needsBiometric || isBiometricAuthenticated)) {
            val weeklySheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            com.alpha.spendtracker.ui.components.WeeklyWrappedSheet(
                spends = allSpends,
                initialWeekKey = weeklyRecapWeekKey!!,
                currency = aiPrefs.defaultCurrency,
                sheetState = weeklySheetState,
                onDismiss = { weeklyRecapWeekKey = null }
            )
        }

        val currentBillToTrack = prefilledBillSpend
        if (showBillTrackingSheet && currentBillToTrack != null) {
            BillTrackingBottomSheet(
                show = showBillTrackingSheet,
                sheetState = billTrackingSheetState,
                prefilledSpend = currentBillToTrack,
                onConfirm = { newSpend ->
                    viewModel.addSpend(
                        appName = if (newSpend.preset.id == "other") newSpend.customAppName else newSpend.preset.displayName,
                        amount = newSpend.amount,
                        purpose = newSpend.purpose,
                        category = newSpend.preset.category,
                        notes = newSpend.notes,
                        timestamp = newSpend.timestamp
                    ) { notifyResult(it, "Bill payment logged!") }
                    scope.launch {
                        runCatching {
                            if (billTrackingSheetState.isVisible) billTrackingSheetState.hide()
                        }
                        showBillTrackingSheet = false
                        prefilledBillSpend = null
                    }
                },
                onCancel = dismissBillTracking,
                onDismissRequest = dismissBillTracking
            )
        }

        if (showAiHistoryAssistant) {
            AiHistoryAssistantHost(
                viewModel = viewModel,
                messages = chatHistoryState,
                clearedAt = chatClearedAtState,
                hasDues = { hasDues },
                onDismiss = { showAiHistoryAssistant = false },
                sheetState = aiHistorySheetState
            )
        }

        // Discard Dialog
        if (showDiscardDialog) {
            AlertDialog(
                onDismissRequest = dismissDiscardDialog,
                title = { Text("Discard Spend?") },
                text = { Text("Are you sure you want to discard this spend? Your input will not be saved.") },
                confirmButton = {
                    TextButton(
                        onClick = { discardCallback?.invoke() },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) { Text("Discard") }
                },
                dismissButton = {
                    TextButton(onClick = dismissDiscardDialog) { Text("Cancel") }
                }
            )
        }

        // Post-login mandatory Privacy Policy & Cloud Encryption Opt-In / Opt-Out consent.
        // Waits until intro animations finish and the calm 15s settle delay has elapsed.
        if (currentUser != null && !aiPrefs.hasAcceptedPrivacyPolicy && pendingUpdate == null && startupPromptsReady && !isIntroAnimationShowing) {
            PrivacyPolicyDialog(
                isE2eEncryptionEnabled = aiPrefs.isE2eEncryptionEnabled,
                onToggleE2eEncryption = { optIn ->
                    viewModel.updateE2eEncryptionEnabled(optIn)
                },
                onDismiss = {},
                isLoginFlow = true,
                onAcceptAndContinue = { optInE2e ->
                    viewModel.updateE2eEncryptionEnabled(optInE2e)
                    viewModel.setPrivacyPolicyAccepted(true)
                }
            )
        }

        // First-run "enable app lock" offer (see the trigger effect above).
        if (showEnableBiometricPrompt) {
            AlertDialog(
                onDismissRequest = {
                    // Treat an outside tap / back as "Not now" — one-time offer, so record it.
                    viewModel.setBiometricPrompted()
                    showEnableBiometricPrompt = false
                },
                icon = { Icon(Icons.Rounded.Fingerprint, contentDescription = null) },
                title = { Text(stringResource(R.string.app_lock_title)) },
                text = {
                    Text(stringResource(R.string.biometric_subtitle))
                },
                confirmButton = {
                    Button(onClick = {
                        showEnableBiometricPrompt = false
                        viewModel.setBiometricPrompted()
                        // Verify once before turning the lock on, and mark this session
                        // authenticated so the lock overlay doesn't immediately re-prompt.
                        (context as? MainActivity)?.showBiometricPrompt {
                            viewModel.setBiometricAuthenticated(true)
                            viewModel.updateBiometricEnabled(true)
                            showNotification("App lock enabled", NotificationType.SUCCESS)
                        }
                    }) { Text(stringResource(R.string.apply)) }
                },
                dismissButton = {
                    TextButton(onClick = {
                        viewModel.setBiometricPrompted()
                        showEnableBiometricPrompt = false
                    }) { Text(stringResource(R.string.cancel)) }
                }
            )
        }

        if (cameFromAuth) {
            WelcomeReveal(
                name = welcomeName,
                onFinished = { cameFromAuth = false }
            )
        } else if (!launchRevealPlayed) {
            if (needsBiometric && !isBiometricAuthenticated) {
                // Don't compete with the system biometric prompt on cold start.
                LaunchedEffect(Unit) { launchRevealPlayed = true }
            } else {
                AppLaunchReveal(onFinished = { launchRevealPlayed = true })
            }
        }

        if (needsBiometric && !isBiometricAuthenticated) {
            LockedOverlay {
                (context as? MainActivity)?.showBiometricPrompt {
                    viewModel.setBiometricAuthenticated(true)
                }
            }
        }
    }

/**
 * "Saved on this device" bar shown while the Firestore push is failing.
 *
 * Uses the tertiary container rather than the error colours on purpose: nothing has been lost, so
 * treating it as an error would train people to ignore the real ones.
 */
@Composable
private fun SyncDegradedBar(status: SyncStatus) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        shape = RoundedCornerShape(Radius.sm),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        tonalElevation = 3.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.CloudOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.size(Sizes.iconInline)
            )
            Spacer(modifier = Modifier.width(Spacing.md))
            Text(
                text = status.cloudError?.userMessage ?: "Changes are saved on this device only.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer
            )
        }
    }
}

@Composable
private fun SyncDegradedOverlay(visible: Boolean, status: SyncStatus, modifier: Modifier = Modifier) {
    val reduceMotion = rememberReduceMotion()
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(tween(motionDuration(MotionDuration.SHORT, reduceMotion))) +
            fadeIn(tween(motionDuration(MotionDuration.SHORT, reduceMotion))),
        exit = shrinkVertically(tween(motionDuration(MotionDuration.SHORT, reduceMotion))) +
            fadeOut(tween(motionDuration(MotionDuration.SHORT, reduceMotion))),
        modifier = modifier
    ) {
        SyncDegradedBar(status)
    }
}

/**
 * The history assistant sheet, with its state read here rather than in MainContainer: a new chat
 * message or status change while the sheet is open recomposes only this, not the whole app shell.
 * [messages] and [clearedAt] are collected (kept warm) by MainContainer; see the note there.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AiHistoryAssistantHost(
    viewModel: SpendViewModel,
    messages: State<List<ChatMessage>>,
    clearedAt: State<Long>,
    hasDues: () -> Boolean,
    onDismiss: () -> Unit,
    sheetState: SheetState
) {
    // A MutableStateFlow: its current value is there on the first frame.
    val historyStatus by viewModel.historyStatus.collectAsStateWithLifecycle()
    com.alpha.spendtracker.ui.components.AiHistoryAssistantSheet(
        messages = messages.value,
        status = historyStatus,
        onSendMessage = { question, scopeText -> viewModel.askAiAboutHistory(question, scopeText) },
        onDismiss = onDismiss,
        sheetState = sheetState,
        hasDues = hasDues(),
        clearedAt = clearedAt.value,
        onClearChat = viewModel::clearChatHistory
    )
}

/**
 * Subscribes to [flows] without reading them, so a screen opened from the current one finds them
 * already loaded instead of showing their empty initial value for a frame. Reading nothing, it
 * never causes a recomposition.
 */
@Composable
private fun KeepSubscribed(vararg flows: StateFlow<*>) {
    for (flow in flows) flow.collectAsStateWithLifecycle()
}

@Composable
private fun FabOverlay(visible: Boolean, onClick: () -> Unit) {
    val reduceMotion = rememberReduceMotion()
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(motionDuration(MotionDuration.SHORT, reduceMotion))),
        exit = fadeOut(animationSpec = tween(motionDuration(MotionDuration.SHORT, reduceMotion)))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick
                )
        )
    }
}

@Composable
private fun RefreshWrapper(
    enabled: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    content: @Composable () -> Unit
) {
    if (enabled) {
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            content()
        }
    } else {
        Box(modifier = Modifier.fillMaxSize()) {
            content()
        }
    }
}
