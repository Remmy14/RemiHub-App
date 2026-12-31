package com.alex.remihub

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

sealed class Screen(val route: String) {
    object Main : Screen("main")
    object ModuleUnavailable : Screen("module_unavailable")

    // Sub Modules
    object RaceDay : Screen("race_day")
    object Pool : Screen("pool_monitor")
    object Plex : Screen("plexdownloader")
    object Finance : Screen("finance")
    object FinanceHealth : Screen("finance/health")
    object FinanceHealthAccount : Screen("finance/health/{account_id}") {
        const val AccountIdArg = "account_id"
        fun routeFor(id: String) = "finance/health/$id"
    }
    object FinanceDirectoryAccount : Screen("finance/accounts/{account_id}") {
        fun routeFor(id: String) = "finance/accounts/$id"
    }
    object ManualAccounts : Screen("finance/manual-accounts")
    object ManualAccountCreate : Screen("finance/manual-accounts/new")
    object ManualAccountDetail : Screen("finance/manual-accounts/{account_id}") {
        const val AccountIdArg = "account_id"
        fun routeFor(id: String) = "finance/manual-accounts/$id"
    }
    object ManualAccountEdit : Screen("finance/manual-accounts/{account_id}/edit") {
        fun routeFor(id: String) = "finance/manual-accounts/$id/edit"
    }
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
    object Challenges : Screen("fitness_challenges")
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
    object Humidor : Screen("humidor")
    object BlueJackets : Screen("blue_jackets")
    object Agent : Screen("agent")
    object CodexUsage : Screen("codex_usage")
    object ServiceHealth : Screen("service_health")
    object Adventures : Screen("adventures")
    object DrinkTracker : Screen("drink_tracker")
    object Christmas : Screen("christmas")

    // Settings sub screens
    object Settings : Screen("settings")
    object PoolMonitorSettings : Screen("settings/pool_monitor")
    object TileOrderSettings : Screen("settings/tile_order")
    object AboutSettings : Screen("settings/about")
    object PortalSettings : Screen("settings/portal")
    object UserManagementSettings : Screen("settings/users")
}
