package com.alex.remihub

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Submodule imports
import com.alex.remihub.agent.AgentAccessPolicy
import com.alex.remihub.agent.AgentScreen
import com.alex.remihub.poolmonitor.SwimmingPoolScreen
import com.alex.remihub.race.RaceDayApp
import com.alex.remihub.plex.PlexDownloaderScreen
import com.alex.remihub.fieldwatch.FieldWatchScreen
import com.alex.remihub.autologin.AutoLoginScreen
import com.alex.remihub.speedtest.SpeedTestScreen
import com.alex.remihub.autographs.AddAutographScreen
import com.alex.remihub.weather.WeatherScreen
import com.alex.remihub.finance.FinanceScreen
import com.alex.remihub.fitness.FitnessActivityTab
import com.alex.remihub.fitness.FitnessScreen
import com.alex.remihub.notifications.NotificationRouting
import com.alex.remihub.rhstorage.RhStorageStatusScreen
import com.alex.remihub.spotify.SpotifyReviewScreen
import com.alex.remihub.vehicles.VehiclesScreen
import com.alex.remihub.weightlifting.WeightliftingScreen
import com.alex.remihub.mead.MeadScreen

// App Update
import android.content.Context
import androidx.compose.ui.platform.LocalContext
import com.alex.remihub.appupdate.AppReleaseInfo
import com.alex.remihub.auth.AuthenticatedUser

// Settings
import com.alex.remihub.settings.ModuleConfig
import com.alex.remihub.settings.SettingsRepository
import com.alex.remihub.settings.SettingsScreen
import com.alex.remihub.settings.TileOrderScreen
import com.alex.remihub.settings.AboutScreen
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

import android.content.pm.PackageInfo
import android.os.Build
import com.alex.remihub.kidsinvesting.KidsInvestingScreen

fun defaultRemiHubModules(includeAgent: Boolean = false): List<ModuleConfig> {
    val modules = mutableListOf(
        ModuleConfig(Screen.RaceDay.route, "RaceDay", R.drawable.race_day_icon, 0),
        ModuleConfig(Screen.Pool.route, "Pool Monitor", R.drawable.pool_monitor, 1),
        ModuleConfig(Screen.Weather.route, "Weather", R.drawable.weather_icon, 2),
        ModuleConfig(Screen.Plex.route, "Plex Downloader", R.drawable.plex, 3),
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
        ModuleConfig(Screen.Vehicles.route, "Vehicles", R.drawable.vehicles_icon, 14),
        ModuleConfig(Screen.Mead.route, "Mead", R.drawable.mead_icon, 15)
    )

    if (includeAgent) {
        modules += ModuleConfig(Screen.Agent.route, "Agent", R.drawable.agent_icon, 16)
    }

    return modules
}

@Composable
fun RemiHubApp(
    availableUpdate: AppReleaseInfo? = null,
    authenticatedUser: AuthenticatedUser,
    initialFitnessTab: String? = null,
    onSignOut: () -> Unit
) {
    val navController: NavHostController = rememberNavController()
    val isAdmin = remember(authenticatedUser.role) {
        AgentAccessPolicy.isAdmin(authenticatedUser.role)
    }
    val defaultModules = remember(isAdmin) {
        defaultRemiHubModules(includeAgent = isAdmin)
    }
    var fitnessRefreshToken by remember { mutableStateOf(0) }
    LaunchedEffect(initialFitnessTab) {
        if (initialFitnessTab == NotificationRouting.FitnessWeightTab) {
            navController.navigate(Screen.Fitness.weightRoute()) {
                launchSingleTop = true
            }
        }
    }

    NavHost(navController = navController, startDestination = Screen.Main.route) {
        composable(Screen.Main.route) {
            MainScreen(
                navController = navController,
                defaultModules = defaultModules
            )
        }
        composable(Screen.RaceDay.route) { RaceDayApp() }
        composable(Screen.Pool.route) { SwimmingPoolScreen() }
        composable(Screen.Plex.route) { PlexDownloaderScreen() }
        composable(Screen.FieldWatch.route) { FieldWatchScreen() }
        composable(Screen.AutoLogin.route) { AutoLoginScreen() }
        composable(Screen.SpeedTest.route) { SpeedTestScreen() }
        composable(Screen.Autographs.route) { AddAutographScreen() }
        composable(Screen.Weather.route) { WeatherScreen() }
        composable(Screen.Finance.route) { FinanceScreen() }
        composable(Screen.RhStorage.route) { RhStorageStatusScreen() }
        composable(Screen.KidsInvesting.route) { KidsInvestingScreen() }
        composable(Screen.Spotify.route) { SpotifyReviewScreen() }
        composable(Screen.Fitness.route) {
            FitnessScreen(
                refreshToken = fitnessRefreshToken
            )
        }
        composable(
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
        composable(Screen.Vehicles.route) { VehiclesScreen() }
        composable(Screen.Weightlifting.route) { WeightliftingScreen() }
        composable(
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
        composable(Screen.Mead.route) { MeadScreen() }
        if (isAdmin) {
            composable(Screen.Agent.route) { AgentScreen() }
        }
        composable(Screen.Settings.route) {
            SettingsScreen(
                authenticatedUser = authenticatedUser,
                onSignOut = onSignOut,
                onTileOrderClick = {
                    navController.navigate(Screen.TileOrderSettings.route)
                },
                onAboutClick = {
                    navController.navigate(Screen.AboutSettings.route)
                }
            )
        }

        composable(Screen.TileOrderSettings.route) {
            TileOrderScreen(defaultModules = defaultModules)
        }
        composable(Screen.AboutSettings.route) {
            AboutScreen(initialAvailableUpdate = availableUpdate)
        }
    }
}
@Composable
fun MainScreen(
    navController: NavController,
    defaultModules: List<ModuleConfig>
) {
    val context = LocalContext.current
    val installedVersionLabel = getInstalledVersionLabel(context)
    val settingsRepository = remember { SettingsRepository(context) }
    val moduleSettings by settingsRepository
        .getModuleSettings(defaultModules)
        .collectAsState(initial = emptyList())

    val modules = defaultModules
        .mapNotNull { module ->
            val setting = moduleSettings.firstOrNull { it.route == module.route }

            if (setting?.visible == false) {
                null
            } else {
                ModuleTile(module.title, module.imageRes) {
                    navController.navigate(module.route)
                } to (setting?.sortOrder ?: module.defaultOrder)
            }
        }
        .sortedBy { it.second }
        .map { it.first }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(64.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(id = R.drawable.remihub_icon),
                contentDescription = "RemiHub Logo",
                modifier = Modifier
                    .size(96.dp)
                    .padding(end = 16.dp)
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

        Spacer(modifier = Modifier.height(8.dp))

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

        Spacer(modifier = Modifier.height(32.dp))

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(modules) { module ->
                Box(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .clickable { module.onClick() }
                ) {
                    Image(
                        painter = painterResource(id = module.imageRes),
                        contentDescription = module.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )

                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(Color(0x99000000))
                            .padding(8.dp)
                    ) {
                        Text(
                            text = module.title,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

data class ModuleTile(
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
