package com.alpha.spendtracker.ui.screens

import android.util.Base64
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.alpha.spendtracker.R
import com.alpha.spendtracker.ui.components.AuthHeroGraphic
import com.alpha.spendtracker.ui.components.AuthProgressCapsule
import com.alpha.spendtracker.ui.components.AuthStatus
import com.alpha.spendtracker.ui.components.AuthVerificationStatusPill
import com.alpha.spendtracker.ui.components.CascadeIn
import com.alpha.spendtracker.ui.components.LocalAuthIntro
import com.alpha.spendtracker.ui.components.NotificationType
import com.alpha.spendtracker.ui.components.WaitingMailMark
import com.alpha.spendtracker.ui.theme.MotionDuration
import com.alpha.spendtracker.ui.theme.motionDuration
import com.alpha.spendtracker.ui.theme.rememberPressScale
import com.alpha.spendtracker.ui.theme.rememberReduceMotion
import com.alpha.spendtracker.ui.theme.BrandGradientEnd
import com.alpha.spendtracker.ui.theme.BrandGradientMid
import com.alpha.spendtracker.ui.theme.BrandGradientStart
import com.alpha.spendtracker.ui.theme.isAppInDarkTheme
import com.alpha.spendtracker.util.findActivity
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest

private val AuthSwitchEnterEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val AuthSwitchExitEasing = CubicBezierEasing(0.4f, 0f, 0.6f, 1f)

/**
 * Shared branded layout for the auth screens (Sign In / Register): gradient
 * background, living hero graphic, app name + tagline, and content slot. Kept
 * in place by [AuthFlowScreen] so the hero animation never resets while
 * switching between Sign In and Sign Up.
 */
