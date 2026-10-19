package com.alex.remihub

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

sealed class Screen(val route: String) {
    object Main : Screen("main")

    // Sub Modules
    object RaceDay : Screen("race_day")
    object Pool : Screen("pool_monitor")
    object Plex : Screen("plexdownloader")
    object Finance : Screen("finance")
    object FieldWatch: Screen("fieldwatch")
    object AutoLogin : Screen("autologin")
    object SpeedTest : Screen("speedtest")
    object Autographs : Screen("autographs")
    object Weather : Screen("weather")
    object RhStorage : Screen("rh_storage")
    object KidsInvesting : Screen("kids_investing")
    object Spotify : Screen("spotify")
    object Fitness : Screen("fitness") {
        const val InitialTabArg = "initial_tab"
        const val RouteWithArgs = "fitness?$InitialTabArg={$InitialTabArg}"

        fun weightRoute(): String {
            return "fitness?$InitialTabArg=weight"
        }
    }
    object Vehicles : Screen("vehicles")
    object Weightlifting : Screen("weightlifting") {
        const val FitnessScheduledWorkoutIdArg = "fitness_scheduled_workout_id"
        const val ScheduledDateArg = "scheduled_date"
        const val RouteWithArgs =
            "weightlifting?$FitnessScheduledWorkoutIdArg={$FitnessScheduledWorkoutIdArg}&$ScheduledDateArg={$ScheduledDateArg}"

        fun scheduledRoute(fitnessScheduledWorkoutId: String, scheduledDate: String): String {
            return "weightlifting?$FitnessScheduledWorkoutIdArg=${routeEncode(fitnessScheduledWorkoutId)}&$ScheduledDateArg=${routeEncode(scheduledDate)}"
        }

        private fun routeEncode(value: String): String {
            return URLEncoder.encode(value, StandardCharsets.UTF_8.toString())
        }
    }
    object Mead : Screen("mead")
    object Agent : Screen("agent")

    // Settings sub screens
    object Settings : Screen("settings")
    object PoolMonitorSettings : Screen("settings/pool_monitor")
    object TileOrderSettings : Screen("settings/tile_order")
    object AboutSettings : Screen("settings/about")
}
