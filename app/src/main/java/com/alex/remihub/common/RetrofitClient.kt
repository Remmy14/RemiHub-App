package com.alex.remihub.common

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

import com.alex.remihub.BuildConfig
import com.alex.remihub.appupdate.AppUpdateService
import com.alex.remihub.autologin.AutoLoginService
import com.alex.remihub.fieldwatch.FieldWatchService
import com.alex.remihub.notifications.NotificationService
import com.alex.remihub.plex.PlexServerService
import com.alex.remihub.poolmonitor.PoolMonitorService
import com.alex.remihub.race.DraftService
import com.alex.remihub.race.LeaderboardService
import com.alex.remihub.race.PoolService
import com.alex.remihub.speedtest.SpeedTestService
import com.alex.remihub.autographs.AutographService
import com.alex.remihub.weather.WeatherService
import com.alex.remihub.race.RaceArchiveService
import com.alex.remihub.finance.FinanceService
import com.alex.remihub.rhstorage.RhStorageService
import com.alex.remihub.kidsinvesting.KidsInvestingService
import com.alex.remihub.spotify.RemiHubSpotifyService

object RetrofitClient {
    val BASE_URL = BuildConfig.BASE_URL

    class AuthInterceptor : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val request = chain.request()
                .newBuilder()
                .addHeader("X-RemiHub-Key", BuildConfig.REMIHUB_API_KEY)
                .build()

            return chain.proceed(request)
        }
    }

    val okHttpClient = OkHttpClient.Builder()
        .addInterceptor(AuthInterceptor())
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

    val draftService: DraftService by lazy { retrofit.create(DraftService::class.java) }
    val poolService: PoolService by lazy { retrofit.create(PoolService::class.java) }
    val leaderboardService: LeaderboardService by lazy { retrofit.create(LeaderboardService::class.java) }
    val raceArchiveService: RaceArchiveService by lazy { retrofit.create(RaceArchiveService::class.java) }
    val poolMonitorService: PoolMonitorService by lazy { retrofit.create(PoolMonitorService::class.java) }
    val plexServerService: PlexServerService by lazy { retrofit.create(PlexServerService::class.java) }
    val fieldWatchService: FieldWatchService by lazy { retrofit.create(FieldWatchService::class.java) }
    val autoLoginService: AutoLoginService by lazy { retrofit.create(AutoLoginService::class.java) }
    val notificationService: NotificationService by lazy { retrofit.create(NotificationService::class.java) }
    val appUpdateService: AppUpdateService by lazy { retrofit.create(AppUpdateService::class.java) }
    val speedTestService: SpeedTestService by lazy { retrofit.create(SpeedTestService::class.java) }
    val autographService: AutographService by lazy {retrofit.create(AutographService::class.java)}
    val weatherService: WeatherService by lazy {retrofit.create(WeatherService::class.java)}
    val financeService: FinanceService by lazy { retrofit.create(FinanceService::class.java) }
    val rhStorageService: RhStorageService by lazy { retrofit.create(RhStorageService::class.java) }
    val kidsInvestingService: KidsInvestingService by lazy {retrofit.create(KidsInvestingService::class.java)}
    val spotifyService: RemiHubSpotifyService by lazy { retrofit.create(RemiHubSpotifyService::class.java) }

}