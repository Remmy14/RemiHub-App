package com.alex.remihub

import com.alex.remihub.auth.AuthenticatedUser
import com.alex.remihub.settings.privateModuleGrants
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModuleAccessTest {
    private fun member(vararg grants: String) =
        AuthenticatedUser("id", "member@example.invalid", null, "member", grants.toList())

    @Test fun everyPrivateTileRequiresItsMatchingGrant() {
        val routes = mapOf(
            Screen.Pool.route to "pool", Screen.Plex.route to "plex",
            Screen.FieldWatch.route to "fieldwatch", Screen.AutoLogin.route to "auto_logins",
            Screen.SpeedTest.route to "speedtest", Screen.Autographs.route to "autographs",
            Screen.Weather.route to "weather", Screen.RhStorage.route to "rh_storage",
            Screen.Fitness.route to "fitness", Screen.Challenges.route to "fitness_challenges",
            Screen.Finance.route to "finance", Screen.KidsInvesting.route to "kids_investing",
            Screen.Mead.route to "mead", Screen.Humidor.route to "humidor", Screen.Spotify.route to "spotify",
            Screen.Vehicles.route to "vehicles", Screen.BlueJackets.route to "blue_jackets",
            Screen.Adventures.route to "adventures", Screen.DrinkTracker.route to "drink_tracker", Screen.Christmas.route to "christmas"
        )
        defaultRemiHubModules().filterNot { it.route in setOf(Screen.RaceDay.route, Screen.Settings.route) }
            .forEach { tile -> assertTrue("Unmapped tile ${tile.route}", tile.route in routes) }
        routes.forEach { (route, grant) ->
            assertFalse(route, canAccessRoute(member(), route))
            assertTrue(route, canAccessRoute(member(grant), route))
            assertFalse(route, canAccessRoute(member(grant), route, accessReady = false))
        }
    }

    @Test fun nestedRoutesAndLocalSettingsFollowTheirOwner() {
        assertFalse(canAccessRoute(member("fitness"), Screen.Weightlifting.scheduledRoute("id", "2026-01-01")))
        assertTrue(canAccessRoute(member("weightlifting"), Screen.Weightlifting.scheduledRoute("id", "2026-01-01")))
        assertFalse(canAccessRoute(member(), Screen.FinanceHealthAccount.routeFor("id")))
        assertTrue(canAccessRoute(member("finance"), Screen.FinanceHealthAccount.routeFor("id")))
        assertFalse(canAccessRoute(member(), Screen.PoolMonitorSettings.route))
        assertTrue(canAccessRoute(member("pool"), Screen.PoolMonitorSettings.route))
        assertTrue(canAccessRoute(member(), Screen.RaceDay.route, accessReady = false))
        assertTrue(canAccessRoute(member(), Screen.Settings.route, accessReady = false))
        assertTrue(canAccessRoute(member(), Screen.ModuleUnavailable.route, accessReady = false))
        assertFalse(canAccessRoute(member("christmas"), Screen.Christmas.route, accessReady = false))
        assertFalse(canAccessRoute(member(), "unknown"))
    }

    @Test fun administratorAndCatalogCoverBackendModules() {
        val admin = AuthenticatedUser("id", "admin@example.invalid", null, "admin", listOf("*"))
        assertTrue(canAccessRoute(admin, Screen.Christmas.route))
        assertTrue(canAccessRoute(admin, Screen.Humidor.route))
        assertTrue(canAccessRoute(admin, Screen.Agent.route))
        assertFalse(canAccessRoute(admin, "codex_usage"))
        assertFalse(defaultRemiHubModules(includeAgent = true).any { it.route == "codex_usage" })
        assertTrue(defaultRemiHubModules(includeAgent = true).any { it.route == Screen.Agent.route && it.visible })
        assertTrue(defaultRemiHubModules(includeAgent = true).any { it.route == Screen.ServiceHealth.route && it.visible })
        assertTrue(canAccessRoute(admin, Screen.ServiceHealth.route))
        assertFalse(canAccessRoute(member("*"), Screen.ServiceHealth.route))
        assertFalse(canAccessRoute(member("*"), Screen.Agent.route))
        assertFalse(canAccessRoute(member("*"), "codex_usage"))
        assertFalse(canAccessRoute(AuthenticatedUser("id", "m@example.invalid", null, "member", null), Screen.Pool.route))
        assertTrue(privateModuleGrants.map { it.key }.containsAll(listOf("drink_tracker", "christmas", "humidor")))
    }
}
