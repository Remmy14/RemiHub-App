package com.alex.remihub

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NamedNavArgument
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.navArgument
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Submodule imports
import com.alex.remihub.agent.AgentAccessPolicy
import com.alex.remihub.agent.AgentScreen
import com.alex.remihub.agent.CodexUsageScreen
import com.alex.remihub.agent.CodexHomeQuotaCard
import com.alex.remihub.agent.HomeQuotaState
import com.alex.remihub.agent.LocalPacePreference
import com.alex.remihub.agent.ServerPacePreferenceSource
import com.alex.remihub.health.ServiceHealthScreen
import com.alex.remihub.adventures.AdventuresScreen
import com.alex.remihub.drinktracker.DrinkTrackerScreen
import com.alex.remihub.poolmonitor.SwimmingPoolScreen
import com.alex.remihub.race.RaceDayApp
import com.alex.remihub.plex.PlexMonitorScreen
import com.alex.remihub.fieldwatch.FieldWatchScreen
import com.alex.remihub.autologin.AutoLoginScreen
import com.alex.remihub.speedtest.SpeedTestScreen
import com.alex.remihub.autographs.AddAutographScreen
import com.alex.remihub.weather.WeatherScreen
import com.alex.remihub.finance.FinanceScreen
import com.alex.remihub.finance.FinanceHealthScreen
import com.alex.remihub.finance.FinanceHealthAccountScreen
import com.alex.remihub.finance.FinanceDirectoryAccountScreen
import com.alex.remihub.finance.FinanceHealthViewModel
import com.alex.remihub.finance.ManualAccountDetailScreen
import com.alex.remihub.finance.ManualAccountEditorScreen
import com.alex.remihub.finance.ManualAccountsListScreen
import com.alex.remihub.finance.ManualAccountsViewModel
import com.alex.remihub.fitness.FitnessActivityTab
import com.alex.remihub.fitness.FitnessScreen
import com.alex.remihub.challenges.ChallengeScreen
import com.alex.remihub.christmas.ChristmasScreen
import com.alex.remihub.notifications.NotificationRouting
import com.alex.remihub.rhstorage.RhStorageStatusScreen
import com.alex.remihub.spotify.SpotifyReviewScreen
import com.alex.remihub.vehicles.VehiclesScreen
import com.alex.remihub.weightlifting.WeightliftingScreen
import com.alex.remihub.mead.MeadScreen
import com.alex.remihub.humidor.HumidorScreen
import com.alex.remihub.bluejackets.BlueJacketsScreen
import com.alex.remihub.ui.theme.ModuleTheme
import com.alex.remihub.ui.StatePanel

// App Update
import android.content.Context
import androidx.compose.ui.platform.LocalContext
import com.alex.remihub.appupdate.AppReleaseInfo
import com.alex.remihub.auth.AuthenticatedUser

// Settings
import com.alex.remihub.settings.ModuleConfig
import com.alex.remihub.settings.SettingsRepository
import com.alex.remihub.settings.ModuleSettingsStore
import com.alex.remihub.settings.SettingsScreen
import com.alex.remihub.settings.PortalSettingsScreen
import com.alex.remihub.settings.UserManagementScreen
import com.alex.remihub.settings.PoolMonitorSettingsScreen
import com.alex.remihub.settings.TileOrderScreen
import com.alex.remihub.settings.AboutScreen
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.viewmodel.compose.viewModel

import android.content.pm.PackageInfo
import android.os.Build
import com.alex.remihub.kidsinvesting.KidsInvestingScreen

internal val HomeTabletBreakpoint = 600.dp

internal val HomePhoneLayoutSpec = HomeLayoutSpec(
    mode = HomeLayoutMode.Phone,
    columns = 2,
    topSpacer = 24.dp,
    logoSize = 96.dp,
    logoEndPadding = 16.dp,
    versionSpacer = 8.dp,
    gridSpacer = 20.dp,
    gridContentPadding = 8.dp,
    gridSpacing = 16.dp,
    cardCornerRadius = 16.dp,
    maxGridWidth = null,
    imageMaxSize = null,
    imageContentScale = ContentScale.Crop
)

internal val HomeTabletLayoutSpec = HomeLayoutSpec(
    mode = HomeLayoutMode.Tablet,
    columns = 4,
    topSpacer = 24.dp,
    logoSize = 64.dp,
    logoEndPadding = 12.dp,
    versionSpacer = 4.dp,
    gridSpacer = 20.dp,
    gridContentPadding = 0.dp,
    gridSpacing = 16.dp,
    cardCornerRadius = 16.dp,
    maxGridWidth = 848.dp,
    imageMaxSize = 128.dp,
    imageContentScale = ContentScale.Fit
)

