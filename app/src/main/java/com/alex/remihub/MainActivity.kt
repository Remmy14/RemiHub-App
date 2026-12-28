package com.alex.remihub

import android.content.pm.PackageManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.alex.remihub.appupdate.AppReleaseInfo
import com.alex.remihub.appupdate.AppUpdateRepository
import com.alex.remihub.auth.AuthUiState
import com.alex.remihub.auth.AuthViewModel
import com.alex.remihub.auth.LoginScreen
import com.alex.remihub.auth.SessionCheckingScreen
import com.alex.remihub.auth.SessionErrorScreen
import com.alex.remihub.christmas.sharedProductUrl
import com.alex.remihub.notifications.NotificationRepository
import com.alex.remihub.notifications.NotificationRouting
import com.alex.remihub.ui.theme.RemiHubTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private var availableUpdate by mutableStateOf<AppReleaseInfo?>(null)
    private var initialFitnessTab by mutableStateOf<String?>(null)
    private var financeHealthIntentVersion by mutableStateOf(0)
    private var sharedChristmasLink by mutableStateOf<String?>(null)
    private var shareVersion by mutableStateOf(0)
    private var intentVersion by mutableStateOf(0)
    private var fitnessIntentHandled = false
    private var financeHealthIntentHandled = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        fitnessIntentHandled = savedInstanceState?.getBoolean("fitness_intent_handled") == true
        financeHealthIntentHandled = savedInstanceState?.getBoolean("finance_health_intent_handled") == true
        if (!fitnessIntentHandled) initialFitnessTab = fitnessInitialTab(intent)
        if (!financeHealthIntentHandled && financeHealthInitialRoute(intent)) financeHealthIntentVersion += 1
        if (savedInstanceState == null) {
            acceptSharedLink(intent)
        } else {
            shareVersion = savedInstanceState.getInt("share_version")
            sharedChristmasLink = savedInstanceState.getString("shared_christmas_link")
        }

        setContent {
            RemiHubTheme {
                val authViewModel: AuthViewModel = viewModel()
                val authState by authViewModel.uiState.collectAsState()
                val access by authViewModel.access.collectAsState()
                DisposableEffect(authViewModel) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) authViewModel.refreshAccess()
                    }
                    lifecycle.addObserver(observer)
                    onDispose { lifecycle.removeObserver(observer) }
                }
                LaunchedEffect(intentVersion) {
                    if (intentVersion > 0) authViewModel.refreshAccess()
                }

                when (val state = authState) {
                    AuthUiState.CheckingSession -> SessionCheckingScreen()

                    is AuthUiState.SignedOut -> LoginScreen(
                        message = state.message,
                        isSigningIn = false,
                        onSignIn = authViewModel::signIn
                    )

                    is AuthUiState.SigningIn -> LoginScreen(
                        message = null,
                        isSigningIn = true,
                        initialEmail = state.email,
                        onSignIn = authViewModel::signIn
                    )

                    is AuthUiState.SessionError -> SessionErrorScreen(
                        message = state.message,
                        onRetry = authViewModel::restoreSession,
                        onSignOut = authViewModel::signOut
                    )

                    is AuthUiState.Authenticated -> {
                        LaunchedEffect(state.user.id) {
                            availableUpdate = withContext(Dispatchers.IO) {
                                NotificationRepository.registerCurrentToken(
                                    applicationContext
                                )
                                AppUpdateRepository.checkForUpdate(
                                    applicationContext
                                )
                            }
                        }

                        key(state.user.id) {
                            RemiHubApp(
                                availableUpdate = availableUpdate,
                                authenticatedUser = state.user,
                                accessReady = access.ready,
                                accessUnavailable = access.unavailable,
                                onRetryAccess = { authViewModel.refreshAccess() },
                                onRequestModule = { route, onAllowed ->
                                    authViewModel.refreshAccess { user ->
                                        onAllowed(user != null && canAccessRoute(user, route))
                                    }
                                },
                                initialFitnessTab = initialFitnessTab,
                                financeHealthIntentVersion = financeHealthIntentVersion,
                                onFitnessIntentConsumed = {
                                    fitnessIntentHandled = true
                                    initialFitnessTab = null
                                },
                                onFinanceHealthIntentConsumed = {
                                    financeHealthIntentHandled = true
                                    financeHealthIntentVersion = 0
                                },
                                sharedChristmasLink = sharedChristmasLink,
                                shareVersion = shareVersion,
                                onShareConsumed = { sharedChristmasLink = null },
                                onSignOut = {
                                    availableUpdate = null
                                    authViewModel.signOut()
                                }
                            )
                        }
                    }
                }
            }
        }

        requestNotificationPermission()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        initialFitnessTab = fitnessInitialTab(intent)
        if (initialFitnessTab != null) fitnessIntentHandled = false
        if (financeHealthInitialRoute(intent)) {
            financeHealthIntentHandled = false
            financeHealthIntentVersion += 1
        }
        acceptSharedLink(intent)
        intentVersion++
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("fitness_intent_handled", fitnessIntentHandled)
        outState.putBoolean("finance_health_intent_handled", financeHealthIntentHandled)
        outState.putInt("share_version", shareVersion)
        outState.putString("shared_christmas_link", sharedChristmasLink)
        super.onSaveInstanceState(outState)
    }

    private fun acceptSharedLink(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND || intent.type != "text/plain") return
        sharedChristmasLink = sharedProductUrl(intent.getStringExtra(Intent.EXTRA_TEXT))
        if (sharedChristmasLink != null) shareVersion++
    }

    private fun fitnessInitialTab(intent: Intent?): String? {
        val explicit = intent?.getStringExtra(NotificationRouting.ExtraFitnessInitialTab)
        if (explicit != null) return explicit
        val extras = intent?.extras ?: return null
        val data = extras.keySet().associateWith { key -> extras.get(key).toString() }
        return NotificationRouting.fitnessInitialTabForPayload(data)
    }

    private fun financeHealthInitialRoute(intent: Intent?): Boolean {
        if (intent?.getBooleanExtra(NotificationRouting.ExtraFinanceHealth, false) == true) return true
        val extras = intent?.extras ?: return false
        val data = extras.keySet().associateWith { key -> extras.get(key).toString() }
        return NotificationRouting.isFinanceHealthPayload(data)
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (
                ContextCompat.checkSelfPermission(
                    this,
                    android.Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
                    1001
                )
            }
        }
    }
}