@Composable
fun AuthScaffold(
    title: String,
    subtitle: String,
    isRegister: Boolean = false,
    isBusy: Boolean = false,
    footer: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = isAppInDarkTheme
    val bgModifier = if (isDark) {
        Modifier.background(
            Brush.verticalGradient(
                colors = listOf(
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                    MaterialTheme.colorScheme.background
                )
            )
        )
    } else {
        Modifier.background(MaterialTheme.colorScheme.background)
    }

    // Only the first visit of the session gets the full opening; later visits (switching between
    // Sign In and Register, rotating, signing out) show the screen as it is.
    val intro = LocalAuthIntro.current
    val reduceMotion = rememberReduceMotion()
    val playIntro = remember { !intro.played && !reduceMotion }
    LaunchedEffect(Unit) { intro.markPlayed() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .then(bgModifier)
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(4.dp))

        AuthHeroGraphic(
            playIntro = playIntro,
            isRegister = isRegister,
            isBusy = isBusy
        )

        CascadeIn(step = 2, play = playIntro) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Track. Save. Thrive.",
                style = MaterialTheme.typography.bodyMedium.copy(letterSpacing = 0.5.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        CascadeIn(step = 4, play = playIntro) {
            Spacer(modifier = Modifier.height(22.dp))
            AnimatedContent(
                targetState = title to subtitle,
                transitionSpec = {
                    val dir = if (isRegister) 1 else -1
                    if (reduceMotion) {
                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    } else {
                        (slideInVertically(tween(520, delayMillis = 120, easing = AuthSwitchEnterEasing)) { (it / 5) * dir } +
                            fadeIn(tween(460, delayMillis = 140, easing = AuthSwitchEnterEasing))) togetherWith
                            (slideOutVertically(tween(340, easing = AuthSwitchExitEasing)) { -(it / 5) * dir } +
                                fadeOut(tween(260, easing = AuthSwitchExitEasing))) using
                            SizeTransform(clip = false) { _, _ ->
                                tween(500, easing = AuthSwitchEnterEasing)
                            }
                    }
                },
                label = "auth_heading_switch"
            ) { (heading, sub) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = heading,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        CascadeIn(step = 5, play = playIntro) {
            Spacer(modifier = Modifier.height(24.dp))
            content()
        }

        CascadeIn(step = 6, play = playIntro) {
            Spacer(modifier = Modifier.height(24.dp))
            footer()
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

/**
 * Persistent auth container hosting both Sign In and Sign Up under a single [AuthScaffold] so the
 * hero Lottie, wordmark, and ambient backdrop stay continuous while the form fields perform a
 * crisp directional shared-axis transition.
 */
@Composable
fun AuthFlowScreen(
    showRegister: Boolean,
    authEmail: String,
    onEmailChange: (String) -> Unit,
    onShowRegisterChange: (Boolean) -> Unit,
    onLoginSuccess: () -> Unit,
    onShowNotification: (String, NotificationType) -> Unit,
    onAuthFlowStart: () -> Unit,
    onAuthFlowFinished: () -> Unit
) {
    val reduceMotion = rememberReduceMotion()
    var authStatus by remember { mutableStateOf<AuthStatus>(AuthStatus.Idle) }

    AuthScaffold(
        title = stringResource(if (showRegister) R.string.register_title else R.string.login_title),
        subtitle = stringResource(if (showRegister) R.string.register_subtitle else R.string.login_subtitle),
        isRegister = showRegister,
        isBusy = authStatus.isBusy,
        footer = {}
    ) {
        AnimatedContent(
            targetState = showRegister,
            modifier = Modifier
                .fillMaxWidth()
                .clipToBounds(),
            transitionSpec = {
                val dir = if (targetState) 1 else -1
                if (reduceMotion) {
                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                } else {
                    val enterSpec = tween<IntOffset>(580, delayMillis = 110, easing = AuthSwitchEnterEasing)
                    val exitSpec = tween<IntOffset>(380, easing = AuthSwitchExitEasing)
                    (slideInHorizontally(enterSpec) { (it / 7) * dir } +
                        fadeIn(tween(500, delayMillis = 150, easing = AuthSwitchEnterEasing)) +
                        scaleIn(
                            initialScale = 0.98f,
                            animationSpec = tween(560, delayMillis = 110, easing = AuthSwitchEnterEasing)
                        )) togetherWith
                        (slideOutHorizontally(exitSpec) { -(it / 7) * dir } +
                            fadeOut(tween(280, easing = AuthSwitchExitEasing)) +
                            scaleOut(
                                targetScale = 0.98f,
                                animationSpec = tween(360, easing = AuthSwitchExitEasing)
                            )) using
                        SizeTransform(clip = false) { _, _ ->
                            tween(620, easing = AuthSwitchEnterEasing)
                        }
                }
            },
            label = "auth_form_switch"
        ) { registerShowing ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (registerShowing) {
                    RegisterFormContent(
                        initialEmail = authEmail,
                        onEmailChange = onEmailChange,
                        onLoginSuccess = onLoginSuccess,
                        onShowNotification = onShowNotification,
                        onRegisteringStart = onAuthFlowStart,
                        onRegisteringFinished = onAuthFlowFinished,
                        onBusyStatusChange = { authStatus = it },
                        onNavigateToSignIn = {
                            authStatus = AuthStatus.Idle
                            onShowRegisterChange(false)
                        }
                    )
                } else {
                    LoginFormContent(
                        initialEmail = authEmail,
                        onEmailChange = onEmailChange,
                        onLoginSuccess = onLoginSuccess,
                        onShowNotification = onShowNotification,
                        onSigningInStart = onAuthFlowStart,
                        onSigningInFinished = onAuthFlowFinished,
                        onBusyStatusChange = { authStatus = it },
                        onNavigateToRegister = { emailValue ->
                            authStatus = AuthStatus.Idle
                            onEmailChange(emailValue)
                            onShowRegisterChange(true)
                        }
                    )
                }
            }
        }
    }
}

/**
 * The sign-in / register actions, or an animated [AuthProgressCapsule] while a request or
 * verification check is in flight. The swap is animated and resizes smoothly without jumping.
 */
@Composable
fun AuthActions(
    status: AuthStatus,
    content: @Composable ColumnScope.() -> Unit
) {
    val reduceMotion = rememberReduceMotion()
    AnimatedContent(
        targetState = status.isBusy,
        modifier = Modifier.fillMaxWidth(),
        transitionSpec = {
            if (reduceMotion) {
                fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            } else {
                (fadeIn(tween(240, delayMillis = 60, easing = FastOutSlowInEasing)) +
                    scaleIn(
                        initialScale = 0.94f,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
                    )) togetherWith
                    (fadeOut(tween(140, easing = FastOutSlowInEasing)) +
                        scaleOut(targetScale = 0.96f, animationSpec = tween(140))) using
                    SizeTransform(clip = false) { _, _ ->
                        tween(motionDuration(MotionDuration.SHORT + 80, false), easing = FastOutSlowInEasing)
                    }
            }
        },
        label = "auth_actions"
    ) { busy ->
        if (busy) {
            AuthProgressCapsule(status = status)
        } else {
            Column(modifier = Modifier.fillMaxWidth(), content = content)
        }
    }
}

/** Softly dims input fields while an auth or verification request is running. */
@Composable
fun rememberAuthFieldAlpha(isBusy: Boolean): Float {
    val reduceMotion = rememberReduceMotion()
    val alpha by animateFloatAsState(
        targetValue = if (isBusy) 0.55f else 1f,
        animationSpec = tween(if (reduceMotion) 0 else MotionDuration.SHORT),
        label = "auth_field_alpha"
    )
    return alpha
}

/** The shared minimal "Continue with Google" button with tactile press feedback. */
@Composable
fun GoogleButton(
    text: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interactionSource, pressedScale = 0.97f)
    TextButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .scale(scale),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.textButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.25f),
            contentColor = MaterialTheme.colorScheme.onSurface
        )
    ) {
        Text(
            text = "G",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

/**
 * Returns a click handler that runs the Credential Manager Google sign-in flow and
 * signs into Firebase. [onSuccess] fires on success; [onError] receives a
 * user-facing message. The missing-Google-account case (common on emulators
 * without Google Play) is surfaced with a clear, actionable message.
 */
@Composable
fun rememberGoogleSignIn(
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
    onStatusChange: (AuthStatus) -> Unit = {}
): () -> Unit {
    val context = LocalContext.current
    val googleServerClientId = stringResource(R.string.default_web_client_id)
    val auth = remember { FirebaseAuth.getInstance() }
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    return {
        scope.launch {
            try {
                onStatusChange(
                    AuthStatus.Working(
                        title = "Connecting with Google...",
                        subtitle = "Choose your Google account"
                    )
                )
                android.util.Log.d("GoogleSignIn", "Starting sign-in flow")

                android.util.Log.d("GoogleSignIn", "Client ID: $googleServerClientId")

                // Use the dedicated button flow so Credential Manager can prompt the user to
                // add a Google account or reauthenticate instead of failing with
                // NoCredentialException (e.g. GMS error 28433 when no account is signed in).
                val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(
                    serverClientId = googleServerClientId
                ).build()

                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(signInWithGoogleOption)
                    .build()

                // Resolve activity again at the time of click to be safe
                val currentActivity = context.findActivity()
                if (currentActivity == null) {
                    android.util.Log.e("GoogleSignIn", "Activity is null")
                    onStatusChange(AuthStatus.Idle)
                    onError("Internal error: Activity not found")
                    return@launch
                }

                val result = credentialManager.getCredential(request = request, context = currentActivity)

                val credential = result.credential
                android.util.Log.d("GoogleSignIn", "Credential received: ${credential.type}")

                if (credential is CustomCredential &&
                    credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    onStatusChange(
                        AuthStatus.Working(
                            title = "Signing you in...",
                            subtitle = "Verifying your Google account"
                        )
                    )
                    val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                    val idToken = googleIdTokenCredential.idToken

                    // No nonce provided to GetSignInWithGoogleOption, so we pass null here
                    val firebaseCredential = GoogleAuthProvider.getCredential(idToken, null)

                    auth.signInWithCredential(firebaseCredential).await()
                    android.util.Log.d("GoogleSignIn", "Firebase sign-in success")
                    onStatusChange(
                        AuthStatus.Success(
                            title = "Signed in!",
                            subtitle = "Opening Spendly..."
                        )
                    )
                    onSuccess()
                } else {
                    android.util.Log.e("GoogleSignIn", "Unexpected credential type: ${credential.type}")
                    onStatusChange(AuthStatus.Idle)
                    onError("Unexpected credential type: ${credential.type}")
                }
            } catch (e: GoogleIdTokenParsingException) {
                android.util.Log.e("GoogleSignIn", "Invalid Google ID token response", e)
                onStatusChange(AuthStatus.Idle)
                onError("Google sign-in returned an invalid response. Please try again.")
            } catch (e: NoCredentialException) {
                android.util.Log.e("GoogleSignIn", "NoCredentialException: ${e.message}")
                onStatusChange(AuthStatus.Idle)
                onError(
                    "No Google account is available on this device. Add a Google account in " +
                        "Settings or ensure Google Play services is up to date."
                )
            } catch (e: GetCredentialException) {
                android.util.Log.e("GoogleSignIn", "GetCredentialException: ${e.message}")
                onStatusChange(AuthStatus.Idle)
                if (e !is GetCredentialCancellationException) {
                    onError("Google sign-in error: ${e.message}")
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                onStatusChange(AuthStatus.Idle)
                throw e
            } catch (e: Exception) {
                android.util.Log.e("GoogleSignIn", "Exception: ${e.message}")
                onStatusChange(AuthStatus.Idle)
                onError("An error occurred: ${e.message}")
            }
        }
    }
}

/**
 * "Verify your email" dialog shared by the sign-in (unverified account) and
 * registration flows. Re-authenticates with [email]/[password] to check the
 * latest verification status and to resend the verification email.
 * [onVerified] fires once the email is confirmed verified; [onDismiss] closes it.
 */
@Composable
fun EmailVerificationDialog(
    email: String,
    password: String,
    onVerified: () -> Unit,
    onDismiss: () -> Unit
) {
    val auth = remember { FirebaseAuth.getInstance() }
    var isVerifying by remember { mutableStateOf(false) }
    var isResending by remember { mutableStateOf(false) }
    var isVerifiedSuccess by remember { mutableStateOf(false) }
    var verificationError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(isVerifiedSuccess) {
        if (!isVerifiedSuccess) return@LaunchedEffect
        delay(1050L)
        onVerified()
    }

    AlertDialog(
        onDismissRequest = {
            if (!isVerifying && !isResending && !isVerifiedSuccess) onDismiss()
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        iconContentColor = MaterialTheme.colorScheme.primary,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        icon = { WaitingMailMark(verified = isVerifiedSuccess, size = 128.dp) },
        title = {
            Text(
                text = if (isVerifiedSuccess) "Email verified!" else "Verify your email",
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (isVerifiedSuccess) {
                    Text(
                        "You're all set. Signing you into Spendly...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                } else {
                    Text(
                        "We've sent a verification link to:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        email,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        "Open the email and click the verification link. Then come back and tap \"I've Verified\" to sign in.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    if (verificationError != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            verificationError!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center
                        )
                    }

                    if (isVerifying || isResending) {
                        Spacer(modifier = Modifier.height(16.dp))
                        AuthVerificationStatusPill(
                            message = if (isVerifying) {
                                "Checking verification status..."
                            } else {
                                "Sending new verification link..."
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (!isVerifiedSuccess) {
                Button(
                    onClick = {
                        isVerifying = true
                        verificationError = null
                        auth.signInWithEmailAndPassword(email, password)
                            .addOnCompleteListener { signInTask ->
                                if (!signInTask.isSuccessful) {
                                    isVerifying = false
                                    verificationError = "Sign-in failed: ${signInTask.exception?.message}"
                                    return@addOnCompleteListener
                                }
                                auth.currentUser?.reload()?.addOnCompleteListener { reloadTask ->
                                    isVerifying = false
                                    if (!reloadTask.isSuccessful) {
                                        verificationError = "Couldn't refresh status: ${reloadTask.exception?.message}"
                                        return@addOnCompleteListener
                                    }
                                    if (auth.currentUser?.isEmailVerified == true) {
                                        verificationError = null
                                        isVerifiedSuccess = true
                                    } else {
                                        auth.signOut()
                                        verificationError = "Email not yet verified. Please click the link in your inbox first."
                                    }
                                }
                            }
                    },
                    enabled = !isVerifying && !isResending,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) { Text("I've Verified") }
            }
        },
        dismissButton = {
            if (!isVerifiedSuccess) {
                androidx.compose.foundation.layout.Row {
                    TextButton(
                        onClick = {
                            isResending = true
                            verificationError = null
                            auth.signInWithEmailAndPassword(email, password)
                                .addOnCompleteListener { signInTask ->
                                    if (!signInTask.isSuccessful) {
                                        isResending = false
                                        verificationError = "Could not resend: ${signInTask.exception?.message}"
                                        return@addOnCompleteListener
                                    }
                                    auth.currentUser?.sendEmailVerification()
                                        ?.addOnCompleteListener { sendTask ->
                                            auth.signOut()
                                            isResending = false
                                            verificationError = if (sendTask.isSuccessful) {
                                                "Verification email resent to $email."
                                            } else {
                                                "Resend failed: ${sendTask.exception?.message}"
                                            }
                                        }
                                }
                        },
                        enabled = !isVerifying && !isResending,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.primary
                        )
                    ) { Text("Resend") }
                    TextButton(
                        onClick = onDismiss,
                        enabled = !isVerifying && !isResending,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) { Text("Cancel") }
                }
            }
        }
    )
}