internal enum class HomeLayoutMode {
    Phone,
    Tablet
}

internal data class HomeLayoutSpec(
    val mode: HomeLayoutMode,
    val columns: Int,
    val topSpacer: Dp,
    val logoSize: Dp,
    val logoEndPadding: Dp,
    val versionSpacer: Dp,
    val gridSpacer: Dp,
    val gridContentPadding: Dp,
    val gridSpacing: Dp,
    val cardCornerRadius: Dp,
    val maxGridWidth: Dp?,
    val imageMaxSize: Dp?,
    val imageContentScale: ContentScale
)

internal fun homeLayoutSpecFor(availableWidth: Dp): HomeLayoutSpec {
    return if (availableWidth >= HomeTabletBreakpoint) {
        HomeTabletLayoutSpec
    } else {
        HomePhoneLayoutSpec
    }
}

internal fun canUseChristmas(user: AuthenticatedUser): Boolean =
    canAccessModule(user, "christmas")

internal const val QA_CODEX_QUOTA_ROUTE = "qa_codex_quota_sample"

internal fun isQaCodexFixtureBuild(debug: Boolean, applicationId: String, baseUrl: String): Boolean =
    debug && applicationId == "com.alex.remihub.qa" && baseUrl == "https://qa.remillard.xyz/"

internal fun canKeepCurrentRoute(
    user: AuthenticatedUser, route: String, accessReady: Boolean, qaCodexFixture: Boolean
): Boolean =
    (route == QA_CODEX_QUOTA_ROUTE && qaCodexFixture) || canAccessRoute(user, route, accessReady)

fun defaultRemiHubModules(includeAgent: Boolean = false): List<ModuleConfig> {
    val modules = mutableListOf(
        ModuleConfig(Screen.RaceDay.route, "RaceDay", R.drawable.race_day_icon, 0),
        ModuleConfig(Screen.Pool.route, "Pool Monitor", R.drawable.pool_monitor, 1),
        ModuleConfig(Screen.Weather.route, "Weather", R.drawable.weather_icon, 2),
        ModuleConfig(Screen.Plex.route, "Plex Monitor", R.drawable.plex, 3),
        ModuleConfig(Screen.FieldWatch.route, "Field Watcher", R.drawable.field_watch_icon, 4),
        ModuleConfig(Screen.SpeedTest.route, "Speed Test", R.drawable.speed_test_icon, 5),
        ModuleConfig(Screen.Autographs.route, "Autographs", R.drawable.autographs_icon, 6),
        ModuleConfig(Screen.AutoLogin.route, "TV Auto Login", R.drawable.auto_login_icon, 7),
        ModuleConfig(Screen.Settings.route, "Settings", R.drawable.settings_icon, 8),
        ModuleConfig(Screen.Finance.route, "Finance", R.drawable.finance_icon, 9),
        ModuleConfig(Screen.RhStorage.route, "RH-Storage", R.drawable.rh_storage_icon, 10),
        ModuleConfig(Screen.KidsInvesting.route, "Kids Investing", R.drawable.kids_finance_icon, 11),
        ModuleConfig(Screen.Spotify.route, "Spotify", R.drawable.spotify_icon, 12),
        ModuleConfig(Screen.Fitness.route, "Fitness", R.drawable.fitness_icon, 13),
        ModuleConfig(Screen.Challenges.route, "Fitness Challenges", R.drawable.challenges_icon, 19),
        ModuleConfig(Screen.Vehicles.route, "Vehicles", R.drawable.vehicles_icon, 14),
        ModuleConfig(Screen.Mead.route, "Mead", R.drawable.mead_icon, 15),
        ModuleConfig(Screen.Humidor.route, "Humidor", R.drawable.humidor_icon, 23),
        ModuleConfig(Screen.BlueJackets.route, "Blue Jackets", R.drawable.blue_jackets_icon, 17),
        ModuleConfig(Screen.Adventures.route, "Adventures", R.drawable.adventures_icon, 18),
        ModuleConfig(Screen.DrinkTracker.route, "Drink Tracker", R.drawable.drink_tracker_icon, 21),
        ModuleConfig(Screen.Christmas.route, "Christmas Planner", R.drawable.christmas_icon, 20)
    )

    if (includeAgent) {
        modules += ModuleConfig(Screen.Agent.route, "Agent", R.drawable.agent_icon, 16)
        modules += ModuleConfig(Screen.ServiceHealth.route, "Service Health", R.drawable.service_health_icon, 22)
        modules += ModuleConfig(Screen.CodexUsage.route, "Codex Usage", R.drawable.agent_icon, 24)
    }

    return modules
}

