package com.alex.remihub.common
import com.alex.remihub.race.DraftService
import com.alex.remihub.race.LeaderboardService
import com.alex.remihub.race.PoolService
import com.alex.remihub.plex.PlexServerService
import com.alex.remihub.fieldwatch.FieldWatchService
import com.alex.remihub.poolmonitor.PoolMonitorService
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import com.alex.remihub.BuildConfig

object RetrofitClient {
    val BASE_URL = BuildConfig.BASE_URL

    private val retrofit: Retrofit by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            //.addCallAdapterFactory(CoroutineCallAdapterFactory())
            .build()
    }

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    val draftService: DraftService by lazy {
        retrofit.create(DraftService::class.java)
    }

    // Single Retrofit instance can create multiple API interfaces
    val poolService: PoolService by lazy {
        retrofit.create(PoolService::class.java)
    }

    val leaderboardService: LeaderboardService by lazy {
        retrofit.create(LeaderboardService::class.java)
    }

    val poolMonitorService: PoolMonitorService by lazy {
        retrofit.create(PoolMonitorService::class.java)
    }

    val plexServerService: PlexServerService by lazy {
        retrofit.create(PlexServerService::class.java)
    }

    val fieldWatchService: FieldWatchService by lazy {
        retrofit.create(FieldWatchService::class.java)
    }
}
