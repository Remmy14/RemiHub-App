package com.alex.remihub.common

import com.alex.remihub.BuildConfig
import com.alex.remihub.agent.AgentService
import com.alex.remihub.agent.PacePreferenceService
import com.alex.remihub.health.ServiceHealthService
import com.alex.remihub.humidor.HumidorService
import com.alex.remihub.adventures.AdventuresService
import com.alex.remihub.drinktracker.DrinkTrackerService
import com.alex.remihub.bluejackets.BlueJacketsService
import com.alex.remihub.appupdate.AppUpdateService
import com.alex.remihub.auth.AuthService
import com.alex.remihub.auth.FirebaseAuthInterceptor
import com.alex.remihub.autographs.AutographService
import com.alex.remihub.autologin.AutoLoginService
import com.alex.remihub.fieldwatch.FieldWatchService
import com.alex.remihub.fitness.FitnessService
import com.alex.remihub.challenges.ChallengeService
import com.alex.remihub.christmas.ChristmasService
import com.alex.remihub.finance.FinanceService
import com.alex.remihub.kidsinvesting.KidsInvestingService
import com.alex.remihub.mead.MeadService
import com.alex.remihub.notifications.NotificationService
import com.alex.remihub.plex.PlexServerService
import com.alex.remihub.poolmonitor.PoolMonitorService
import com.alex.remihub.race.DraftService
import com.alex.remihub.race.LeaderboardService
import com.alex.remihub.race.PoolService
import com.alex.remihub.race.RaceArchiveService
import com.alex.remihub.rhstorage.RhStorageService
import com.alex.remihub.settings.PortalSettingsService
import com.alex.remihub.settings.UserManagementService
import com.alex.remihub.speedtest.SpeedTestService
import com.alex.remihub.spotify.RemiHubSpotifyService
import com.alex.remihub.vehicles.VehiclesService
import com.alex.remihub.weather.WeatherService
import com.alex.remihub.weightlifting.WeightliftingService
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object RetrofitClient {
    val BASE_URL: String = BuildConfig.BASE_URL

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(FirebaseAuthInterceptor())
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val retrofit: Retrofit by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    val authService: AuthService by lazy { retrofit.create(AuthService::class.java) }
    val portalSettingsService: PortalSettingsService by lazy { retrofit.create(PortalSettingsService::class.java) }
    val userManagementService: UserManagementService by lazy { retrofit.create(UserManagementService::class.java) }
    val agentService: AgentService by lazy { retrofit.create(AgentService::class.java) }
    val pacePreferenceService: PacePreferenceService by lazy { retrofit.create(PacePreferenceService::class.java) }
    val serviceHealthService: ServiceHealthService by lazy { retrofit.create(ServiceHealthService::class.java) }
    val adventuresService: AdventuresService by lazy { retrofit.create(AdventuresService::class.java) }
    val drinkTrackerService: DrinkTrackerService by lazy { retrofit.create(DrinkTrackerService::class.java) }
    val blueJacketsService: BlueJacketsService by lazy { retrofit.create(BlueJacketsService::class.java) }
    val draftService: DraftService by lazy { retrofit.create(DraftService::class.java) }
    val poolService: PoolService by lazy { retrofit.create(PoolService::class.java) }
    val leaderboardService: LeaderboardService by lazy { retrofit.create(LeaderboardService::class.java) }
    val raceArchiveService: RaceArchiveService by lazy { retrofit.create(RaceArchiveService::class.java) }
    val poolMonitorService: PoolMonitorService by lazy { retrofit.create(PoolMonitorService::class.java) }
    val plexServerService: PlexServerService by lazy { retrofit.create(PlexServerService::class.java) }
    val fieldWatchService: FieldWatchService by lazy { retrofit.create(FieldWatchService::class.java) }
    val fitnessService: FitnessService by lazy { retrofit.create(FitnessService::class.java) }
    val challengeService: ChallengeService by lazy { retrofit.create(ChallengeService::class.java) }
    val christmasService: ChristmasService by lazy { retrofit.create(ChristmasService::class.java) }
    val autoLoginService: AutoLoginService by lazy { retrofit.create(AutoLoginService::class.java) }
    val notificationService: NotificationService by lazy { retrofit.create(NotificationService::class.java) }
    val appUpdateService: AppUpdateService by lazy { retrofit.create(AppUpdateService::class.java) }
    val speedTestService: SpeedTestService by lazy { retrofit.create(SpeedTestService::class.java) }
    val autographService: AutographService by lazy { retrofit.create(AutographService::class.java) }
    val weatherService: WeatherService by lazy { retrofit.create(WeatherService::class.java) }
    val financeService: FinanceService by lazy { retrofit.create(FinanceService::class.java) }
    val rhStorageService: RhStorageService by lazy { retrofit.create(RhStorageService::class.java) }
    val kidsInvestingService: KidsInvestingService by lazy { retrofit.create(KidsInvestingService::class.java) }
    val spotifyService: RemiHubSpotifyService by lazy { retrofit.create(RemiHubSpotifyService::class.java) }
    val weightliftingService: WeightliftingService by lazy { retrofit.create(WeightliftingService::class.java) }
    val meadService: MeadService by lazy { retrofit.create(MeadService::class.java) }
    val humidorService: HumidorService by lazy { retrofit.create(HumidorService::class.java) }
    val vehiclesService: VehiclesService by lazy { retrofit.create(VehiclesService::class.java) }
}