@Composable
fun RemiHubApp(
    availableUpdate: AppReleaseInfo? = null,
    authenticatedUser: AuthenticatedUser,
    accessReady: Boolean = true,
    accessUnavailable: Boolean = false,
    onRetryAccess: () -> Unit = {},
    onRequestModule: (String, (Boolean) -> Unit) -> Unit = { _, result -> result(false) },
    initialFitnessTab: String? = null,
    financeHealthIntentVersion: Int = 0,
    onFitnessIntentConsumed: () -> Unit = {},
    onFinanceHealthIntentConsumed: () -> Unit = {},
    sharedChristmasLink: String? = null,
    shareVersion: Int = 0,
    onShareConsumed: () -> Unit = {},
    onSignOut: () -> Unit
) {
    val navController: NavHostController = rememberNavController()
    val isAdmin = remember(authenticatedUser.role) {
        AgentAccessPolicy.isAdmin(authenticatedUser.role)
    }
    val qaCodexFixture = isQaCodexFixtureBuild(BuildConfig.DEBUG, BuildConfig.APPLICATION_ID, BuildConfig.BASE_URL)
    val context = LocalContext.current
    val paceSource = remember(authenticatedUser.id, isAdmin) {
        if (isAdmin) ServerPacePreferenceSource(context, authenticatedUser.id) else null
    }
    val paceState by (paceSource?.state ?: remember { kotlinx.coroutines.flow.MutableStateFlow(com.alex.remihub.agent.PacePreferenceState()) })
        .collectAsState()
    LaunchedEffect(paceSource) { paceSource?.refresh() }
    val currentUser = rememberUpdatedState(authenticatedUser)
    val currentAccessReady = rememberUpdatedState(accessReady)
    val currentAccessUnavailable = rememberUpdatedState(accessUnavailable)
    val currentRetryAccess = rememberUpdatedState(onRetryAccess)
    val allModules = remember(isAdmin) { defaultRemiHubModules(includeAgent = isAdmin) }
    val defaultModules = remember(allModules, authenticatedUser.modules, accessReady) {
        allModules.filter { module ->
            canAccessRoute(authenticatedUser, module.route, accessReady)
        }
    }
    val currentAllModules = rememberUpdatedState(allModules)
    val currentModules = rememberUpdatedState(defaultModules)
    val currentEntry by navController.currentBackStackEntryAsState()
    LaunchedEffect(accessReady, authenticatedUser.modules, authenticatedUser.role, qaCodexFixture,
        currentEntry?.destination?.route) {
        val route = currentEntry?.destination?.route ?: return@LaunchedEffect
        if (!canKeepCurrentRoute(authenticatedUser, route, accessReady, qaCodexFixture) &&
            route != Screen.ModuleUnavailable.route) {
            navController.navigate(if (!accessReady) Screen.Main.route else Screen.ModuleUnavailable.route) {
                popUpTo(Screen.Main.route)
                launchSingleTop = true
            }
        }
    }
    fun NavGraphBuilder.accessControlled(
        route: String,
        arguments: List<NamedNavArgument> = emptyList(),
        content: @Composable (NavBackStackEntry) -> Unit
    ) {
        composable(route = route, arguments = arguments) { entry ->
            if (canAccessRoute(currentUser.value, route, currentAccessReady.value)) {
                ModuleTheme(route) { content(entry) }
            }
            else AccessDeniedScreen { navController.navigate(Screen.Main.route) { popUpTo(Screen.Main.route) } }
        }
    }
    var fitnessRefreshToken by remember { mutableStateOf(0) }
    var financeRefreshToken by remember { mutableStateOf(0) }
    var pendingRoute by remember { mutableStateOf<String?>(null) }
    var deliveredShareVersion by rememberSaveable(authenticatedUser.id) { mutableStateOf(0) }
    var autographHelmetId by rememberSaveable(authenticatedUser.id) { mutableStateOf<String?>(null) }
    val manualAccountsViewModel = if (isAdmin) viewModel<ManualAccountsViewModel>() else null
    val financeHealthViewModel = if (isAdmin) viewModel<FinanceHealthViewModel>() else null
    LaunchedEffect(initialFitnessTab, authenticatedUser.id) {
        if (initialFitnessTab == NotificationRouting.FitnessWeightTab) {
            pendingRoute = null
            onRequestModule(Screen.Fitness.route) { allowed ->
                navController.navigate(if (allowed) Screen.Fitness.weightRoute() else Screen.ModuleUnavailable.route) {
                    launchSingleTop = true
                }
                onFitnessIntentConsumed()
            }
        }
    }
    LaunchedEffect(financeHealthIntentVersion, authenticatedUser.id) {
        if (financeHealthIntentVersion > 0) {
            pendingRoute = null
            onRequestModule(Screen.FinanceHealth.route) { allowed ->
                navController.navigate(if (allowed && isAdmin) Screen.FinanceHealth.route else Screen.ModuleUnavailable.route) { launchSingleTop = true }
                onFinanceHealthIntentConsumed()
            }
        }
    }
    LaunchedEffect(shareVersion, sharedChristmasLink, authenticatedUser.id) {
        if (shareVersion > deliveredShareVersion && sharedChristmasLink != null) {
            pendingRoute = null
            onRequestModule(Screen.Christmas.route) { allowed ->
                navController.navigate(if (allowed) Screen.Christmas.route else Screen.ModuleUnavailable.route) { launchSingleTop = true }
                if (!allowed) onShareConsumed()
                deliveredShareVersion = shareVersion
            }
        }
    }

    CompositionLocalProvider(LocalPacePreference provides paceState) {
    NavHost(navController = navController, startDestination = Screen.Main.route) {
        accessControlled(Screen.ModuleUnavailable.route) {
            AccessDeniedScreen { navController.navigate(Screen.Main.route) { popUpTo(Screen.Main.route) } }
        }
        accessControlled(Screen.Main.route) {
            MainScreen(
                navController = navController,
                defaultModules = currentModules.value,
                userId = authenticatedUser.id,
                accessUnavailable = currentAccessUnavailable.value,
                onRetryAccess = currentRetryAccess.value,
                onQaCodexFixture = if (qaCodexFixture) ({ navController.navigate(QA_CODEX_QUOTA_ROUTE) }) else null,
                onNavigate = { route ->
                    if (route == Screen.RaceDay.route || route == Screen.Settings.route) {
                        pendingRoute = null
                        navController.navigate(route)
                    }
                    else if (pendingRoute == null) {
                        pendingRoute = route
                        onRequestModule(route) { allowed ->
                            if (pendingRoute == route) {
                                pendingRoute = null
                                navController.navigate(if (allowed) route else Screen.ModuleUnavailable.route) {
                                    launchSingleTop = true
                                }
                            }
                        }
                    }
                }
            )
        }
        composable(QA_CODEX_QUOTA_ROUTE) {
            if (qaCodexFixture) QaCodexQuotaFixtureScreen(
                onBack = { navController.popBackStack() }, onSignOut = {
                    if (financeHealthViewModel == null) onSignOut()
                    else financeHealthViewModel.clearForSignOut(authenticatedUser.id, onSignOut)
                })
            else AccessDeniedScreen { navController.navigate(Screen.Main.route) { popUpTo(Screen.Main.route) } }
        }
        accessControlled(Screen.RaceDay.route) { RaceDayApp() }
        accessControlled(Screen.Pool.route) { SwimmingPoolScreen() }
        accessControlled(Screen.Plex.route) { PlexMonitorScreen() }
        accessControlled(Screen.FieldWatch.route) { FieldWatchScreen() }
        accessControlled(Screen.AutoLogin.route) { AutoLoginScreen() }
        accessControlled(Screen.SpeedTest.route) { SpeedTestScreen() }
        accessControlled(Screen.Autographs.route) {
            AddAutographScreen(initialHelmetId = autographHelmetId, onHelmetSelected = { autographHelmetId = it })
        }
        accessControlled(Screen.Weather.route) { WeatherScreen() }
        accessControlled(Screen.Finance.route) {
            FinanceScreen(
                refreshToken = financeRefreshToken,
                canManageManualAccounts = isAdmin,
                onManualAccountsClick = { navController.navigate(Screen.ManualAccounts.route) },
                onAccountHealthClick = { navController.navigate(Screen.FinanceHealth.route) }
            )
        }
        financeHealthViewModel?.let { healthViewModel ->
            accessControlled(Screen.FinanceHealth.route) {
                FinanceHealthScreen(
                    userId = authenticatedUser.id,
                    viewModel = healthViewModel,
                    onBack = { navController.popBackStack() },
                    onAccount = { id -> navController.navigate(Screen.FinanceHealthAccount.routeFor(id)) }
                )
            }
            accessControlled(
                route = Screen.FinanceHealthAccount.route,
                arguments = listOf(navArgument(Screen.FinanceHealthAccount.AccountIdArg) { type = NavType.StringType })
            ) { entry ->
                val id = requireNotNull(entry.arguments?.getString(Screen.FinanceHealthAccount.AccountIdArg))
                FinanceHealthAccountScreen(
                    accountId = id, viewModel = healthViewModel,
                    onBack = { navController.popBackStack() },
                    onManualAccount = { navController.navigate(Screen.ManualAccountDetail.routeFor(it)) },
                    onDirectoryAccount = { navController.navigate(Screen.FinanceDirectoryAccount.routeFor(it)) }
                )
            }
            accessControlled(
                route = Screen.FinanceDirectoryAccount.route,
                arguments = listOf(navArgument(Screen.FinanceHealthAccount.AccountIdArg) { type = NavType.StringType })
            ) { entry ->
                val id = requireNotNull(entry.arguments?.getString(Screen.FinanceHealthAccount.AccountIdArg))
                FinanceDirectoryAccountScreen(id, healthViewModel) { navController.popBackStack() }
            }
        }
        manualAccountsViewModel?.let { accountsViewModel ->
            accessControlled(Screen.ManualAccounts.route) {
                ManualAccountsListScreen(
                    viewModel = accountsViewModel,
                    onBack = { navController.popBackStack() },
                    onCreate = { navController.navigate(Screen.ManualAccountCreate.route) },
                    onAccount = { id -> navController.navigate(Screen.ManualAccountDetail.routeFor(id)) }
                )
            }
            accessControlled(Screen.ManualAccountCreate.route) {
                ManualAccountEditorScreen(
                    accountId = null,
                    viewModel = accountsViewModel,
                    onBack = { navController.popBackStack() },
                    onSaved = { saved ->
                        financeRefreshToken += 1
                        navController.popBackStack()
                        navController.navigate(Screen.ManualAccountDetail.routeFor(saved.id))
                    }
                )
            }
            accessControlled(
                route = Screen.ManualAccountDetail.route,
                arguments = listOf(navArgument(Screen.ManualAccountDetail.AccountIdArg) {
                    type = NavType.StringType
                })
            ) { entry ->
                val id = requireNotNull(entry.arguments?.getString(Screen.ManualAccountDetail.AccountIdArg))
                ManualAccountDetailScreen(
                    accountId = id,
                    viewModel = accountsViewModel,
                    onBack = { navController.popBackStack() },
                    onEdit = { navController.navigate(Screen.ManualAccountEdit.routeFor(id)) }
                )
            }
            accessControlled(
                route = Screen.ManualAccountEdit.route,
                arguments = listOf(navArgument(Screen.ManualAccountDetail.AccountIdArg) {
                    type = NavType.StringType
                })
            ) { entry ->
                val id = requireNotNull(entry.arguments?.getString(Screen.ManualAccountDetail.AccountIdArg))
                ManualAccountEditorScreen(
                    accountId = id,
                    viewModel = accountsViewModel,
                    onBack = { navController.popBackStack() },
                    onSaved = {
                        financeRefreshToken += 1
                        navController.popBackStack()
                    }
                )
            }
        }
        accessControlled(Screen.RhStorage.route) { RhStorageStatusScreen(isAdmin = AgentAccessPolicy.isAdmin(currentUser.value.role)) }
        accessControlled(Screen.KidsInvesting.route) { KidsInvestingScreen() }
        accessControlled(Screen.Spotify.route) { SpotifyReviewScreen() }
        accessControlled(Screen.Fitness.route) {
            FitnessScreen(
                refreshToken = fitnessRefreshToken
            )
        }
        accessControlled(Screen.Challenges.route) { ChallengeScreen(currentUser.value) }
        accessControlled(
            route = Screen.Fitness.RouteWithArgs,
            arguments = listOf(
                navArgument(Screen.Fitness.InitialTabArg) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val tab = when (backStackEntry.arguments?.getString(Screen.Fitness.InitialTabArg)) {
                NotificationRouting.FitnessWeightTab -> FitnessActivityTab.Weight
                else -> null
            }
            FitnessScreen(
                refreshToken = fitnessRefreshToken,
                initialTab = tab
            )
        }
        accessControlled(Screen.Vehicles.route) { VehiclesScreen() }
        accessControlled(Screen.Weightlifting.route) { WeightliftingScreen() }
        accessControlled(
            route = Screen.Weightlifting.RouteWithArgs,
            arguments = listOf(
                navArgument(Screen.Weightlifting.FitnessScheduledWorkoutIdArg) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument(Screen.Weightlifting.ScheduledDateArg) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            WeightliftingScreen(
                fitnessScheduledWorkoutId = backStackEntry.arguments
                    ?.getString(Screen.Weightlifting.FitnessScheduledWorkoutIdArg),
                scheduledDate = backStackEntry.arguments
                    ?.getString(Screen.Weightlifting.ScheduledDateArg),
                onScheduledWorkoutCompleted = {
                    fitnessRefreshToken += 1
                    navController.popBackStack(Screen.Fitness.route, inclusive = false)
                }
            )
        }
        accessControlled(Screen.Mead.route) { MeadScreen() }
        accessControlled(Screen.Humidor.route) { HumidorScreen(currentUser.value.id, onBack = { navController.popBackStack() }) }
        accessControlled(Screen.BlueJackets.route) { BlueJacketsScreen() }
        accessControlled(Screen.Adventures.route) { AdventuresScreen(currentUser.value.id, onBack = { navController.popBackStack() }) }
        accessControlled(Screen.DrinkTracker.route) { DrinkTrackerScreen(onBack = { navController.popBackStack() }) }
        accessControlled(Screen.Christmas.route) {
            ChristmasScreen(authenticatedUser.id, authenticatedUser.role == "admin", sharedChristmasLink, shareVersion, onShareConsumed, onBack = { navController.popBackStack() })
        }
        accessControlled(Screen.Agent.route) { AgentScreen(userId = currentUser.value.id) }
        accessControlled(Screen.CodexUsage.route) {
            CodexUsageScreen(viewModel = viewModel(key = "codex-usage-${currentUser.value.id}"))
        }
        accessControlled(Screen.ServiceHealth.route) { ServiceHealthScreen() }
        accessControlled(Screen.Settings.route) {
            SettingsScreen(
                authenticatedUser = currentUser.value,
                onSignOut = {
                    if (financeHealthViewModel == null) onSignOut()
                    else financeHealthViewModel.clearForSignOut(authenticatedUser.id, onSignOut)
                },
                onTileOrderClick = {
                    navController.navigate(Screen.TileOrderSettings.route)
                },
                onPoolMonitorClick = {
                    onRequestModule(Screen.PoolMonitorSettings.route) { allowed ->
                        navController.navigate(if (allowed) Screen.PoolMonitorSettings.route else Screen.ModuleUnavailable.route)
                    }
                },
                canUsePool = canAccessRoute(currentUser.value, Screen.PoolMonitorSettings.route, currentAccessReady.value),
                onAboutClick = {
                    navController.navigate(Screen.AboutSettings.route)
                },
                onPortalClick = {
                    if (isAdmin) navController.navigate(Screen.PortalSettings.route)
                },
                onUserManagementClick = {
                    if (isAdmin) navController.navigate(Screen.UserManagementSettings.route)
                },
                pacePreferences = paceSource
            )
        }

        accessControlled(Screen.TileOrderSettings.route) {
            TileOrderScreen(
                defaultModules = currentAllModules.value,
                availableModules = currentModules.value
            )
        }
        accessControlled(Screen.PoolMonitorSettings.route) {
            PoolMonitorSettingsScreen()
        }
        accessControlled(Screen.AboutSettings.route) {
            AboutScreen(initialAvailableUpdate = availableUpdate)
        }
        accessControlled(Screen.PortalSettings.route) { PortalSettingsScreen() }
        accessControlled(Screen.UserManagementSettings.route) { UserManagementScreen() }
    }
    }
}

@Composable
private fun AccessDeniedScreen(onHome: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        StatePanel("Module access unavailable",
            "This account cannot open this module with its current permissions.",
            action = "Return home", onAction = onHome)
    }
}

@Composable
private fun AccessRefreshNotice(onRetry: () -> Unit) {
    StatePanel("Permissions unavailable",
        "Private modules are temporarily unavailable. Race Day and local settings remain available.",
        isError = true, action = "Retry permissions", onAction = onRetry)
}

@Composable
fun MainScreen(
    navController: NavController,
    defaultModules: List<ModuleConfig>,
    userId: String = "",
    qaStore: ModuleSettingsStore? = null,
    qaQuota: HomeQuotaState? = null,
    qaOnRetry: () -> Unit = {},
    qaControls: (@Composable () -> Unit)? = null,
    qaCompactHeader: Boolean = false,
    accessUnavailable: Boolean = false,
    onRetryAccess: () -> Unit = {},
    onQaCodexFixture: (() -> Unit)? = null,
    onNavigate: (String) -> Unit = { navController.navigate(it) }
) {
    val context = LocalContext.current
    val installedVersionLabel = getInstalledVersionLabel(context)
    val settingsRepository = qaStore ?: remember(context) { SettingsRepository(context) }
    val moduleSettings by settingsRepository
        .getModuleSettings(defaultModules)
        .collectAsState(initial = emptyList())

    val modules = defaultModules
        .mapNotNull { module ->
            val setting = moduleSettings.firstOrNull { it.route == module.route }

            if (setting?.visible == false) {
                null
            } else {
                ModuleTile(module.route, module.title, module.imageRes) {
                    onNavigate(module.route)
                } to (setting?.sortOrder ?: module.defaultOrder)
            }
        }
        .sortedBy { it.second }
        .map { it.first }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize()
    ) {
        val layoutSpec = homeLayoutSpecFor(maxWidth)

        if (layoutSpec.mode == HomeLayoutMode.Tablet) {
            TabletHomeScreenContent(
                modules = modules,
                userId = userId,
                qaQuota = qaQuota,
                qaOnRetry = qaOnRetry,
                qaControls = qaControls,
                qaCompactHeader = qaCompactHeader,
                installedVersionLabel = installedVersionLabel,
                layoutSpec = layoutSpec,
                accessUnavailable = accessUnavailable,
                onRetryAccess = onRetryAccess,
                onQaCodexFixture = onQaCodexFixture
            )
        } else {
            PhoneHomeScreenContent(
                modules = modules,
                userId = userId,
                qaQuota = qaQuota,
                qaOnRetry = qaOnRetry,
                qaControls = qaControls,
                qaCompactHeader = qaCompactHeader,
                installedVersionLabel = installedVersionLabel,
                layoutSpec = layoutSpec,
                accessUnavailable = accessUnavailable,
                onRetryAccess = onRetryAccess,
                onQaCodexFixture = onQaCodexFixture
            )
        }
    }
}

