package com.alex.remihub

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
    object Weightlifting : Screen("weightlifting")
    object Mead : Screen("mead")
    object Agent : Screen("agent")

    // Settings sub screens
    object Settings : Screen("settings")
    object TileOrderSettings : Screen("settings/tile_order")
    object AboutSettings : Screen("settings/about")
}
