package com.alex.remihub

import android.content.pm.PackageManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        initialFitnessTab = fitnessInitialTab(intent)
        if (financeHealthInitialRoute(intent)) financeHealthIntentVersion += 1
        acceptSharedLink(intent)

        setContent {
            RemiHubTheme {
                val authViewModel: AuthViewModel = viewModel()
                val authState by authViewModel.uiState.collectAsState()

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

                        RemiHubApp(
                            availableUpdate = availableUpdate,
                            authenticatedUser = state.user,
                            initialFitnessTab = initialFitnessTab,
                            financeHealthIntentVersion = financeHealthIntentVersion,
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

        requestNotificationPermission()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        initialFitnessTab = fitnessInitialTab(intent)
        if (financeHealthInitialRoute(intent)) financeHealthIntentVersion += 1
        acceptSharedLink(intent)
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