@Composable
private fun PhoneHomeScreenContent(
    modules: List<ModuleTile>,
    userId: String,
    qaQuota: HomeQuotaState?,
    qaOnRetry: () -> Unit,
    qaControls: (@Composable () -> Unit)?,
    qaCompactHeader: Boolean,
    installedVersionLabel: String,
    layoutSpec: HomeLayoutSpec,
    accessUnavailable: Boolean,
    onRetryAccess: () -> Unit,
    onQaCodexFixture: (() -> Unit)?
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (!qaCompactHeader) Spacer(modifier = Modifier.height(layoutSpec.topSpacer))
        if (accessUnavailable) AccessRefreshNotice(onRetryAccess)

        if (!qaCompactHeader) Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(id = R.drawable.remihub_icon),
                contentDescription = "RemiHub Logo",
                modifier = Modifier
                    .size(layoutSpec.logoSize)
                    .padding(end = layoutSpec.logoEndPadding)
            )
            Text(
                "RemiHub",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp
                )
            )
        }

        if (!qaCompactHeader) {
            Spacer(modifier = Modifier.height(layoutSpec.versionSpacer))

            Text(
                text = installedVersionLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
            )

            Text(
                text = "Release channel: RemiHub controlled",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
            )
        }

        onQaCodexFixture?.let { action ->
            QaCodexHomeEntry(action)
        }
        qaControls?.invoke()

        Spacer(modifier = Modifier.height(if (qaCompactHeader) 4.dp else layoutSpec.gridSpacer))

        LazyVerticalGrid(
            columns = GridCells.Fixed(layoutSpec.columns),
            contentPadding = PaddingValues(layoutSpec.gridContentPadding),
            verticalArrangement = Arrangement.spacedBy(layoutSpec.gridSpacing),
            horizontalArrangement = Arrangement.spacedBy(layoutSpec.gridSpacing),
            modifier = Modifier.fillMaxSize()
        ) {
            items(modules, key = { it.route }, span = { module ->
                GridItemSpan(if (module.route == Screen.CodexUsage.route) 2 else 1)
            }) { module ->
                HomeModuleCard(module = module, layoutSpec = layoutSpec, userId = userId,
                    qaQuota = qaQuota, qaOnRetry = qaOnRetry)
            }
        }
    }
}

