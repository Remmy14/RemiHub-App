package com.alex.remihub

import com.alex.remihub.agent.AgentAccessPolicy
import com.alex.remihub.auth.AuthenticatedUser

/** Presentation policy for the backend's private module grants. API authorization remains authoritative. */
internal fun canAccessModule(user: AuthenticatedUser, key: String, accessReady: Boolean = true): Boolean =
    accessReady && (AgentAccessPolicy.isAdmin(user.role) || user.modules?.contains(key) == true)

internal fun canAccessRoute(user: AuthenticatedUser, route: String, accessReady: Boolean = true): Boolean {
    val path = route.substringBefore('?')
    if (path == Screen.Main.route || path == Screen.ModuleUnavailable.route || path == Screen.RaceDay.route ||
        path == Screen.Settings.route || path == Screen.TileOrderSettings.route ||
        path == Screen.AboutSettings.route) return true
    if (!accessReady) return false
    if (path == Screen.Agent.route || path == Screen.CodexUsage.route || path == Screen.ServiceHealth.route || path == Screen.PortalSettings.route ||
        path == Screen.UserManagementSettings.route) return AgentAccessPolicy.isAdmin(user.role)
    val grant = when {
        path == Screen.Pool.route || path == Screen.PoolMonitorSettings.route -> "pool"
        path == Screen.Plex.route -> "plex"
        path == Screen.FieldWatch.route -> "fieldwatch"
        path == Screen.AutoLogin.route -> "auto_logins"
        path == Screen.SpeedTest.route -> "speedtest"
        path == Screen.Autographs.route -> "autographs"
        path == Screen.Weather.route -> "weather"
        path == Screen.RhStorage.route -> "rh_storage"
        path == Screen.Fitness.route -> "fitness"
        path == Screen.Challenges.route -> "fitness_challenges"
        path == Screen.Finance.route || path.startsWith("finance/") -> "finance"
        path == Screen.KidsInvesting.route -> "kids_investing"
        path == Screen.Mead.route -> "mead"
        path == Screen.Humidor.route -> "humidor"
        path == Screen.Weightlifting.route -> "weightlifting"
        path == Screen.Spotify.route -> "spotify"
        path == Screen.Vehicles.route -> "vehicles"
        path == Screen.BlueJackets.route -> "blue_jackets"
        path == Screen.Adventures.route -> "adventures"
        path == Screen.DrinkTracker.route -> "drink_tracker"
        path == Screen.Christmas.route -> "christmas"
        else -> return false
    }
    return canAccessModule(user, grant)
}
