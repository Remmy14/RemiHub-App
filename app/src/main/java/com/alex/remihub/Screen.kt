package com.alex.remihub

sealed class Screen(val route: String) {
    object Main : Screen("main")
    object RaceDay : Screen("race_day")
    object Pool : Screen("pool_monitor")
    object Plex : Screen("plexdownloader")
    object FieldWatch: Screen("fieldwatch")
}