@Composable
private fun TabletHomeScreenContent(
    modules: List<ModuleTile>,
    userId: String,
    qaQuota: HomeQuotaState?,
    qaOnRetry: () -> Unit,
    qaControls: (@Composable () -> Unit)?,
    qaCompactHeader: Boolean,
    installedVersionLabel: String,
    layoutSpec: HomeLayoutSpec,
    accessUnavailable: Boolean,
    onRetryAccess: () -> Unit,
    onQaCodexFixture: (() -> Unit)?
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (!qaCompactHeader) Spacer(modifier = Modifier.height(layoutSpec.topSpacer))
        if (accessUnavailable) AccessRefreshNotice(onRetryAccess)

        if (!qaCompactHeader) Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(id = R.drawable.remihub_icon),
                contentDescription = "RemiHub Logo",
                modifier = Modifier
                    .size(layoutSpec.logoSize)
                    .padding(end = layoutSpec.logoEndPadding)
            )
            Text(
                "RemiHub",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp
                )
            )
        }

        if (!qaCompactHeader) {
            Spacer(modifier = Modifier.height(layoutSpec.versionSpacer))

            Text(
                text = installedVersionLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
            )

            Text(
                text = "Release channel: RemiHub controlled",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
            )
        }

        onQaCodexFixture?.let { action ->
            QaCodexHomeEntry(action)
        }
        qaControls?.invoke()

        Spacer(modifier = Modifier.height(if (qaCompactHeader) 4.dp else layoutSpec.gridSpacer))

        LazyVerticalGrid(
            columns = GridCells.Fixed(layoutSpec.columns),
            contentPadding = PaddingValues(layoutSpec.gridContentPadding),
            verticalArrangement = Arrangement.spacedBy(layoutSpec.gridSpacing),
            horizontalArrangement = Arrangement.spacedBy(layoutSpec.gridSpacing),
            modifier = Modifier
                .weight(1f)
                .widthIn(max = layoutSpec.maxGridWidth ?: Dp.Infinity)
                .fillMaxWidth()
        ) {
            items(modules, key = { it.route }, span = { module ->
                GridItemSpan(if (module.route == Screen.CodexUsage.route) 2 else 1)
            }) { module ->
                HomeModuleCard(module = module, layoutSpec = layoutSpec, userId = userId,
                    qaQuota = qaQuota, qaOnRetry = qaOnRetry)
            }
        }
    }
}

@Composable
private fun HomeModuleCard(
    module: ModuleTile,
    layoutSpec: HomeLayoutSpec,
    userId: String,
    qaQuota: HomeQuotaState?,
    qaOnRetry: () -> Unit
) {
    if (module.route == Screen.CodexUsage.route) {
        CodexHomeQuotaCard(userId, qaQuota, module.onClick, qaOnRetry)
        return
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(layoutSpec.cardCornerRadius))
            .background(MaterialTheme.colorScheme.surface)
            .clickable { module.onClick() }
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.3f), contentAlignment = Alignment.Center) {
            if (layoutSpec.imageMaxSize == null) {
                Image(
                    painter = painterResource(id = module.imageRes),
                    contentDescription = null,
                    contentScale = layoutSpec.imageContentScale,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    val imageSize = minOf(layoutSpec.imageMaxSize, maxWidth - 40.dp)
                    Image(
                        painter = painterResource(id = module.imageRes),
                        contentDescription = null,
                        contentScale = layoutSpec.imageContentScale,
                        modifier = Modifier.size(imageSize)
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = module.title,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

data class ModuleTile(
    val route: String,
    val title: String,
    val imageRes: Int,
    val onClick: () -> Unit
)

fun getInstalledVersionLabel(context: Context): String {
    val packageInfo: PackageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.packageManager.getPackageInfo(
            context.packageName,
            android.content.pm.PackageManager.PackageInfoFlags.of(0)
        )
    } else {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, 0)
    }

    val versionName = packageInfo.versionName ?: "unknown"

    val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        packageInfo.longVersionCode.toInt()
    } else {
        @Suppress("DEPRECATION")
        packageInfo.versionCode
    }

    return "Version: $versionName ($versionCode)"
}
